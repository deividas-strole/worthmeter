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
import java.time.format.DateTimeParseException;
import java.math.BigDecimal;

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

        if (Boolean.TRUE.equals(shareCount.preferredDetectedOnCover())) {
            return Optional.of("The filing lists preferred stock. Its effect on "
                    + "common shareholders is not yet included in this model");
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

    // A split ratio can describe a reporting period rather than an effective date.
    // Never multiply or divide an SEC share count based on this tag alone.
    public Optional<String> validateStockSplits(JsonNode facts, SharesOutstanding shares) {
        if (shares == null || shares.asOf() == null || shares.filed() == null) {
            return Optional.of("Missing share count dates");
        }
        if (facts == null || !facts.path("facts").path("us-gaap").isObject()) {
            return Optional.of("Missing SEC facts for stock split review");
        }

        JsonNode concept = facts.path("facts").path("us-gaap")
                .path("StockholdersEquityNoteStockSplitConversionRatio1");
        if (concept.isMissingNode()) return Optional.empty();

        JsonNode units = concept.path("units");
        if (!units.isObject() || units.size() == 0) {
            return Optional.of("Cannot verify stock split data");
        }

        // Different filings may use different unit labels. We only need evidence
        // of a change, never the ratio as a multiplier.
        for (JsonNode observations : units) {
            if (!observations.isArray() || observations.size() == 0) {
                return Optional.of("Cannot verify stock split data");
            }
            for (JsonNode fact : observations) {
                LocalDate end;
                LocalDate filed;
                try {
                    end = LocalDate.parse(fact.path("end").asString(""));
                    filed = LocalDate.parse(fact.path("filed").asString(""));
                } catch (DateTimeParseException e) {
                    return Optional.of("Cannot verify stock split dates");
                }

                // An older period in the same or an earlier report is already
                // covered by a later share count. Flag later disclosures for review.
                if (end.isBefore(shares.asOf()) && !filed.isAfter(shares.filed())) {
                    continue;
                }

                JsonNode ratio = fact.path("val");
                if (!ratio.isNumber() || ratio.decimalValue().signum() <= 0) {
                    return Optional.of("Cannot verify stock split ratio");
                }
                if (ratio.decimalValue().compareTo(BigDecimal.ONE) != 0) {
                    return Optional.of("Possible stock split affecting the share count "
                            + "dated " + shares.asOf() + ". Verify the post-split count "
                            + "before valuation (SEC filing " + fact.path("accn").asString("unknown")
                            + ", filed " + filed + ").");
                }
            }
        }
        return Optional.empty();
    }

    public Optional<String> validateCompanyProfile(
            JsonNode profile, SecTickerService.Company company) {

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

        if (!tickers.isArray() || tickers.size() == 0) {
            return Optional.of("Missing SEC ticker information");
        }

        boolean listed = false;
        for (JsonNode ticker : tickers) {
            if (company.ticker().equalsIgnoreCase(ticker.asString(""))) listed = true;
        }
        if (!listed) return Optional.of("Ticker does not match SEC profile");

        if (SecShareClasses.reviewed(company.cik())) {
            if (!SecShareClasses.supports(company.cik(), company.ticker())) {
                return Optional.of("Only supported common shares can be valued");
            }
        } else if (tickers.size() != 1) {
            return Optional.of("Company ticker structure is not supported");
        }

        return Optional.empty();
    }
}