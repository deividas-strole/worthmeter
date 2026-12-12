package com.worthmeter.backend.financials;

import static com.worthmeter.backend.financials.CompanyFinancials.Reason.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.worthmeter.backend.financials.CompanyFinancials.Annual;
import com.worthmeter.backend.financials.CompanyFinancials.Fact;
import com.worthmeter.backend.financials.CompanyFinancials.FinancingReview;
import com.worthmeter.backend.financials.CompanyFinancials.Period;
import com.worthmeter.backend.financials.CompanyFinancials.Reason;
import com.worthmeter.backend.financials.CompanyFinancials.VerifiedEvidence;
import com.worthmeter.backend.sec.SecFactExtractor.Concept;
import com.worthmeter.backend.sec.SecFactExtractor.Observation;
import com.worthmeter.backend.sec.SecFilingContextParser.Filing;

@Component
final class AnnualFinancialNormalizer {
    static final Concept CFO = gaap("NetCashProvidedByUsedInOperatingActivities");
    static final Concept CAPEX = gaap("PaymentsToAcquirePropertyPlantAndEquipment");
    static final Concept PROCEEDS = gaap("ProceedsFromIssuanceOfLongTermDebt");
    static final Concept REPAYMENTS = gaap("RepaymentsOfLongTermDebt");
    static final Concept CASH = gaap("CashAndCashEquivalentsAtCarryingValue");
    static final Concept CURRENT_DEBT = gaap("LongTermDebtCurrent");
    static final Concept NONCURRENT_DEBT = gaap("LongTermDebtNoncurrent");
    static final Concept SHARES = new Concept("dei", "EntityCommonStockSharesOutstanding");
    private static final List<Concept> FLOWS = List.of(CFO, CAPEX, PROCEEDS, REPAYMENTS);
    private static final List<Concept> BALANCES = List.of(CASH, CURRENT_DEBT, NONCURRENT_DEBT);
    static final List<Concept> CONCEPTS = List.of(CFO, CAPEX, PROCEEDS, REPAYMENTS,
            CASH, CURRENT_DEBT, NONCURRENT_DEBT, SHARES);

    static void validateRequest(String cik, String listing, LocalDate asOf, VerifiedEvidence evidence) {
        if (cik == null || !cik.matches("[0-9]{10}") || cik.equals("0000000000")
                || listing == null || listing.isBlank() || asOf == null) {
            throw new IllegalArgumentException("Supply a valid CIK, listing and valuation date.");
        }
        if (evidence != null && (!cik.equals(evidence.cik()) || !listing.equals(evidence.listing()))) {
            throw new IllegalArgumentException("Filing evidence belongs to another CIK or listing.");
        }
    }

