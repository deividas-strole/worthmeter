package com.worthmeter.backend.financials;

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
        AnnualFinancialNormalizer.validateRequest(cik, listing, asOf, evidence);
        var filings = filingParser.parse(sec.submissions(cik));
        var facts = extractor.extract(sec.companyFacts(cik), AnnualFinancialNormalizer.CONCEPTS);
        return normalizer.normalize(cik, listing, asOf, filings, facts, evidence);
    }
}
