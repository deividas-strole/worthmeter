package com.worthmeter.backend.financials;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.worthmeter.backend.sec.SecFactExtractor.Observation;
import com.worthmeter.backend.sec.SecFilingContextParser.Filing;

public record CompanyFinancials(String cik, String listing, LocalDate asOf, List<Annual> annual,
                                List<Fact> balances, Fact verifiedShares, BigDecimal eligibleBaseFcfe,
                                Set<Reason> reasons, List<LocalDate> basePeriodEnds,
                                Set<Reason> eligibilityReasons, Set<Reason> warnings) {
    public CompanyFinancials {
        annual = List.copyOf(annual);
        balances = List.copyOf(balances);
        reasons = Set.copyOf(reasons);
        basePeriodEnds = List.copyOf(basePeriodEnds);
        eligibilityReasons = Set.copyOf(eligibilityReasons);
        warnings = Set.copyOf(warnings);
    }

    public record Period(LocalDate start, LocalDate end) {}

    public record Fact(BigDecimal amount, List<Observation> observations, Filing filing, URI reviewSource) {
        public Fact {
            observations = List.copyOf(observations);
        }

        public URI filingSource() {
            return filing.source();
        }
    }

    public record Annual(Period period, Fact operatingCashFlow, Fact capex, Fact debtProceeds,
                         Fact debtRepayments, BigDecimal reportedFcf, BigDecimal estimatedFcfe,
                         Set<Reason> reasons, List<Observation> conflictingObservations) {
        public Annual {
            reasons = Set.copyOf(reasons);
            conflictingObservations = List.copyOf(conflictingObservations);
        }
    }

    public enum Reason {
        MISSING_FILING_CONTEXT, INCOMPLETE_ANNUAL_DATA, CONFLICTING_FILING_FACTS,
        UNVERIFIED_FINANCING, INSUFFICIENT_CONSECUTIVE_YEARS, NONPOSITIVE_CASH_FLOW,
        VOLATILE_FCFE, MATERIAL_NET_BORROWING, UNSUPPORTED_LISTING, UNVERIFIED_LISTING,
        MISSING_OR_CONFLICTING_SHARES, STALE_SHARES, UNVERIFIED_SHARE_BASIS
    }

    public enum Coverage { ELIGIBLE, UNSUPPORTED }

    /** Evidence must be specific to the listing, filing, and dates under review. */
    public record VerifiedEvidence(String cik, String listing, ListingReview listingReview,
                                   ShareReview shareReview, List<FinancingReview> financing) {
        public VerifiedEvidence {
            Objects.requireNonNull(cik);
            Objects.requireNonNull(listing);
            financing = List.copyOf(financing);
        }
    }

    public record ListingReview(Coverage coverage, URI source) {
        public ListingReview {
            Objects.requireNonNull(coverage);
            Objects.requireNonNull(source);
        }
    }

    public record ShareReview(LocalDate shareDate, String accession, LocalDate verifiedThrough,
                              BigDecimal shares, URI source) {
        public ShareReview {
            Objects.requireNonNull(shareDate);
            Objects.requireNonNull(accession);
            Objects.requireNonNull(verifiedThrough);
            Objects.requireNonNull(shares);
            Objects.requireNonNull(source);
        }
    }

    /** Confirms that the two mapped debt flows cover this filing and period without overlap. */
    public record FinancingReview(Period period, String accession, boolean proceedsVerifiedZero,
                                  boolean repaymentsVerifiedZero, URI source) {
        public FinancingReview {
            Objects.requireNonNull(period);
            Objects.requireNonNull(accession);
            Objects.requireNonNull(source);
        }
    }
}
