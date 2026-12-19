package com.lakeapps.worthmeter.controller;

import com.lakeapps.worthmeter.service.SecTickerService;
import com.lakeapps.worthmeter.service.SecCompanyFactsService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import com.lakeapps.worthmeter.service.ValuationInputValidator;

@RestController
public class CompanyController {

    private final SecTickerService secTickerService;
    private final SecCompanyFactsService secCompanyFactsService;
    private final ValuationInputValidator valuationInputValidator;

    public CompanyController(
            SecTickerService secTickerService,
            SecCompanyFactsService secCompanyFactsService,
            ValuationInputValidator valuationInputValidator) {

        this.secTickerService = secTickerService;
        this.secCompanyFactsService = secCompanyFactsService;
        this.valuationInputValidator = valuationInputValidator;
    }

    public record ValidationResult(
            boolean valid,
            String reason
    ) {}

    @GetMapping("/api/companies/validate")
    public ResponseEntity<ValidationResult> validate(
            @RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        Optional<SecTickerService.Company> company =
                secTickerService.findByTicker(ticker);

        if (company.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        int cik = company.get().cik();

        Optional<String> problem =
                valuationInputValidator.validateCompanyProfile(
                        secCompanyFactsService.getCompanyProfile(cik)
                );

        if (problem.isEmpty()) {
            problem = valuationInputValidator.validateCashFlowHistory(
                    secCompanyFactsService.getAnnualFreeCashFlows(cik)
            );
        }

        if (problem.isEmpty()) {
            problem = valuationInputValidator.validateSharesOutstanding(
                    secCompanyFactsService
                            .getLatestSharesOutstanding(cik)
                            .orElse(null)
            );
        }

        return ResponseEntity.ok(new ValidationResult(
                problem.isEmpty(),
                problem.orElse(null)
        ));
    }

    @GetMapping(value = "/api/companies/tickers",
            produces = "application/json")
    public String getTickers()
            throws IOException, InterruptedException {

        return secTickerService.getTickerDirectory();
    }

    @GetMapping("/api/companies/search")
    public ResponseEntity<SecTickerService.Company> search(
            @RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        return ResponseEntity.of(
                secTickerService.findByTicker(ticker)
        );
    }

    @GetMapping(value = "/api/companies/financials",
            produces = "application/json")
    public ResponseEntity<String> getFinancials(
            @RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        var company = secTickerService.findByTicker(ticker);

        if (company.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        String financials = secCompanyFactsService.getCompanyFacts(
                company.get().cik()
        );

        return ResponseEntity.ok(financials);
    }

    @GetMapping("/api/companies/operating-cash-flow")
    public ResponseEntity<List<SecCompanyFactsService.AnnualCashFlow>>
    getOperatingCashFlow(@RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        var company = secTickerService.findByTicker(ticker);

        if (company.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var cashFlows = secCompanyFactsService
                .getAnnualOperatingCashFlows(company.get().cik());

        if (cashFlows.isEmpty()) {
            return ResponseEntity.status(422).build();
        }

        return ResponseEntity.ok(cashFlows);
    }

    @GetMapping("/api/companies/free-cash-flow")
    public ResponseEntity<List<SecCompanyFactsService.AnnualFreeCashFlow>>
    getFreeCashFlow(@RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        var company = secTickerService.findByTicker(ticker);

        if (company.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var cashFlows = secCompanyFactsService
                .getAnnualFreeCashFlows(company.get().cik());

        if (cashFlows.isEmpty()) {
            return ResponseEntity.status(422).build();
        }

        return ResponseEntity.ok(cashFlows);
    }

    @GetMapping("/api/companies/shares-outstanding")
    public ResponseEntity<SecCompanyFactsService.SharesOutstanding>
    getSharesOutstanding(@RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        var company = secTickerService.findByTicker(ticker);

        if (company.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        var shares = secCompanyFactsService
                .getLatestSharesOutstanding(company.get().cik());

        if (shares.isEmpty()) {
            return ResponseEntity.status(422).build();
        }

        return ResponseEntity.ok(shares.get());
    }

    @GetMapping("/api/companies/cash")
    public ResponseEntity<SecCompanyFactsService.BalanceSheetFact>
    getCash(@RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        Optional<SecTickerService.Company> company =
                secTickerService.findByTicker(ticker);

        if (company.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Optional<SecCompanyFactsService.BalanceSheetFact> cash =
                secCompanyFactsService.getLatestCashAndCashEquivalents(
                        company.get().cik()
                );

        if (cash.isEmpty()) {
            return ResponseEntity.status(422).build();
        }

        return ResponseEntity.ok(cash.get());
    }

    @GetMapping("/api/companies/debt")
    public ResponseEntity<SecCompanyFactsService.DebtBalances>
    getDebt(@RequestParam("ticker") String ticker)
            throws IOException, InterruptedException {

        if (ticker.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        Optional<SecTickerService.Company> company =
                secTickerService.findByTicker(ticker);

        if (company.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Optional<SecCompanyFactsService.DebtBalances> debt =
                secCompanyFactsService.getDebtBalances(
                        company.get().cik()
                );

        if (debt.isEmpty()) {
            return ResponseEntity.status(422).build();
        }

        return ResponseEntity.ok(debt.get());
    }
}