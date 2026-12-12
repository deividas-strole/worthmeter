package com.worthmeter.backend.api;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.worthmeter.backend.financials.CompanyFinancials.Coverage;
import com.worthmeter.backend.financials.CompanyFinancials.Reason;
import com.worthmeter.backend.financials.CompanyFinancials.VerifiedEvidence;
import com.worthmeter.backend.financials.CompanyFinancialsService;
import com.worthmeter.backend.financials.ValuationEvidenceSource;
import com.worthmeter.backend.sec.SecCompanyDataService;
import com.worthmeter.backend.sec.SecCompanyProfileParser;

@RestController
@RequestMapping("/api/v1/companies")
final class CompanyController {
    private final CompanyResolver resolver;
    private final SecCompanyDataService sec;
    private final SecCompanyProfileParser profileParser;
    private final CompanyFinancialsService financials;
    private final CompanyFinancialsMapper mapper;
    private final ObjectProvider<ValuationEvidenceSource> evidenceSources;
    private final Clock clock;

    CompanyController(CompanyResolver resolver, SecCompanyDataService sec, SecCompanyProfileParser profileParser,
                      CompanyFinancialsService financials, CompanyFinancialsMapper mapper,
                      ObjectProvider<ValuationEvidenceSource> evidenceSources, Clock clock) {
        this.resolver = resolver;
        this.sec = sec;
        this.profileParser = profileParser;
        this.financials = financials;
        this.mapper = mapper;
        this.evidenceSources = evidenceSources;
        this.clock = clock;
    }

    @GetMapping("/search")
    CompanyResponses.Search search(@RequestParam(name = "q", required = false) String query,
                                   @RequestParam(name = "limit", required = false) String limit) {
        return resolver.search(query, limit);
    }

    @GetMapping("/{ticker}/profile")
    CompanyResponses.Profile profile(@PathVariable("ticker") String ticker,
                                     @RequestParam(name = "cik", required = false) String cik) {
        var selection = resolver.resolve(ticker, cik);
        var company = selection.identity();
        var submissions = sec.submissions(company.cik());
        var profile = profileParser.parse(submissions);
        var evidence = evidence(company, LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC));
        var review = evidence == null ? null : evidence.listingReview();

        CompanyResponses.Coverage coverage;
        String currency = null;
        if (review == null) {
            coverage = new CompanyResponses.Coverage("UNVERIFIED",
                    List.of(CompanyFinancialsMapper.reason(Reason.UNVERIFIED_LISTING)));
        } else if (review.coverage() == Coverage.ELIGIBLE) {
            coverage = new CompanyResponses.Coverage("SUPPORTED", List.of());
            currency = "USD";
        } else {
            coverage = new CompanyResponses.Coverage("UNSUPPORTED",
                    List.of(CompanyFinancialsMapper.reason(Reason.UNSUPPORTED_LISTING)));
        }

        return new CompanyResponses.Profile(company.ticker(), company.name(), company.cik(), profile.sic(),
                profile.industry(), currency, coverage,
                new CompanyResponses.ProfileSources(selection.directoryRetrievedAt(), submissions.retrievedAt()), false);
    }

    @GetMapping("/{ticker}/financials")
    CompanyResponses.Financials financials(@PathVariable("ticker") String ticker,
                                           @RequestParam(name = "cik", required = false) String cik) {
        var company = resolver.resolve(ticker, cik).identity();
        LocalDate asOf = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        return mapper.map(financials.loadWithSources(company.cik(), company.ticker(), asOf,
                evidence(company, asOf)));
    }

    private VerifiedEvidence evidence(CompanyResponses.Identity company, LocalDate asOf) {
        ValuationEvidenceSource source = evidenceSources.getIfAvailable();
        if (source == null) {
            return null;
        }
        var evidence = source.find(company.cik(), company.ticker(), asOf).orElse(null);
        if (evidence != null && (!company.cik().equals(evidence.cik()) || !company.ticker().equals(evidence.listing()))) {
            throw new IllegalStateException("Evidence does not match requested listing.");
        }
        return evidence;
    }
}
