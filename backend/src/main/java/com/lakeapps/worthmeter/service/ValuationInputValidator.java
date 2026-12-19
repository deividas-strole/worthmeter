package com.lakeapps.worthmeter.service;

import org.springframework.stereotype.Component;

import com.lakeapps.worthmeter.service
        .SecCompanyFactsService.AnnualFreeCashFlow;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import com.lakeapps.worthmeter.service.SecCompanyFactsService.SharesOutstanding;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;

@Component
public class ValuationInputValidator {

    public Optional<String> validateCashFlowHistory(
            List<AnnualFreeCashFlow> history) {

        if (history == null || history.size() < 3) {
            return Optional.of(
                    "At least three annual cash flows are required"
            );
        }

        for (int i = 0; i < history.size(); i++) {

            AnnualFreeCashFlow cashFlow = history.get(i);

            if (cashFlow == null ||
                    cashFlow.start() == null ||
                    cashFlow.end() == null ||
                    cashFlow.filed() == null ||
                    cashFlow.accessionNumber() == null ||
                    cashFlow.accessionNumber().isBlank()) {

                return Optional.of(
                        "Missing financial reporting information"
                );
            }

            long days = ChronoUnit.DAYS.between(
                    cashFlow.start(), cashFlow.end()
            ) + 1;

            if (days < 350 || days > 380 ||
                    cashFlow.filed().isBefore(cashFlow.end())) {

                return Optional.of("Invalid reporting period");
            }

            if (cashFlow.operatingCashFlowUsd() == null ||
                    cashFlow.capitalExpendituresUsd() == null ||
                    cashFlow.freeCashFlowUsd() == null) {

                return Optional.of("Missing cash flow data");
            }

            if (cashFlow.capitalExpendituresUsd().signum() < 0) {
                return Optional.of("Invalid capital expenditures");
            }

            if (cashFlow.operatingCashFlowUsd()
                    .subtract(cashFlow.capitalExpendituresUsd())
                    .compareTo(cashFlow.freeCashFlowUsd()) != 0) {

                return Optional.of("Inconsistent free cash flow");
            }

            if (cashFlow.freeCashFlowUsd().signum() <= 0) {

                return Optional.of(
                        "Non-positive free cash flow for fiscal year ending "
                                + cashFlow.end()
                );
            }

            if (i > 0) {

                AnnualFreeCashFlow newer = history.get(i - 1);

                if (!newer.start().equals(
                        cashFlow.end().plusDays(1))) {

                    return Optional.of(
                            "Cash flow history is not consecutive"
                    );
                }
            }
        }

        if (history.get(0).end().isBefore(
                LocalDate.now().minusMonths(15))) {

            return Optional.of(
                    "Annual cash flow information is outdated"
            );
        }

        return Optional.empty();
    }

    public Optional<String> validateSharesOutstanding(
            SharesOutstanding shareCount) {

        if (shareCount == null ||
                shareCount.shares() == null ||
                shareCount.asOf() == null ||
                shareCount.filed() == null ||
                shareCount.accessionNumber() == null ||
                shareCount.accessionNumber().isBlank()) {

            return Optional.of(
                    "Missing shares outstanding information"
            );
        }

        if (shareCount.shares().signum() <= 0) {

            return Optional.of(
                    "Shares outstanding must be greater than zero"
            );
        }

        if (shareCount.shares().stripTrailingZeros().scale() > 0) {

            return Optional.of(
                    "Shares outstanding must be a whole number"
            );
        }

        LocalDate today = LocalDate.now();

        if (shareCount.asOf().isAfter(shareCount.filed()) ||
                shareCount.filed().isAfter(today)) {

            return Optional.of(
                    "Invalid shares outstanding reporting dates"
            );
        }

        if (shareCount.asOf().isBefore(today.minusMonths(6))) {

            return Optional.of(
                    "Shares outstanding information is outdated"
            );
        }

        return Optional.empty();
    }

    public Optional<String> validateCompanyProfile(JsonNode profile) {

        if (profile == null ||
                !profile.isObject() ||
                !profile.hasNonNull("sic")) {

            return Optional.of("Missing company industry information");
        }

        String sic = profile.get("sic").asString();

        if (!sic.matches("[0-9]{4}") || sic.equals("0000")) {
            return Optional.of("Invalid industry classification");
        }

        int sicCode = Integer.parseInt(sic);

        if (sicCode >= 6000 && sicCode <= 6999) {

            return Optional.of(
                    "Financial and real estate companies are not supported"
            );
        }

        JsonNode tickers = profile.path("tickers");

        if (!tickers.isArray() || tickers.size() != 1) {

            return Optional.of(
                    "Company ticker structure is not supported"
            );
        }

        return Optional.empty();
    }
}