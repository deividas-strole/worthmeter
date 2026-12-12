package com.worthmeter.backend.financials;

import java.time.Instant;
import java.time.LocalDate;

import org.springframework.stereotype.Service;

import com.worthmeter.backend.financials.CompanyFinancials.VerifiedEvidence;
import com.worthmeter.backend.sec.SecCompanyDataService;
import com.worthmeter.backend.sec.SecFactExtractor;
import com.worthmeter.backend.sec.SecFilingContextParser;

@Service
public class CompanyFinancialsService {
    private final SecCompanyDataService sec;
    private final SecFactExtractor extractor;
    private final SecFilingContextParser filingParser;
    private final AnnualFinancialNormalizer normalizer;

    CompanyFinancialsService(SecCompanyDataService sec, SecFactExtractor extractor,
                            SecFilingContextParser filingParser, AnnualFinancialNormalizer normalizer) {
        this.sec = sec;
        this.extractor = extractor;
        this.filingParser = filingParser;
        this.normalizer = normalizer;
    }

    public CompanyFinancials load(String cik, String listing, LocalDate asOf, VerifiedEvidence evidence) {
        return loadWithSources(cik, listing, asOf, evidence).financials();
    }

    public Result loadWithSources(String cik, String listing, LocalDate asOf, VerifiedEvidence evidence) {
        AnnualFinancialNormalizer.validateRequest(cik, listing, asOf, evidence);
        var submissions = sec.submissions(cik);
        var filings = filingParser.parse(submissions);
        var companyFacts = sec.companyFacts(cik);
        var facts = extractor.extract(companyFacts, AnnualFinancialNormalizer.CONCEPTS);
        return new Result(normalizer.normalize(cik, listing, asOf, filings, facts, evidence),
                submissions.retrievedAt(), companyFacts.retrievedAt());
    }

    public record Result(CompanyFinancials financials, Instant submissions, Instant companyFacts) {}
}
