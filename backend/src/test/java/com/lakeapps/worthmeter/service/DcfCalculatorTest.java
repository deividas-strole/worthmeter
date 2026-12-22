package com.lakeapps.worthmeter.service;

import com.lakeapps.worthmeter.valuation.DcfCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DcfCalculatorTest {

    // Annual cash flows in dollars, newest first.
    private List<BigDecimal> flows(long... amounts) {
        List<BigDecimal> values = new ArrayList<>();

        for (long amount : amounts) {
            values.add(BigDecimal.valueOf(amount));
        }

        return values;
    }

    @Test
    void calculatesAppleUsingThreeFiscalYears() {
        // Apple 2026 Form 10-K, accession 0000320193-26-000026.
        var cashFlows = flows(
                136_056_000_000L,
                98_767_000_000L,
                108_807_000_000L
        );

        var shares = BigDecimal.valueOf(14_532_182_000L);
        var result = DcfCalculator.calculate(cashFlows, shares);

        assertEquals(new BigDecimal("147.13"),
                result.estimatedValuePerShare());
    }

    @Test
    void calculatesValueWithZeroGrowth() {
        var result = DcfCalculator.calculate(
                flows(100, 100, 100), BigDecimal.TEN);

        assertEquals(0, result.growthRate().signum());
        assertEquals(new BigDecimal("122.77"),
                result.estimatedValuePerShare());
    }

    @Test
    void usesNineGrowthIntervalsForTenYears() {
        var history = flows(150, 140, 130, 120, 115,
                110, 107, 106, 105, 100);

        var result = DcfCalculator.calculate(history, BigDecimal.TEN);

        assertEquals(0.0460819186432146,
                result.growthRate().doubleValue(), 1e-12);
        assertEquals(new BigDecimal("209.17"),
                result.estimatedValuePerShare());
    }

    @Test
    void limitsGrowthInBothDirections() {
        var rising = DcfCalculator.calculate(
                flows(300, 200, 100), BigDecimal.TEN);

        var falling = DcfCalculator.calculate(
                flows(50, 60, 70), BigDecimal.TEN);

        assertEquals(new BigDecimal("0.10"), rising.growthRate());
        assertEquals(new BigDecimal("-0.10"), falling.growthRate());
    }

    @Test
    void rejectsInsufficientHistory() {
        assertThrows(IllegalArgumentException.class, () ->
                DcfCalculator.calculate(flows(100, 90), BigDecimal.TEN));
    }

    @Test
    void rejectsZeroOrNegativeCashFlow() {
        assertThrows(IllegalArgumentException.class, () ->
                DcfCalculator.calculate(flows(100, 0, 90), BigDecimal.TEN));

        assertThrows(IllegalArgumentException.class, () ->
                DcfCalculator.calculate(flows(-10, 80, 90), BigDecimal.TEN));
    }

    @Test
    void rejectsInvalidShareCounts() {
        var history = flows(100, 90, 80);

        assertThrows(IllegalArgumentException.class, () ->
                DcfCalculator.calculate(history, BigDecimal.ZERO));

        assertThrows(IllegalArgumentException.class, () ->
                DcfCalculator.calculate(history, new BigDecimal("1.5")));
    }
}