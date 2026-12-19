package com.lakeapps.worthmeter.service;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CashFlowConflictTest {
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final SecCompanyFactsService service = new SecCompanyFactsService(mapper);

    private String observation(String value, String filed, String accession) {
        return """
                {"start":"2024-01-01","end":"2024-12-31","val":%s,
                 "filed":"%s","accn":"%s","form":"10-K"}
                """.formatted(value, filed, accession);
    }

    private List<SecCompanyFactsService.AnnualFreeCashFlow> extract(String operating, String capex) {
        return service.extractAnnualFreeCashFlows(mapper.readTree("""
                {"facts":{"us-gaap":{
                  "NetCashProvidedByUsedInOperatingActivities":{"units":{"USD":[%s]}},
                  "PaymentsToAcquirePropertyPlantAndEquipment":{"units":{"USD":[%s]}}
                }}}
                """.formatted(operating, capex)));
    }

    @Test
    void conflictingOperatingCashFlowsAreBlockedInEitherOrder() {
        String a = observation("100", "2025-02-01", "first");
        String b = observation("110", "2025-02-01", "first");
        String capex = observation("20", "2025-02-01", "first");
        for (String rows : List.of(a + "," + b, b + "," + a + "," + b)) {
            var error = assertThrows(SecCompanyFactsService.ConflictingCashFlow.class,
                    () -> extract(rows, capex));
            assertTrue(error.getMessage().contains("operating cash flow"));
            assertTrue(error.getMessage().contains("2024-12-31"));
        }
    }

    @Test
    void conflictingCapitalSpendingIsBlocked() {
        String a = observation("20", "2025-02-01", "first");
        String b = observation("25", "2025-02-01", "second");
        var error = assertThrows(SecCompanyFactsService.ConflictingCashFlow.class,
                () -> extract(observation("100", "2025-02-01", "first"), a + "," + b));
        assertTrue(error.getMessage().contains("capital spending"));
    }

    @Test
    void equalAmountsWithDifferentPrecisionAreAccepted() {
        String a = observation("100", "2025-02-01", "first");
        String b = observation("100.00", "2025-02-01", "first");
        var rows = extract(a + "," + b, observation("20", "2025-02-01", "first"));
        assertEquals(1, rows.size());
        assertEquals(0, new BigDecimal("80").compareTo(rows.get(0).freeCashFlowUsd()));
    }

    @Test
    void laterFilingResolvesAnOlderConflictInEitherOrder() {
        String old = observation("100", "2025-02-01", "first") + ","
                + observation("110", "2025-02-01", "first");
        String newer = observation("120", "2025-03-01", "revised");
        for (String rows : List.of(old + "," + newer, newer + "," + old)) {
            var result = extract(rows, observation("20", "2025-03-01", "revised")).get(0);
            assertEquals("revised", result.accessionNumber());
            assertEquals(0, new BigDecimal("100").compareTo(result.freeCashFlowUsd()));
        }
    }
}