    CompanyFinancials normalize(String cik, String listing, LocalDate asOf, Map<String, Filing> filings,
                                List<Observation> facts, VerifiedEvidence evidence) {
        validateRequest(cik, listing, asOf, evidence);
        var reasons = EnumSet.noneOf(Reason.class);
        var annualEnds = filings.values().stream().filter(Filing::annual)
                .filter(f -> !f.filedAt().isAfter(asOf) && f.reportDate() != null
                        && !f.reportDate().isAfter(f.filedAt()))
                .map(Filing::reportDate).collect(Collectors.toCollection(TreeSet::new));
        var transitionEnds = filings.values().stream().filter(Filing::transition)
                .filter(f -> !f.filedAt().isAfter(asOf) && f.reportDate() != null
                        && !f.reportDate().isAfter(f.filedAt()))
                .map(Filing::reportDate).collect(Collectors.toSet());
        annualEnds.addAll(transitionEnds);
        var unverifiedEnds = new HashSet<LocalDate>();
        var periods = new TreeMap<Period, Map<String, List<Observation>>>(
                Comparator.comparing(Period::end).thenComparing(Period::start));

        for (Observation fact : facts) {
            if (!eligibleObservation(fact, cik, asOf) || fact.start() == null
                    || !FLOWS.contains(fact.concept()) || !"USD".equals(fact.unit()) || !regular(fact)) {
                continue;
            }
            Filing filing = filingFor(fact, filings, asOf);
            if (filing == null) {
                if (annualEnds.contains(fact.end()) || "10-K".equals(fact.form()) || "10-K/A".equals(fact.form())) {
                    reasons.add(MISSING_FILING_CONTEXT);
                    unverifiedEnds.add(fact.end());
                }
                continue;
            }
            if (!filing.annual() || filing.reportDate() == null
                    || fact.end().isAfter(filing.reportDate()) || !annualEnds.contains(fact.end())
                    || transitionEnds.contains(fact.end())) {
                continue;
            }
            periods.computeIfAbsent(new Period(fact.start(), fact.end()), key -> new HashMap<>())
                    .computeIfAbsent(filing.accession(), key -> new ArrayList<>()).add(fact);
        }

        var rows = new TreeMap<LocalDate, Annual>();
        var ambiguousEnds = new HashSet<LocalDate>();
        for (var period : periods.entrySet()) {
            Annual row = select(period.getKey(), period.getValue(), filings, evidence);
            LocalDate end = row.period().end();
            if (rows.putIfAbsent(end, row) != null) {
                ambiguousEnds.add(end);
                reasons.add(CONFLICTING_FILING_FACTS);
            }
        }
        ambiguousEnds.forEach(rows::remove);

        List<Annual> history = annualEnds.descendingSet().stream().limit(10).sorted()
                .map(rows::get).filter(Objects::nonNull).toList();
        if (history.size() < Math.min(10, annualEnds.size())) {
            reasons.add(INCOMPLETE_ANNUAL_DATA);
        }
        var blockers = EnumSet.noneOf(Reason.class);
        if (annualEnds.descendingSet().stream().limit(3).anyMatch(unverifiedEnds::contains)) {
            blockers.add(MISSING_FILING_CONTEXT);
        }
        assessListing(evidence, blockers);
        Fact shares = selectShares(cik, asOf, filings, facts, evidence, blockers);
        var latest = annualEnds.descendingSet().stream().limit(3).map(rows::get).toList();
        BigDecimal base = baseFcfe(latest, blockers);
        var balances = new ArrayList<Fact>();
        for (Concept concept : BALANCES) {
            Point point = pointInTime(cik, asOf, filings, facts, concept, "USD");
            if (point.conflict()) {
                reasons.add(CONFLICTING_FILING_FACTS);
            } else if (point.fact() != null) {
                balances.add(point.fact());
            }
        }
        var warnings = EnumSet.copyOf(reasons);
        reasons.addAll(blockers);
        var basePeriodEnds = blockers.isEmpty()
                ? latest.stream().map(row -> row.period().end()).sorted().toList() : List.<LocalDate>of();
        return new CompanyFinancials(cik, listing, asOf, history, balances, shares,
                blockers.isEmpty() ? base : null, reasons, basePeriodEnds, blockers, warnings);
    }

    private static Annual select(Period period, Map<String, List<Observation>> byAccession,
                                 Map<String, Filing> filings, VerifiedEvidence evidence) {
        var reasons = EnumSet.noneOf(Reason.class);
        List<Candidate> candidates = byAccession.entrySet().stream()
                .map(entry -> candidate(period, filings.get(entry.getKey()), entry.getValue(), evidence))
                .sorted(Comparator.comparing((Candidate c) -> c.filing().filedAt())
                        .thenComparing(c -> c.filing().accession()).reversed()).toList();
        Candidate selected = candidates.stream().filter(Candidate::complete).findFirst()
                .orElseGet(() -> candidates.stream().filter(Candidate::hasFcf).findFirst().orElse(candidates.getFirst()));

        var conflicting = new HashSet<>(selected.conflicts());
        for (Candidate other : candidates) {
            if (other == selected || other.filing().filedAt().isBefore(selected.filing().filedAt())) {
                continue;
            }
            conflicting.addAll(other.conflicts());
            for (Concept concept : FLOWS) {
                Fact earlier = selected.values().get(concept);
                Fact later = other.values().get(concept);
                if (earlier != null && later != null && earlier.amount().compareTo(later.amount()) != 0) {
                    conflicting.add(concept);
                }
            }
        }
        if (!conflicting.isEmpty()) {
            reasons.add(CONFLICTING_FILING_FACTS);
        }
        Fact cfo = usable(selected, CFO, conflicting);
        Fact capex = usable(selected, CAPEX, conflicting);
        Fact proceeds = usable(selected, PROCEEDS, conflicting);
        Fact repayments = usable(selected, REPAYMENTS, conflicting);
        BigDecimal fcf = cfo != null && capex != null ? cfo.amount().subtract(capex.amount()) : null;
        if (fcf == null || proceeds == null || repayments == null) {
            reasons.add(INCOMPLETE_ANNUAL_DATA);
        }
        if (!selected.financingVerified()) {
            reasons.add(UNVERIFIED_FINANCING);
        }
        BigDecimal fcfe = fcf != null && proceeds != null && repayments != null
                && selected.financingVerified() && conflicting.isEmpty()
                ? fcf.add(proceeds.amount()).subtract(repayments.amount()) : null;
        var conflictingObservations = byAccession.values().stream().flatMap(List::stream)
                .filter(f -> conflicting.contains(f.concept())).toList();
        return new Annual(period, cfo, capex, proceeds, repayments, fcf, fcfe, reasons, conflictingObservations);
    }

