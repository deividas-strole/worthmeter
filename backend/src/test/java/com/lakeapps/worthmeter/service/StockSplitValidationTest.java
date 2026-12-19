package com.lakeapps.worthmeter.service;

import com.lakeapps.worthmeter.service.SecCompanyFactsService.SharesOutstanding;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class StockSplitValidationTest {
    private final ValuationInputValidator validator = new ValuationInputValidator();
    private final JsonMapper mapper = JsonMapper.builder().build();

    // Synthetic observations for testing date boundaries. No live requests.
    private final SharesOutstanding shares = new SharesOutstanding(
            new BigDecimal("1000"), LocalDate.parse("2025-05-10"),
            LocalDate.parse("2025-05-15"), "test-count");

    private Optional<String> check(String end, String filed, String value) {
        String json = """
                {"facts":{"us-gaap":{"StockholdersEquityNoteStockSplitConversionRatio1":{
                  "units":{"pure":[{"end":"%s","filed":"%s","val":%s,"accn":"test-split"}]}
                }}}}
                """.formatted(end, filed, value);
        return validator.validateStockSplits(mapper.readTree(json), shares);
    }

    @Test
    void allowsHistoryWithNoSplitTag() {
        assertTrue(validator.validateStockSplits(
                mapper.readTree("""
                        {"facts":{"us-gaap":{}}}
                        """), shares).isEmpty());
    }

    @Test
    void blocksForwardSplitAndPreservesSource() {
        String reason = check("2025-05-11", "2025-05-15", "10").orElseThrow();
        assertTrue(reason.contains("test-split"));
        assertTrue(reason.contains("2025-05-10"));
    }

    @Test
    void blocksReverseSplit() {
        assertTrue(check("2025-05-16", "2025-05-17", "0.1").isPresent());
    }

    @Test
    void checksSameDayAndLaterDisclosures() {
        assertTrue(check("2025-05-10", "2025-05-15", "2").isPresent());
        assertTrue(check("2025-05-08", "2025-05-16", "2").isPresent());
    }

    @Test
    void leavesOlderSplitAndUnchangedRatioAlone() {
        assertTrue(check("2025-05-09", "2025-05-15", "10").isEmpty());
        assertTrue(check("2025-05-16", "2025-05-17", "1.0").isEmpty());
        assertEquals(new BigDecimal("1000"), shares.shares());
    }

    @Test
    void rejectsUnusableEvidence() {
        assertTrue(check("bad-date", "2025-05-17", "2").isPresent());
        assertTrue(check("2025-05-16", "2025-05-17", "null").isPresent());
        assertTrue(check("2025-05-16", "2025-05-17", "0").isPresent());
    }
}
