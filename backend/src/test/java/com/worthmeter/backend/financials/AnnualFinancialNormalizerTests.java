package com.worthmeter.backend.financials;

import static com.worthmeter.backend.financials.AnnualFinancialNormalizer.*;
import static com.worthmeter.backend.financials.CompanyFinancials.Reason.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.worthmeter.backend.financials.CompanyFinancials.*;
import com.worthmeter.backend.sec.SecFactExtractor.Concept;
import com.worthmeter.backend.sec.SecFactExtractor.Observation;
import com.worthmeter.backend.sec.SecFilingContextParser.Filing;

class AnnualFinancialNormalizerTests {
    private static final String CIK = "0000000017";
    private static final LocalDate AS_OF = LocalDate.parse("2026-03-01");
    private static final LocalDate SHARE_DATE = LocalDate.parse("2026-02-01");
    private static final URI SOURCE = URI.create("https://example.org/fictional-filing");
    private final AnnualFinancialNormalizer normalizer = new AnnualFinancialNormalizer();
    private final Map<String, Filing> filings = new HashMap<>();
    private final List<Observation> observations = new ArrayList<>();
    private final List<FinancingReview> reviews = new ArrayList<>();
    private final Period first = period("2022-10-02", "2023-09-30");
    private final Period second = period("2023-10-01", "2024-09-28");
    private final Period third = period("2024-09-29", "2025-09-27");

