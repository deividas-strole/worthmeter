package com.lakeapps.worthmeter.valuation;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.ArrayList;

public final class DcfCalculator {

    private static final MathContext MC =
            MathContext.DECIMAL128;

    private static final int FORECAST_YEARS = 5;

    private static final BigDecimal DISCOUNT_RATE =
            new BigDecimal("0.10");

    private static final BigDecimal TERMINAL_GROWTH_RATE =
            new BigDecimal("0.025");

    private static final BigDecimal MAX_GROWTH_RATE =
            new BigDecimal("0.10");

    private static final BigDecimal MIN_GROWTH_RATE =
            new BigDecimal("-0.10");

    private DcfCalculator() {
    }

    public record Estimate(
            BigDecimal estimatedEquityValue,
            BigDecimal estimatedValuePerShare,
            BigDecimal growthRate,
            BigDecimal discountRate,
            BigDecimal terminalGrowthRate,
            int forecastYears
    ) {}

    public static Estimate calculate(
            List<BigDecimal> cashFlows,
            BigDecimal sharesOutstanding) {

        if (cashFlows == null ||
                cashFlows.size() < 3 ||
                cashFlows.size() > 10) {

            throw new IllegalArgumentException(
                    "Between 3 and 10 annual cash flows are required"
            );
        }

        for (BigDecimal cashFlow : cashFlows) {

            if (cashFlow == null || cashFlow.signum() <= 0) {
                throw new IllegalArgumentException(
                        "Cash flows must be positive"
                );
            }
        }

        if (sharesOutstanding == null ||
                sharesOutstanding.signum() <= 0 ||
                sharesOutstanding.stripTrailingZeros().scale() > 0) {

            throw new IllegalArgumentException(
                    "Shares outstanding must be a positive whole number"
            );
        }

        BigDecimal startingCashFlow =
                calculateAverageFreeCashFlow(cashFlows);

        BigDecimal growthRate =
                calculateGrowthRate(cashFlows);

        List<BigDecimal> projectedCashFlows =
                projectFreeCashFlows(startingCashFlow, growthRate);

        BigDecimal presentValue =
                calculatePresentValue(projectedCashFlows);

        BigDecimal discountedTerminalValue =
                calculateDiscountedTerminalValue(projectedCashFlows);

        BigDecimal estimatedEquityValue =
                presentValue.add(discountedTerminalValue, MC);

        BigDecimal estimatedValuePerShare =
                estimatedEquityValue.divide(
                        sharesOutstanding,
                        2,
                        RoundingMode.HALF_UP
                );

        return new Estimate(
                estimatedEquityValue,
                estimatedValuePerShare,
                growthRate,
                DISCOUNT_RATE,
                TERMINAL_GROWTH_RATE,
                FORECAST_YEARS
        );
    }

    private static BigDecimal calculateAverageFreeCashFlow(
            List<BigDecimal> cashFlows) {

        return cashFlows.get(0)
                .add(cashFlows.get(1))
                .add(cashFlows.get(2))
                .divide(BigDecimal.valueOf(3), MC);
    }

    private static BigDecimal calculateGrowthRate(
            List<BigDecimal> cashFlows) {

        BigDecimal newest = cashFlows.getFirst();
        BigDecimal oldest = cashFlows.getLast();

        int intervals = cashFlows.size() - 1;

        BigDecimal ratio = newest.divide(oldest, MC);

        double growthFactor = Math.pow(
                ratio.doubleValue(),
                1.0 / intervals
        );

        BigDecimal growthRate = BigDecimal.valueOf(growthFactor)
                .subtract(BigDecimal.ONE);

        return growthRate
                .max(MIN_GROWTH_RATE)
                .min(MAX_GROWTH_RATE);
    }

    private static List<BigDecimal> projectFreeCashFlows(
            BigDecimal startingCashFlow,
            BigDecimal growthRate) {

        List<BigDecimal> projectedCashFlows =
                new ArrayList<>(FORECAST_YEARS);

        BigDecimal growthFactor =
                BigDecimal.ONE.add(growthRate);

        BigDecimal cashFlow = startingCashFlow;

        for (int year = 1; year <= FORECAST_YEARS; year++) {

            cashFlow = cashFlow.multiply(growthFactor, MC);

            projectedCashFlows.add(cashFlow);
        }

        return List.copyOf(projectedCashFlows);
    }

    private static BigDecimal calculatePresentValue(
            List<BigDecimal> projectedCashFlows) {

        BigDecimal totalPresentValue = BigDecimal.ZERO;

        BigDecimal discountFactor =
                BigDecimal.ONE.add(DISCOUNT_RATE);

        for (int i = 0; i < projectedCashFlows.size(); i++) {

            int year = i + 1;

            BigDecimal presentValue = projectedCashFlows.get(i)
                    .divide(discountFactor.pow(year, MC), MC);

            totalPresentValue =
                    totalPresentValue.add(presentValue, MC);
        }

        return totalPresentValue;
    }

    private static BigDecimal calculateDiscountedTerminalValue(
            List<BigDecimal> projectedCashFlows) {

        if (DISCOUNT_RATE.compareTo(TERMINAL_GROWTH_RATE) <= 0) {
            throw new IllegalStateException(
                    "Discount rate must exceed terminal growth rate"
            );
        }

        BigDecimal lastCashFlow = projectedCashFlows.getLast();

        BigDecimal nextCashFlow = lastCashFlow.multiply(
                BigDecimal.ONE.add(TERMINAL_GROWTH_RATE), MC
        );

        BigDecimal terminalValue = nextCashFlow.divide(
                DISCOUNT_RATE.subtract(TERMINAL_GROWTH_RATE), MC
        );

        BigDecimal discountFactor = BigDecimal.ONE
                .add(DISCOUNT_RATE)
                .pow(projectedCashFlows.size(), MC);

        return terminalValue.divide(discountFactor, MC);
    }

}