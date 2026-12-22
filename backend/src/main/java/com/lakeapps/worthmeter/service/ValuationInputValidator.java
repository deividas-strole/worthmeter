package com.lakeapps.worthmeter.service;

import com.lakeapps.worthmeter.validation.ValidationResult;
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

    public static final String MISSING_SHARES =
            "WorthMeter couldn't verify the total number of shares needed to calculate a value per share.";

    // Check every blocking condition before returning a warning.
    public ValidationResult assessShares(SecTickerService.Company company,
                                         JsonNode facts, SharesOutstanding shares) {
        Optional<String> problem = validateSharesOutstanding(shares);
        if (problem.isPresent()) return ValidationResult.unsupported(problem.get());

        if (validateStockSplits(facts, shares).isPresent()) {
            return ValidationResult.unsupported(
                    "WorthMeter couldn't verify whether the share count reflects a stock split. "
                            + "Using the wrong count could distort the value per share.");
        }

        if (Boolean.TRUE.equals(shares.preferredDetectedOnCover())) {
            if (company.cik() == SecShareClasses.ALPHABET
                    && SecShareClasses.supports(company.cik(), company.ticker())) {
                return ValidationResult.warning(
                        "This estimate may be too high. It leaves out preferred dividends "
                                + "and any extra common shares issued if preferred shares are converted.");
            }
            return ValidationResult.unsupported(
                    "This company has preferred shares. WorthMeter can't yet determine "
                            + "how much of the company's value belongs to common shareholders.");
        }
        return ValidationResult.passed();
    }

    public Optional<String> validateCashFlowHistory(
            List<AnnualFreeCashFlow> history) {

        if (history == null || history.size() < 3) {
            return Optional.of(
                    "WorthMeter needs three consecutive years of free cash flow. "
                            + "Fewer than three years are available."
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
                        "WorthMeter couldn't verify the dates or source of an annual report."
                );
            }

            long days = ChronoUnit.DAYS.between(
                    cashFlow.start(), cashFlow.end()
            ) + 1;

            if (days < 350 || days > 380) {
                return Optional.of("WorthMeter needs comparable full fiscal years. "
                        + "One reporting period is too short or too long.");
            }
            if (cashFlow.filed().isBefore(cashFlow.end()) ||
                    cashFlow.filed().isAfter(LocalDate.now())) {
                return Optional.of("WorthMeter couldn't verify the filing date for an annual report.");
            }

            if (cashFlow.operatingCashFlowUsd() == null ||
                    cashFlow.capitalExpendituresUsd() == null ||
                    cashFlow.freeCashFlowUsd() == null) {

                return Optional.of("An annual report is missing figures needed to calculate free cash flow.");
            }

            if (cashFlow.capitalExpendituresUsd().signum() < 0) {
                return Optional.of("WorthMeter couldn't verify how much the company spent on property and equipment.");
            }

            if (cashFlow.operatingCashFlowUsd()
                    .subtract(cashFlow.capitalExpendituresUsd())
                    .compareTo(cashFlow.freeCashFlowUsd()) != 0) {

                return Optional.of("The cash flow figures don't add up, so WorthMeter can't verify the estimate.");
            }

            if (cashFlow.freeCashFlowUsd().signum() <= 0) {

                String sign = cashFlow.freeCashFlowUsd().signum() < 0 ? "negative" : "zero";
                return Optional.of("Free cash flow was " + sign + " in the fiscal year ending "
                        + cashFlow.end() + ". This model needs positive free cash flow "
                        + "in every year it uses.");
            }

            if (i > 0) {

                AnnualFreeCashFlow newer = history.get(i - 1);

                if (!newer.start().equals(
                        cashFlow.end().plusDays(1))) {

                    return Optional.of(
                            "The reporting periods have a gap or overlap. WorthMeter needs consecutive fiscal years."
                    );
                }
            }
        }

        if (history.get(0).end().isBefore(
                LocalDate.now().minusMonths(15))) {

            return Optional.of(
                    "The latest fiscal year available ended more than 15 months ago. A newer annual report is needed."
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

            return Optional.of(MISSING_SHARES);
        }

        if (shareCount.shares().signum() <= 0) {

            return Optional.of(
                    "The reported share count is zero or negative, so WorthMeter can't calculate a value per share."
            );
        }

        if (shareCount.shares().stripTrailingZeros().scale() > 0) {

            return Optional.of(
                    "The reported share count contains a fraction. WorthMeter needs a verified whole-share count."
            );
        }

        LocalDate today = LocalDate.now();

        if (shareCount.asOf().isAfter(shareCount.filed()) ||
                shareCount.filed().isAfter(today)) {

            return Optional.of(
                    "WorthMeter couldn't verify the reporting dates for the share count."
            );
        }

        if (shareCount.asOf().isBefore(today.minusMonths(6))) {

            return Optional.of(
                    "The latest share count is more than six months old. WorthMeter needs a newer count."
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

            return Optional.of("WorthMeter couldn't identify the company's industry to check whether this model fits.");
        }

        String sic = profile.get("sic").asString();

        if (!sic.matches("[0-9]{4}") || sic.equals("0000")) {
            return Optional.of("WorthMeter couldn't verify the company's industry to check whether this model fits.");
        }

        int sicCode = Integer.parseInt(sic);

        if (sicCode >= 6021 && sicCode <= 6099) {
            return Optional.of("Banks use deposits to fund loans. WorthMeter's cash flow model "
                    + "can't reliably estimate how much a bank can pay shareholders.");
        }

        if (sicCode >= 6000 && sicCode <= 6999) {

            return Optional.of(
                    "This company is in finance, insurance or real estate. WorthMeter doesn't yet cover its industry."
            );
        }

        JsonNode tickers = profile.path("tickers");

        if (!tickers.isArray() || tickers.size() == 0) {
            return Optional.of("WorthMeter couldn't find a listed ticker in the company's SEC profile.");
        }

        boolean listed = false;
        for (JsonNode ticker : tickers) {
            if (company.ticker().equalsIgnoreCase(ticker.asString(""))) listed = true;
        }
        if (!listed) return Optional.of("The ticker doesn't match the company's SEC profile. Check the symbol and try again.");

        if (SecShareClasses.reviewed(company.cik())) {
            if (!SecShareClasses.supports(company.cik(), company.ticker())) {
                return Optional.of("This symbol isn't a supported common share. Try the company's common stock ticker.");
            }
        } else if (tickers.size() != 1) {
            return Optional.of("This company lists several securities. WorthMeter can't yet verify which shares to include.");
        }

        return Optional.empty();
    }
}