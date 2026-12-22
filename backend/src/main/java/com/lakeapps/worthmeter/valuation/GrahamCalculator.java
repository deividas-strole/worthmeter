package com.lakeapps.worthmeter.valuation;

import com.lakeapps.worthmeter.validation.ValidationResult;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Map;

public final class GrahamCalculator {

    private static final BigDecimal BASE_MULTIPLE =
            new BigDecimal("8.5");

    private static final BigDecimal GROWTH_WEIGHT =
            BigDecimal.valueOf(2);

    private static final BigDecimal MAX_GROWTH_PERCENT =
            new BigDecimal("7.5");

    private static final BigDecimal HIGH_GROWTH_PERCENT =
            BigDecimal.valueOf(20);

    private GrahamCalculator() {
    }

    public record Estimate(
            BigDecimal trailingEps,
            int startFiscalYear,
            int endFiscalYear,
            BigDecimal historicalGrowthPercent,
            BigDecimal appliedGrowthPercent,
            BigDecimal estimatedValuePerShare,
            String explanation
    ) {}

    public record Result(
            ValidationResult validation,
            Estimate estimate
    ) {
        private static Result unsupported(String reason) {
            return new Result(
                    ValidationResult.unsupported(reason),
                    null
            );
        }
    }

    /**
     * Inputs must be comparable, split-adjusted diluted EPS in USD.
     * The latest completed fiscal year anchors both windows,
     * even after a new quarter.
     * Rates are in percentage points (7.5 means 7.5%).
     */
    public static Result calculate(
            BigDecimal trailingEps,
            int latestFiscalYear,
            Map<Integer, BigDecimal> annualEps) {

        if (trailingEps == null) {
            return Result.unsupported(
                    "Earnings per share for the last 12 months are missing."
            );
        }

        if (trailingEps.signum() <= 0) {
            return Result.unsupported(
                    "This estimate requires positive earnings per share "
                            + "over the last 12 months."
            );
        }

        if (annualEps == null ||
                annualEps.get(latestFiscalYear) == null) {

            return Result.unsupported(
                    "Earnings per share are missing for fiscal year "
                            + latestFiscalYear + "."
            );
        }

        BigDecimal endingEps = annualEps.get(latestFiscalYear);

        if (endingEps.signum() <= 0) {
            return Result.unsupported(
                    "Growth requires positive earnings per share "
                            + "in the latest completed fiscal year ("
                            + latestFiscalYear + ")."
            );
        }

        var notes = new ArrayList<String>();

        int years = 5;

        String problem = windowProblem(
                annualEps,
                latestFiscalYear,
                years
        );

        if (problem != null) {

            years = 3;

            String fallbackProblem = windowProblem(
                    annualEps,
                    latestFiscalYear,
                    years
            );

            if (fallbackProblem != null) {
                return Result.unsupported(
                        problem.equals(fallbackProblem)
                                ? problem
                                : problem + " " + fallbackProblem
                );
            }

            notes.add(
                    problem
                            + " We used three years of growth instead of five."
            );
        }

        int startYear = latestFiscalYear - years;

        BigDecimal historical = growthPercent(
                annualEps.get(startYear),
                endingEps,
                years
        );

        BigDecimal applied = historical
                .max(BigDecimal.ZERO)
                .min(MAX_GROWTH_PERCENT);

        if (historical.signum() < 0) {

            notes.add(
                    "Earnings declined. We assumed 0% growth, which may overstate "
                            + "the value if earnings keep falling."
            );

        } else if (historical.compareTo(MAX_GROWTH_PERCENT) > 0) {

            notes.add(
                    "We limited growth to 7.5% because past growth may slow."
            );
        }

        BigDecimal multiple = BASE_MULTIPLE.add(
                GROWTH_WEIGHT.multiply(applied)
        );

        BigDecimal value = trailingEps
                .multiply(multiple)
                .setScale(2, RoundingMode.HALF_UP);

        var estimate = new Estimate(
                trailingEps,
                startYear,
                latestFiscalYear,
                historical,
                applied,
                value,
                String.join(" ", notes)
        );

        return new Result(
                checkWarnings(annualEps, estimate),
                estimate
        );
    }

    private static String windowProblem(
            Map<Integer, BigDecimal> annualEps,
            int endYear,
            int years) {

        for (int offset = 1; offset <= years; offset++) {

            int year = endYear - offset;

            BigDecimal eps = annualEps.get(year);

            if (eps == null) {
                return "Earnings per share are missing for fiscal year "
                        + year + ".";
            }

            if (offset == years && eps.signum() <= 0) {
                return "Growth cannot start in " + year
                        + " because earnings per share were zero or negative.";
            }
        }

        return null;
    }

    private static BigDecimal growthPercent(
            BigDecimal start,
            BigDecimal end,
            int years) {

        // CAGR = (end / start)^(1 / years) - 1.
        // Refine the root in decimal arithmetic so floating-point
        // noise doesn't trip a warning or change a cent.

        var mc = MathContext.DECIMAL128;

        BigDecimal ratio = end.divide(start, mc);

        BigDecimal factor = BigDecimal.valueOf(
                Math.pow(ratio.doubleValue(), 1.0 / years)
        );

        for (int i = 0; i < 2; i++) {

            BigDecimal error = factor
                    .pow(years)
                    .subtract(ratio);

            BigDecimal slope = factor
                    .pow(years - 1)
                    .multiply(BigDecimal.valueOf(years));

            factor = factor.subtract(
                    error.divide(slope, mc),
                    mc
            );
        }

        return factor
                .subtract(BigDecimal.ONE)
                .movePointRight(2);
    }

    private static ValidationResult checkWarnings(
            Map<Integer, BigDecimal> annualEps,
            Estimate estimate) {

        var reasons = new ArrayList<String>();

        if (estimate.historicalGrowthPercent()
                .compareTo(HIGH_GROWTH_PERCENT) > 0) {

            reasons.add(
                    "Annual earnings growth exceeded 20%. "
                            + "This pace may be temporary."
            );
        }

        for (int year = estimate.startFiscalYear() + 1;
             year < estimate.endFiscalYear();
             year++) {

            if (annualEps.get(year).signum() < 0) {

                reasons.add(
                        "The company reported a loss in fiscal year "
                                + year + "."
                );
            }
        }

        return reasons.isEmpty()
                ? ValidationResult.passed()
                : ValidationResult.warning(
                String.join(" ", reasons)
        );
    }
}