    private static Candidate candidate(Period period, Filing filing, List<Observation> facts,
                                       VerifiedEvidence evidence) {
        Map<Concept, Fact> values = new HashMap<>();
        Set<Concept> conflicts = new HashSet<>();
        List<FinancingReview> reviews = evidence == null ? List.of() : evidence.financing().stream()
                .filter(r -> r.period().equals(period) && r.accession().equals(filing.accession()))
                .distinct().toList();
        FinancingReview review = reviews.size() == 1 ? reviews.getFirst() : null;
        for (Concept concept : FLOWS) {
            List<Observation> observations = facts.stream().filter(f -> concept.equals(f.concept()))
                    .filter(f -> f.value() != null).toList();
            boolean verifiedZero = review != null && ((PROCEEDS.equals(concept) && review.proceedsVerifiedZero())
                    || (REPAYMENTS.equals(concept) && review.repaymentsVerifiedZero()));
            if (observations.isEmpty()) {
                if (verifiedZero) {
                    values.put(concept, new Fact(BigDecimal.ZERO, List.of(), filing, review.source()));
                }
                continue;
            }
            BigDecimal amount = observations.getFirst().value();
            // These standard payment/proceeds concepts report magnitudes. A negative
            // observation needs separate review before it can represent a cash outflow.
            if ((!CFO.equals(concept) && amount.signum() < 0) || (verifiedZero && amount.signum() != 0)
                    || !sameValue(observations, amount)) {
                conflicts.add(concept);
                continue;
            }
            values.put(concept, new Fact(amount, observations, filing,
                    review != null && (PROCEEDS.equals(concept) || REPAYMENTS.equals(concept))
                            ? review.source() : null));
        }
        return new Candidate(filing, values, conflicts, review != null);
    }

    private static Fact usable(Candidate candidate, Concept concept, Set<Concept> conflicts) {
        return conflicts.contains(concept) ? null : candidate.values().get(concept);
    }

    private static BigDecimal baseFcfe(List<Annual> latest, Set<Reason> reasons) {
        if (latest.size() != 3 || latest.stream().anyMatch(Objects::isNull)
                || !latest.get(0).period().start().minusDays(1).equals(latest.get(1).period().end())
                || !latest.get(1).period().start().minusDays(1).equals(latest.get(2).period().end())) {
            reasons.add(INSUFFICIENT_CONSECUTIVE_YEARS);
            return null;
        }
        for (Annual year : latest) {
            if (year.estimatedFcfe() == null) {
                reasons.addAll(year.reasons());
                return null;
            }
            if (year.reportedFcf().signum() <= 0 || year.estimatedFcfe().signum() <= 0) {
                reasons.add(NONPOSITIVE_CASH_FLOW);
            } else if (year.debtProceeds().amount().subtract(year.debtRepayments().amount()).abs()
                    .compareTo(year.reportedFcf().multiply(new BigDecimal("0.20"))) > 0) {
                reasons.add(MATERIAL_NET_BORROWING);
            }
        }
        List<BigDecimal> sorted = latest.stream().map(Annual::estimatedFcfe).sorted().toList();
        if (sorted.getFirst().signum() > 0
                && sorted.getLast().compareTo(sorted.getFirst().multiply(BigDecimal.valueOf(3))) > 0) {
            reasons.add(VOLATILE_FCFE);
        }
        return sorted.get(1);
    }

    private static void assessListing(VerifiedEvidence evidence, Set<Reason> reasons) {
        if (evidence == null || evidence.listingReview() == null) {
            reasons.add(UNVERIFIED_LISTING);
        } else if (evidence.listingReview().coverage() == CompanyFinancials.Coverage.UNSUPPORTED) {
            reasons.add(UNSUPPORTED_LISTING);
        }
    }

