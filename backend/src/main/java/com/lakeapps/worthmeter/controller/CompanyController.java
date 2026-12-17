package com.lakeapps.worthmeter.controller;

import com.lakeapps.worthmeter.service.SecTickerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.ResponseEntity;

import java.io.IOException;

@RestController
public class CompanyController {

    private final SecTickerService secTickerService;

    public CompanyController(SecTickerService secTickerService) {
        this.secTickerService = secTickerService;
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
}