package com.worthmeter.backend.api;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

final class CompanyResponses {
    private CompanyResponses() {}

    record Identity(String ticker, String name, String cik) {}
    record Reason(String code, String message) {}
    record Search(List<Identity> results, Instant retrievedAt, boolean stale) {}
    record Coverage(String status, List<Reason> reasons) {}
    record ProfileSources(Instant tickerDirectory, Instant submissions) {}
    record Profile(String ticker, String name, String cik, String sic, String industry, String currency,
                   Coverage coverage, ProfileSources retrievedAt, boolean stale) {}
    record FinancialSources(Instant submissions, Instant companyFacts) {}
    record Financials(String ticker, String cik, LocalDate asOf, String currency, List<Annual> annualCashFlows,
                      PointFact cashAndEquivalents, PointFact currentLongTermDebt, PointFact noncurrentLongTermDebt,
                      PointFact totalDebt, ShareFact sharesOutstanding, Eligibility valuationEligibility,
                      ValuationInputs valuationInputs, FinancialSources retrievedAt, boolean stale,
                      List<Reason> warnings) {}
    record Annual(Integer fiscalYear, LocalDate periodStart, LocalDate periodEnd,
                  ReportedFact operatingCashFlow, ReportedFact capitalExpenditures, DerivedFact reportedFreeCashFlow,
                  ReportedFact debtProceeds, ReportedFact debtRepayments, DerivedFact estimatedFcfe,
                  List<Reason> warnings) {}
    record Provenance(String taxonomy, String concept, String accessionNumber, String form,
                      LocalDate periodStart, LocalDate periodEnd, LocalDate filedAt, URI filingUrl,
                      URI sourceUrl, Instant retrievedAt, URI reviewSourceUrl) {}
    record ReportedFact(String amount, String unit, Provenance provenance) {}
    record DerivedFact(String amount, String unit, List<String> inputs) {}
    record PointFact(String amount, String unit, LocalDate asOf, Provenance provenance) {}
    record ShareFact(String amount, String unit, LocalDate asOf, String basis, Provenance provenance) {}
    record Eligibility(boolean supported, List<Reason> reasons) {}
    record BaseFcfe(String amount, String unit, List<LocalDate> periodEnds) {}
    record ShareInput(String amount, String unit, LocalDate asOf, String basis) {}
    record ValuationInputs(String methodVersion, LocalDate valuationDate, BaseFcfe baseFcfe,
                           ShareInput sharesOutstanding) {}
}