    private static Fact selectShares(String cik, LocalDate asOf, Map<String, Filing> filings,
                                     List<Observation> facts, VerifiedEvidence evidence, Set<Reason> reasons) {
        Point point = pointInTime(cik, asOf, filings, facts, SHARES, "shares");
        if (point.fact() == null || point.conflict() || point.fact().amount().signum() <= 0
                || point.fact().amount().stripTrailingZeros().scale() > 0) {
            reasons.add(MISSING_OR_CONFLICTING_SHARES);
            return null;
        }
        Fact fact = point.fact();
        Observation observation = fact.observations().getFirst();
        if (ChronoUnit.DAYS.between(observation.end(), asOf) > 180) {
            reasons.add(STALE_SHARES);
            return null;
        }
        var review = evidence == null ? null : evidence.shareReview();
        if (review == null || !review.shareDate().equals(observation.end())
                || review.verifiedThrough().isBefore(asOf)
                || review.shares().compareTo(fact.amount()) != 0
                || fact.observations().stream().noneMatch(o -> review.accession().equals(o.accessionNumber()))) {
            reasons.add(UNVERIFIED_SHARE_BASIS);
            return null;
        }
        return new Fact(fact.amount(), fact.observations(),
                filings.get(review.accession()), review.source());
    }

    private static Point pointInTime(String cik, LocalDate asOf, Map<String, Filing> filings,
                                     List<Observation> facts, Concept concept, String unit) {
        var available = facts.stream().filter(f -> eligibleObservation(f, cik, asOf))
                .filter(f -> concept.equals(f.concept()) && unit.equals(f.unit()) && f.start() == null
                        && f.value() != null)
                .filter(f -> f.accessionNumber() == null || !filings.containsKey(f.accessionNumber())
                        || !filings.get(f.accessionNumber()).filedAt().isAfter(asOf)).toList();
        LocalDate latest = available.stream().map(Observation::end).max(Comparator.naturalOrder()).orElse(null);
        if (latest == null) {
            return new Point(null, false);
        }
        List<Observation> latestFacts = available.stream().filter(f -> latest.equals(f.end())).toList();
        if (!sameValue(latestFacts, latestFacts.getFirst().value())) {
            return new Point(null, true);
        }
        var verified = latestFacts.stream().filter(f -> filingFor(f, filings, asOf) != null)
                .sorted(Comparator.comparing((Observation f) -> filings.get(f.accessionNumber()).filedAt())
                        .thenComparing(Observation::accessionNumber).reversed()).toList();
        if (verified.isEmpty()) {
            return new Point(null, false);
        }
        Observation chosen = verified.getFirst();
        return new Point(new Fact(chosen.value(), verified, filings.get(chosen.accessionNumber()), null), false);
    }

    private static Filing filingFor(Observation fact, Map<String, Filing> filings, LocalDate asOf) {
        Filing filing = fact.accessionNumber() == null ? null : filings.get(fact.accessionNumber());
        if (filing == null || filing.filedAt().isAfter(asOf) || filing.filedAt().isBefore(fact.end())
                || (fact.filedAt() != null && !fact.filedAt().equals(filing.filedAt()))
                || (fact.form() != null && !fact.form().equals(filing.form()))) {
            return null;
        }
        return filing;
    }

    private static boolean eligibleObservation(Observation fact, String cik, LocalDate asOf) {
        return cik.equals(fact.cik()) && !fact.end().isAfter(asOf)
                && (fact.filedAt() == null || !fact.filedAt().isAfter(asOf));
    }

    private static boolean regular(Observation fact) {
        long days = ChronoUnit.DAYS.between(fact.start(), fact.end()) + 1;
        return days == 364 || days == 365 || days == 366 || days == 371;
    }

    private static boolean sameValue(List<Observation> observations, BigDecimal amount) {
        return observations.stream().allMatch(f -> f.value().compareTo(amount) == 0);
    }

    private static Concept gaap(String tag) {
        return new Concept("us-gaap", tag);
    }

    private record Point(Fact fact, boolean conflict) {}

    private record Candidate(Filing filing, Map<Concept, Fact> values, Set<Concept> conflicts,
                             boolean financingVerified) {
        boolean hasFcf() {
            return values.containsKey(CFO) && values.containsKey(CAPEX);
        }

        boolean complete() {
            return values.size() == FLOWS.size() && conflicts.isEmpty();
        }
    }
}
