package com.worthmeter.backend.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.worthmeter.backend.financials.CompanyFinancials;
import com.worthmeter.backend.financials.CompanyFinancials.Fact;
import com.worthmeter.backend.financials.CompanyFinancials.Reason;
import com.worthmeter.backend.financials.CompanyFinancialsService;
import com.worthmeter.backend.sec.SecFactExtractor.Observation;

@Component
final class CompanyFinancialsMapper {
    private static final String USD = "USD";
    private static final String SHARES = "shares";
    private static final String SHARE_BASIS = "COMMON_POINT_IN_TIME";

    CompanyResponses.Financials map(CompanyFinancialsService.Result loaded) {
        CompanyFinancials data = loaded.financials();
        var shares = shares(data.verifiedShares());
        boolean supported = data.eligibleBaseFcfe() != null && shares != null;
        var inputs = supported
                ? new CompanyResponses.ValuationInputs("FCFE_DCF_V1", data.asOf(),
                        new CompanyResponses.BaseFcfe(decimal(data.eligibleBaseFcfe()), USD, data.basePeriodEnds()),
                        new CompanyResponses.ShareInput(shares.amount(), SHARES, shares.asOf(), SHARE_BASIS))
                : null;
        var annual = data.annual().stream().map(CompanyFinancialsMapper::annual).toList();
        String currency = annual.isEmpty() && data.balances().isEmpty() ? null : USD;
        return new CompanyResponses.Financials(data.listing(), data.cik(), data.asOf(), currency, annual,
                balance(data, "CashAndCashEquivalentsAtCarryingValue"), balance(data, "LongTermDebtCurrent"),
                balance(data, "LongTermDebtNoncurrent"), null, shares,
                new CompanyResponses.Eligibility(supported, reasons(data.eligibilityReasons())), inputs,
                new CompanyResponses.FinancialSources(loaded.submissions(), loaded.companyFacts()), false,
                reasons(data.warnings()));
    }

    private static CompanyResponses.Annual annual(CompanyFinancials.Annual row) {
        var fiscalYears = Stream.of(row.operatingCashFlow(), row.capex())
                .filter(Objects::nonNull)
                .filter(fact -> row.period().end().equals(fact.filing().reportDate()))
                .flatMap(fact -> fact.observations().stream())
                .map(Observation::fiscalYear).filter(Objects::nonNull).distinct().toList();
        return new CompanyResponses.Annual(fiscalYears.size() == 1 ? fiscalYears.getFirst() : null,
                row.period().start(), row.period().end(),
                reported(row.operatingCashFlow()), reported(row.capex()),
                derived(row.reportedFcf(), "operatingCashFlow", "capitalExpenditures"),
                reported(row.debtProceeds()), reported(row.debtRepayments()),
                derived(row.estimatedFcfe(), "operatingCashFlow", "capitalExpenditures", "debtProceeds", "debtRepayments"),
                reasons(row.reasons()));
    }

    private static CompanyResponses.ReportedFact reported(Fact fact) {
        return fact == null ? null
                : new CompanyResponses.ReportedFact(decimal(fact.amount()), USD, provenance(fact));
    }

    private static CompanyResponses.DerivedFact derived(BigDecimal amount, String... inputs) {
        return amount == null ? null : new CompanyResponses.DerivedFact(decimal(amount), USD, List.of(inputs));
    }

    private static CompanyResponses.PointFact balance(CompanyFinancials data, String tag) {
        return data.balances().stream().filter(fact -> fact.observations().getFirst().concept().tag().equals(tag))
                .findFirst().map(fact -> new CompanyResponses.PointFact(decimal(fact.amount()), USD,
                        fact.observations().getFirst().end(), provenance(fact))).orElse(null);
    }

    private static CompanyResponses.ShareFact shares(Fact fact) {
        return fact == null ? null : new CompanyResponses.ShareFact(decimal(fact.amount()), SHARES,
                fact.observations().getFirst().end(), SHARE_BASIS, provenance(fact));
    }

    private static CompanyResponses.Provenance provenance(Fact fact) {
        var filing = fact.filing();
        Observation observation = fact.observations().stream()
                .filter(item -> filing.accession().equals(item.accessionNumber())).findFirst().orElse(null);
        return new CompanyResponses.Provenance(
                observation == null ? null : observation.concept().taxonomy(),
                observation == null ? null : observation.concept().tag(),
                filing.accession(), filing.form(),
                observation == null ? null : observation.start(), observation == null ? null : observation.end(),
                filing.filedAt(), filing.source(), observation == null ? null : observation.source(),
                observation == null ? null : observation.retrievedAt(), fact.reviewSource());
    }

    static String decimal(BigDecimal value) {
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static List<CompanyResponses.Reason> reasons(Set<Reason> reasons) {
        return reasons.stream().sorted().map(CompanyFinancialsMapper::reason).toList();
    }

    static CompanyResponses.Reason reason(Reason reason) {
        String message = switch (reason) {
            case MISSING_FILING_CONTEXT -> "Filing metadata is missing for one or more observations.";
            case INCOMPLETE_ANNUAL_DATA -> "At least one annual period has incomplete data.";
            case CONFLICTING_FILING_FACTS -> "One or more filing observations conflict.";
            case UNVERIFIED_FINANCING -> "Debt financing flows have not been verified.";
            case INSUFFICIENT_CONSECUTIVE_YEARS -> "Three consecutive eligible annual periods are required.";
            case NONPOSITIVE_CASH_FLOW -> "A required annual cash flow is zero or negative.";
            case VOLATILE_FCFE -> "The annual equity cash flows exceed the allowed spread.";
            case MATERIAL_NET_BORROWING -> "Net borrowing exceeds the limit for automatic valuation.";
            case UNSUPPORTED_LISTING -> "This listing is outside MVP valuation coverage.";
            case UNVERIFIED_LISTING -> "Listing coverage has not been verified.";
            case MISSING_OR_CONFLICTING_SHARES -> "The latest common-share observations are missing or conflict.";
            case STALE_SHARES -> "The common-share observation is more than 180 days old.";
            case UNVERIFIED_SHARE_BASIS -> "The common-share basis has not been verified.";
        };
        return new CompanyResponses.Reason(reason.name(), message);
    }
}
