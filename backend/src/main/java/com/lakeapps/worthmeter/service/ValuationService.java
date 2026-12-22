package com.lakeapps.worthmeter.service;

import com.lakeapps.worthmeter.dto.ValuationResponse;
import com.lakeapps.worthmeter.service.SecCompanyFactsService.AnnualFreeCashFlow;
import com.lakeapps.worthmeter.service.SecCompanyFactsService.SharesOutstanding;
import com.lakeapps.worthmeter.service.SecTickerService.Company;
import com.lakeapps.worthmeter.validation.ValidationResult;
import com.lakeapps.worthmeter.valuation.DcfCalculator;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
public class ValuationService {

    private final SecCompanyFactsService sec;
    private final ValuationInputValidator validator;

    public ValuationService(SecCompanyFactsService sec,
                            ValuationInputValidator validator) {
        this.sec = sec;
        this.validator = validator;
    }

    private record Inputs(
            ValidationResult validation,
            List<AnnualFreeCashFlow> history,
            SharesOutstanding shares
    ) {
        static Inputs unavailable(String reason) {
            return new Inputs(
                    ValidationResult.unsupported(reason),
                    List.of(),
                    null
            );
        }
    }

    private Inputs loadInputs(Company company)
            throws IOException, InterruptedException {

        var profile = sec.getCompanyProfile(company.cik());

        var problem = validator.validateCompanyProfile(
                profile, company
        );

        if (problem.isPresent()) {
            return Inputs.unavailable(problem.get());
        }

        var facts = sec.loadCompanyFacts(company.cik());

        List<AnnualFreeCashFlow> history;

        try {
            history = sec.extractAnnualFreeCashFlows(facts);
        } catch (SecCompanyFactsService.ConflictingCashFlow conflict) {
            return Inputs.unavailable(conflict.getMessage());
        }

        problem = validator.validateCashFlowHistory(history);

        if (problem.isPresent()) {
            return Inputs.unavailable(problem.get());
        }

        var shares = sec.getLatestSharesOutstanding(
                company, profile, facts
        ).orElse(null);

        var validation = validator.assessShares(
                company, facts, shares
        );

        return new Inputs(validation, history, shares);
    }

    public ValidationResult validate(Company company)
            throws IOException, InterruptedException {

        return loadInputs(company).validation();
    }

    public ValuationResponse value(Company company)
            throws IOException, InterruptedException {

        var inputs = loadInputs(company);
        var validation = inputs.validation();

        if (!validation.valid()) {
            return unsupported(company, validation.reason());
        }

        var cashFlows = inputs.history().stream()
                .map(AnnualFreeCashFlow::freeCashFlowUsd)
                .toList();

        var shares = inputs.shares();

        var estimate = DcfCalculator.calculate(
                cashFlows, shares.shares()
        );

        if (estimate.estimatedValuePerShare().signum() == 0) {
            return unsupported(company,
                    "The estimate is too small to display in whole cents.");
        }

        var latest = inputs.history().getFirst();

        var source = new ValuationResponse.Source(
                "SEC EDGAR",
                latest.end(),
                latest.accessionNumber(),
                shares.asOf(),
                shares.accessionNumber()
        );

        var assumptions = new ValuationResponse.Assumptions(
                estimate.forecastYears(),
                estimate.growthRate(),
                estimate.discountRate(),
                estimate.terminalGrowthRate()
        );

        return new ValuationResponse(
                company.ticker(),
                company.name(),
                company.cik(),
                validation.status(),
                validation.reason(),
                estimate.estimatedValuePerShare(),
                "USD",
                source,
                assumptions
        );
    }

    private ValuationResponse unsupported(
            Company company, String reason) {

        return new ValuationResponse(
                company.ticker(),
                company.name(),
                company.cik(),
                ValidationResult.Status.UNSUPPORTED,
                reason,
                null,
                null,
                null,
                null
        );
    }
}