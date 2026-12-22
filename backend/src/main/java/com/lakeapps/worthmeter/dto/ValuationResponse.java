package com.lakeapps.worthmeter.dto;

import com.lakeapps.worthmeter.validation.ValidationResult;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ValuationResponse(
        String ticker,
        String companyName,
        int cik,
        ValidationResult.Status status,
        String reason,
        BigDecimal estimatedValuePerShare,
        String currency,
        Source source,
        Assumptions assumptions
) {

    public record Source(
            String provider,
            LocalDate fiscalYearEnd,
            String cashFlowAccession,
            LocalDate sharesAsOf,
            String sharesAccession
    ) {}

    public record Assumptions(
            int forecastYears,
            BigDecimal growthRate,
            BigDecimal discountRate,
            BigDecimal terminalGrowthRate
    ) {}
}