    @Test
    void verifiesConsecutive52And53WeekYearsAndUsesMedian() {
        Period year53 = period("2022-09-25", "2023-09-30");
        three(year53, 95, 102, 110);
        var results = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF);
        assertThat(results.annual()).extracting(Annual::period).containsExactly(year53, second, third);
        assertThat(results.eligibleBaseFcfe()).isEqualByComparingTo("82");
        assertThat(results.verifiedShares().amount()).isEqualByComparingTo("1000");
        assertThat(results.annual().get(1).reportedFcf()).isEqualByComparingTo("82");
    }

    @Test
    void neverBackfillsPastMissingYearOrUsesPartialOrForeignPeriod() {
        addAnnual(first, "2023", 95, 20, 0, 0, true);
        addAnnual(third, "2025", 110, 20, 0, 0, true);
        filings.put("2024", filing("2024", "10-K", second.end()));
        add(CFO, "CAD", second, "2024", "100");
        add(CFO, "USD", period("2024-01-01", "2024-09-28"), "2024", "100");
        addShares(SHARE_DATE);
        var result = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF);
        assertThat(result.annual()).extracting(Annual::period).containsExactly(first, third);
        assertThat(result.eligibleBaseFcfe()).isNull();
        assertThat(result.reasons()).contains(INSUFFICIENT_CONSECUTIVE_YEARS);
    }

    @Test
    void newerTransitionPeriodPreventsUsingThreeOlderRegularYears() {
        three(first, 95, 102, 110);
        LocalDate transitionEnd = LocalDate.parse("2025-12-31");
        filings.put("transition", filing("transition", "10-KT", transitionEnd));
        add(CFO, "USD", new Period(third.end().plusDays(1), transitionEnd), "transition", "50");
        var result = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF);
        assertThat(result.annual()).extracting(Annual::period).containsExactly(first, second, third);
        assertThat(result.eligibleBaseFcfe()).isNull();
        assertThat(result.reasons()).contains(INCOMPLETE_ANNUAL_DATA, INSUFFICIENT_CONSECUTIVE_YEARS);
    }

    @Test
    void prefersCompleteRestatementAndPreservesDuplicateProvenance() {
        three(first, 95, 102, 110);
        addAnnual(third, "amendment", 120, 25, 12, 10, true);
        add(CFO, "USD", third, "amendment", "120.00");
        var row = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF).annual().getLast();
        assertThat(row.reportedFcf()).isEqualByComparingTo("95");
        assertThat(row.estimatedFcfe()).isEqualByComparingTo("97");
        assertThat(row.operatingCashFlow().observations()).hasSize(2);
    }

    @Test
    void showsRestatedFcfWhileItsFinancingReviewIsPending() {
        three(first, 95, 102, 110);
        addAnnual(third, "amendment", 120, 25, 12, 10, false);
        var result = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF);
        assertThat(result.annual().getLast().reportedFcf()).isEqualByComparingTo("95");
        assertThat(result.annual().getLast().estimatedFcfe()).isNull();
        assertThat(result.reasons()).contains(UNVERIFIED_FINANCING);
    }

    @Test
    void changedPartialRestatementBlocksValuationAndPreservesOtherFacts() {
        three(first, 95, 102, 110);
        filings.put("amendment", filing("amendment", "10-K/A", third.end()));
        add(CFO, "USD", third, "amendment", "120");
        var result = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF);
        var row = result.annual().getLast();
        assertThat(row.capex().amount()).isEqualByComparingTo("20");
        assertThat(row.reportedFcf()).isNull();
        assertThat(row.conflictingObservations()).extracting(Observation::accessionNumber)
                .containsExactlyInAnyOrder("2025", "amendment");
        assertThat(result.eligibleBaseFcfe()).isNull();
        assertThat(result.reasons()).contains(CONFLICTING_FILING_FACTS);
    }

    @Test
    void missingRepaymentRequiresSourceLinkedZeroEvidence() {
        addAnnual(third, "2025", 100, 20, 0, 0, false);
        observations.removeIf(f -> REPAYMENTS.equals(f.concept()));
        var before = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF).annual().getLast();
        assertThat(before.reportedFcf()).isEqualByComparingTo("80");
        assertThat(before.debtProceeds().amount()).isEqualByComparingTo("0");
        assertThat(before.debtRepayments()).isNull();
        assertThat(before.estimatedFcfe()).isNull();
        reviews.add(new FinancingReview(third, "2025", false, true, SOURCE));
        var after = normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF).annual().getLast();
        assertThat(after.estimatedFcfe()).isEqualByComparingTo("80");
        assertThat(after.debtRepayments().reviewSource()).isEqualTo(SOURCE);
    }

    @Test
    void acceptsExactStabilityThresholdsAndBlocksAmountsAboveThem() {
        addAnnual(first, "2023", 60, 10, 0, 0, true);
        addAnnual(second, "2024", 100, 20, 0, 0, true);
        addAnnual(third, "2025", 135, 10, 25, 0, true);
        addShares(SHARE_DATE);
        var evidence = verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE);
        assertThat(normalize(evidence, AS_OF).eligibleBaseFcfe()).isEqualByComparingTo("80");
        observations.removeIf(f -> f.accessionNumber().equals("2025") && PROCEEDS.equals(f.concept()));
        add(PROCEEDS, "USD", third, "2025", "25.01");
        var result = normalize(evidence, AS_OF);
        assertThat(result.eligibleBaseFcfe()).isNull();
        assertThat(result.reasons()).contains(VOLATILE_FCFE, MATERIAL_NET_BORROWING);
    }

    @Test
    void checksShareAgeListingAndEvidenceCutoff() {
        LocalDate date = AS_OF.minusDays(180);
        addShares(date);
        assertThat(normalize(verified(AS_OF, date, Coverage.ELIGIBLE), AS_OF).verifiedShares()).isNotNull();
        assertThat(normalize(verified(AS_OF.plusDays(1), date, Coverage.ELIGIBLE), AS_OF.plusDays(1)).reasons())
                .contains(STALE_SHARES);
        assertThat(normalize(verified(AS_OF.minusDays(1), date, Coverage.UNSUPPORTED), AS_OF).reasons())
                .contains(UNSUPPORTED_LISTING, UNVERIFIED_SHARE_BASIS);
        assertThat(normalize(null, AS_OF).reasons()).contains(UNVERIFIED_LISTING);
    }

    @Test
    void flagsConflictingSharesAndRejectsEvidenceForAnotherListing() {
        addShares(SHARE_DATE);
        add(SHARES, "shares", new Period(null, SHARE_DATE), "shares", "1001");
        assertThat(normalize(verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE), AS_OF).reasons())
                .contains(MISSING_OR_CONFLICTING_SHARES);
        assertThatThrownBy(() -> normalizer.normalize(CIK, "OTHER", AS_OF, filings, observations,
                verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ignoresFutureRestatementButBlocksUnknownFilingForCurrentBase() {
        three(first, 95, 102, 110);
        filings.put("future", new Filing("future", "10-K/A", AS_OF.plusDays(1), third.end(), SOURCE));
        add(CFO, "USD", third, "future", "500");
        var evidence = verified(AS_OF, SHARE_DATE, Coverage.ELIGIBLE);
        assertThat(normalize(evidence, AS_OF).eligibleBaseFcfe()).isEqualByComparingTo("82");
        filings.put("unknown", filing("unknown", "10-K/A", third.end()));
        add(CFO, "USD", third, "unknown", "500");
        filings.remove("unknown");
        var results = normalize(evidence, AS_OF);
        assertThat(results.reasons()).contains(MISSING_FILING_CONTEXT);
        assertThat(results.eligibleBaseFcfe()).isNull();
    }

    private void three(Period firstYear, int cfo1, int cfo2, int cfo3) {
        addAnnual(firstYear, "2023", cfo1, 20, 0, 0, true);
        addAnnual(second, "2024", cfo2, 20, 0, 0, true);
        addAnnual(third, "2025", cfo3, 20, 0, 0, true);
        addShares(SHARE_DATE);
    }

    private void addAnnual(Period period, String id, int cfo, int capex, int proceeds, int repaid, boolean reviewed) {
        filings.put(id, filing(id, "amendment".equals(id) ? "10-K/A" : "10-K", period.end()));
        add(CFO, "USD", period, id, Integer.toString(cfo));
        add(CAPEX, "USD", period, id, Integer.toString(capex));
        add(PROCEEDS, "USD", period, id, Integer.toString(proceeds));
        add(REPAYMENTS, "USD", period, id, Integer.toString(repaid));
        if (reviewed) {
            reviews.add(new FinancingReview(period, id, false, false, SOURCE));
        }
    }

    private void addShares(LocalDate date) {
        filings.put("shares", filing("shares", "10-Q", date));
        add(SHARES, "shares", new Period(null, date), "shares", "1000");
    }

    private void add(Concept concept, String unit, Period period, String id, String amount) {
        Filing filing = filings.get(id);
        observations.add(new Observation(CIK, concept, unit, new BigDecimal(amount), period.start(), period.end(),
                id, filing.filedAt(), filing.form(), null, null, null, SOURCE, Instant.EPOCH));
    }

    private static Filing filing(String id, String form, LocalDate end) {
        return new Filing(id, form, end.plusDays("10-K/A".equals(form) ? 60 : 20), end, SOURCE);
    }

    private VerifiedEvidence verified(LocalDate reviewedThrough, LocalDate shareDate, Coverage coverage) {
        return new VerifiedEvidence(CIK, "EXMP", new ListingReview(coverage, SOURCE),
                new ShareReview(shareDate, "shares", reviewedThrough, new BigDecimal("1000"), SOURCE), reviews);
    }

    private CompanyFinancials normalize(VerifiedEvidence evidence, LocalDate asOf) {
        return normalizer.normalize(CIK, "EXMP", asOf, filings, observations, evidence);
    }

    private static Period period(String start, String end) {
        return new Period(LocalDate.parse(start), LocalDate.parse(end));
    }
}
