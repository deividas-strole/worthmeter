package com.lakeapps.worthmeter.valuation;

import com.lakeapps.worthmeter.validation.ValidationResult.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GrahamCalculatorTest {

    private static Map<Integer, BigDecimal> history(
            int startYear,
            String... eps) {

        var values = new HashMap<Integer, BigDecimal>();

        for (int i = 0; i < eps.length; i++) {
            values.put(startYear + i, new BigDecimal(eps[i]));
        }

        return values;
    }

    @Test
    void appleUsesFiveIntervalsAndExplainsTheCapWithoutAWarning() {

        // FY2023 and FY2026 10-K comparative figures.

        var apple = history(
                2021,
                "5.61", "6.11", "6.13",
                "6.08", "7.46", "8.98"
        );

        var result = GrahamCalculator.calculate(
                apple.get(2026),
                2026,
                apple
        );

        var estimate = result.estimate();

        assertEquals(Status.VALID, result.validation().status());

        assertEquals(2021, estimate.startFiscalYear());
        assertEquals(2026, estimate.endFiscalYear());

        assertEquals(
                9.86584367797,
                estimate.historicalGrowthPercent().doubleValue(),
                1e-10
        );

        assertEquals(
                new BigDecimal("7.5"),
                estimate.appliedGrowthPercent()
        );

        assertEquals(
                new BigDecimal("211.03"),
                estimate.estimatedValuePerShare()
        );

        assertTrue(estimate.explanation().contains("7.5%"));
    }

    @Test
    void amazonKeepsBothWarningsAndRoundsHalfUp() {

        var amazon = history(
                2020,
                "2.09", "3.24", "-0.27",
                "2.90", "5.53", "7.17"
        );

        var result = GrahamCalculator.calculate(
                amazon.get(2025),
                2025,
                amazon
        );

        assertEquals(Status.WARNING, result.validation().status());

        assertTrue(result.validation().reason().contains("20%"));
        assertTrue(result.validation().reason().contains("2022"));

        assertEquals(2020, result.estimate().startFiscalYear());

        assertEquals(
                new BigDecimal("168.50"),
                result.estimate().estimatedValuePerShare()
        );
    }

    @Test
    void attCannotStartGrowthFromEitherLossYear() {

        var att = history(
                2020,
                "-0.75", "2.73", "-1.13",
                "1.97", "1.49", "3.04"
        );

        var result = GrahamCalculator.calculate(
                att.get(2025),
                2025,
                att
        );

        assertEquals(
                Status.UNSUPPORTED,
                result.validation().status()
        );

        assertNull(result.estimate());

        assertTrue(result.validation().reason().contains("2020"));
        assertTrue(result.validation().reason().contains("2022"));
    }

    @Test
    void usesTheTrailingEpsForValueAndUnroundedAnnualGrowthForTheMultiplier() {

        var annual = history(
                2022,
                "2", "2.10", "2.20", "2.30"
        );

        var result = GrahamCalculator.calculate(
                new BigDecimal("12.34"),
                2025,
                annual
        );

        var estimate = result.estimate();

        assertEquals(2022, estimate.startFiscalYear());

        assertEquals(
                4.76895531716,
                estimate.appliedGrowthPercent().doubleValue(),
                1e-10
        );

        assertEquals(
                new BigDecimal("222.59"),
                estimate.estimatedValuePerShare()
        );

        assertTrue(
                estimate.explanation().contains("three years")
        );
    }

    @ParameterizedTest
    @CsvSource({
            "1.00, 0, VALID",
            "1.04, 4, VALID",
            "1.075, 7.5, VALID",
            "1.07501, 7.5, VALID",
            "1.20, 7.5, VALID",
            "1.20001, 7.5, WARNING"
    })
    void respectsGrowthBoundaries(
            BigDecimal factor,
            BigDecimal expectedPercent,
            Status expectedStatus) {

        var annual = history(
                2020,
                "1", "1", "1", "1", "1"
        );

        annual.put(2025, factor.pow(5));

        var result = GrahamCalculator.calculate(
                BigDecimal.ONE,
                2025,
                annual
        );

        assertEquals(
                expectedStatus,
                result.validation().status()
        );

        assertEquals(
                0,
                expectedPercent.compareTo(
                        result.estimate().appliedGrowthPercent()
                )
        );

        assertEquals(
                factor.compareTo(new BigDecimal("1.075")) > 0,
                result.estimate().explanation().contains("limited")
        );
    }

    @Test
    void aDeclineUsesZeroGrowthAndKeepsTheObservedRate() {

        var annual = history(
                2022,
                "5", "4", "3", "2"
        );

        var result = GrahamCalculator.calculate(
                BigDecimal.TEN,
                2025,
                annual
        );

        assertTrue(
                result.estimate()
                        .historicalGrowthPercent().signum() < 0
        );

        assertEquals(
                0,
                result.estimate().appliedGrowthPercent().signum()
        );

        assertEquals(
                new BigDecimal("85.00"),
                result.estimate().estimatedValuePerShare()
        );

        assertTrue(
                result.estimate().explanation().contains("declined")
        );
    }

    @Test
    void usesOnlyLossYearsInsideTheSelectedWindow() {

        var annual = history(
                2020,
                "0", "-2", "1", "-1", "1", "1"
        );

        var result = GrahamCalculator.calculate(
                BigDecimal.ONE,
                2025,
                annual
        );

        assertEquals(2022, result.estimate().startFiscalYear());

        assertTrue(
                result.estimate().explanation().contains("2020")
        );

        assertEquals(Status.WARNING, result.validation().status());

        assertTrue(result.validation().reason().contains("2023"));
        assertFalse(result.validation().reason().contains("2021"));
    }

    @Test
    void neverSkipsAMissingYear() {

        var annual = history(
                2019,
                "1", "1", "1", "1", "1", "1", "1"
        );

        annual.remove(2021);

        var shorter = GrahamCalculator.calculate(
                BigDecimal.ONE,
                2025,
                annual
        );

        assertEquals(2022, shorter.estimate().startFiscalYear());

        assertTrue(
                shorter.estimate().explanation().contains("2021")
        );

        annual.remove(2024);

        var gap = GrahamCalculator.calculate(
                BigDecimal.ONE,
                2025,
                annual
        );

        assertEquals(Status.UNSUPPORTED, gap.validation().status());

        assertTrue(gap.validation().reason().contains("2024"));
        assertNull(gap.estimate());
    }

    @Test
    void cannotMoveTheWindowBackToAnOlderCompleteYear() {

        var annual = history(
                2020,
                "1", "1", "1", "1", "1", "1"
        );

        var result = GrahamCalculator.calculate(
                BigDecimal.ONE,
                2026,
                annual
        );

        assertNull(result.estimate());

        assertTrue(
                result.validation().reason().contains("2026")
        );
    }

    @Test
    void requiresAtLeastFourAnnualFiguresForThreeGrowthIntervals() {

        var annual = history(
                2023,
                "1", "1", "1"
        );

        var result = GrahamCalculator.calculate(
                BigDecimal.ONE,
                2025,
                annual
        );

        assertNull(result.estimate());

        assertEquals(
                Status.UNSUPPORTED,
                result.validation().status()
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-1"})
    void requiresPositiveTrailingAndLatestAnnualEarnings(
            String input) {

        var annual = history(
                2020,
                "1", "2", "3", "4", "5", "6"
        );

        BigDecimal eps = input == null
                ? null
                : new BigDecimal(input);

        var trailing = GrahamCalculator.calculate(
                eps,
                2025,
                annual
        );

        assertEquals(
                Status.UNSUPPORTED,
                trailing.validation().status()
        );

        assertNull(trailing.estimate());

        annual.put(2025, eps);

        var latest = GrahamCalculator.calculate(
                BigDecimal.ONE,
                2025,
                annual
        );

        assertEquals(
                Status.UNSUPPORTED,
                latest.validation().status()
        );

        assertNull(latest.estimate());
    }
}