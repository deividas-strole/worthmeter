package com.worthmeter.backend.sec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SecFactExtractorTests {
    private static final String CIK = "0000000017";
    private static final URI SOURCE = URI.create("https://data.sec.gov/api/xbrl/companyfacts/CIK0000000017.json");
    private static final Instant RETRIEVED_AT = Instant.parse("2026-03-01T00:00:00Z");
    private static final SecFactExtractor.Concept CFO = gaap("NetCashProvidedByUsedInOperatingActivities");
    private static final SecFactExtractor.Concept CAPEX = gaap("PaymentsToAcquirePropertyPlantAndEquipment");
    private static final SecFactExtractor.Concept CASH = gaap("CashAndCashEquivalentsAtCarryingValue");
    private static final SecFactExtractor.Concept DEBT = gaap("LongTermDebtNoncurrent");
    private static final SecFactExtractor.Concept PROCEEDS = gaap("ProceedsFromIssuanceOfLongTermDebt");
    private static final SecFactExtractor.Concept REPAYMENTS = gaap("RepaymentsOfLongTermDebt");
    private static final SecFactExtractor.Concept SHARES =
            new SecFactExtractor.Concept("dei", "EntityCommonStockSharesOutstanding");

    private final SecFactExtractor extractor = new SecFactExtractor(JsonMapper.builder().build());

    @Test
    void preservesSeparatePeriodsUnitsRestatementsAndExactAmounts() {
        var observations = extractor.extract(document("""
                {"facts":{"us-gaap":{"NetCashProvidedByUsedInOperatingActivities":{"units":{
                  "USD":[
                    {"start":"2025-01-01","end":"2025-12-31","val":9007199254740993.01,
                     "accn":"0000000017-26-000001","filed":"2026-02-15","form":"10-K","fy":2025,"fp":"FY","frame":"CY2025"},
                    {"start":"2025-01-01","end":"2025-12-31","val":100,"accn":"0000000017-26-000002","form":"10-K/A"},
                    {"start":"2025-01-01","end":"2025-03-31","val":10,"form":"10-Q"}],
                  "CAD":[{"start":"2025-01-01","end":"2025-12-31","val":30}]
                }}}}}
                """), List.of(CFO, CFO));

        assertThat(observations).hasSize(4);
        var annual = observations.getFirst();
        assertThat(annual.value()).isEqualByComparingTo(new BigDecimal("9007199254740993.01"));
        assertThat(annual.cik()).isEqualTo(CIK);
        assertThat(annual.concept()).isEqualTo(CFO);
        assertThat(annual.accessionNumber()).isEqualTo("0000000017-26-000001");
        assertThat(annual.filedAt()).isEqualTo(LocalDate.parse("2026-02-15"));
        assertThat(annual.fiscalYear()).isEqualTo(2025);
        assertThat(annual.fiscalPeriod()).isEqualTo("FY");
        assertThat(annual.frame()).isEqualTo("CY2025");
        assertThat(annual.source()).isEqualTo(SOURCE);
        assertThat(annual.retrievedAt()).isEqualTo(RETRIEVED_AT);
        assertThat(observations.get(1).form()).isEqualTo("10-K/A");
        assertThat(observations.get(2).end()).isEqualTo(LocalDate.parse("2025-03-31"));
        assertThat(observations.get(3).unit()).isEqualTo("CAD");
    }

    @Test
    void preservesMissingAmountsExplicitZeroAndPointInTimeShares() {
        var observations = extractor.extract(document("""
                {"facts":{
                  "us-gaap":{
                    "PaymentsToAcquirePropertyPlantAndEquipment":{"units":{"USD":[
                      {"start":"2025-01-01","end":"2025-12-31","val":null}]}},
                    "CashAndCashEquivalentsAtCarryingValue":{"units":{"USD":[{"end":"2025-12-31","val":0}]}},
                    "LongTermDebtNoncurrent":{"units":{"USD":[{"end":"2025-12-31","val":20}]}},
                    "ProceedsFromIssuanceOfLongTermDebt":{"units":{"USD":[{"start":"2025-01-01","end":"2025-12-31","val":50}]}}},
                  "dei":{"EntityCommonStockSharesOutstanding":{"units":{"shares":[{"end":"2026-01-15","val":42}]}}}
                }}
                """), List.of(CAPEX, CASH, DEBT, PROCEEDS, REPAYMENTS, SHARES));

        assertThat(observations).extracting(SecFactExtractor.Observation::concept)
                .containsExactly(CAPEX, CASH, DEBT, PROCEEDS, SHARES);
        assertThat(observations.getFirst().value()).isNull();
        assertThat(observations.get(1).value()).isEqualByComparingTo(BigDecimal.ZERO);
        var shares = observations.getLast();
        assertThat(shares.start()).isNull();
        assertThat(shares.end()).isEqualTo(LocalDate.parse("2026-01-15"));
        assertThat(shares.unit()).isEqualTo("shares");
    }

    @Test
    void rejectsMalformedReportingPeriods() {
        assertThatThrownBy(() -> extractor.extract(document("""
                {"facts":{"us-gaap":{"NetCashProvidedByUsedInOperatingActivities":{"units":{
                  "USD":[{"start":"2025-12-31","end":"2025-01-01","val":100}]
                }}}}}
                """), List.of(CFO))).isInstanceOf(SecDirectoryException.class)
                .hasMessageContaining("reporting period");
    }

    private static SecCompanyData document(String json) {
        return new SecCompanyData(CIK, "Example Corporation", SOURCE, RETRIEVED_AT, json);
    }

    private static SecFactExtractor.Concept gaap(String tag) {
        return new SecFactExtractor.Concept("us-gaap", tag);
    }
}
