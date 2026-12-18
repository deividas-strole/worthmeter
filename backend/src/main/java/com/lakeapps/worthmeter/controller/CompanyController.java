package com.lakeapps.worthmeter.controller;

import com.lakeapps.worthmeter.service.SecTickerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.ResponseEntity;
import com.lakeapps.worthmeter.service.SecCompanyFactsService;

import java.io.IOException;

@RestController
public class CompanyController {

    private final SecTickerService secTickerService;
    private final SecCompanyFactsService secCompanyFactsService;

    public CompanyController(
            SecTickerService secTickerService,
            SecCompanyFactsService secCompanyFactsService) {

        this.secTickerService = secTickerService;
        this.secCompanyFactsService = secCompanyFactsService;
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
}