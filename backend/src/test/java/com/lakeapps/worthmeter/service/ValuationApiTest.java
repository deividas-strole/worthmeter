package com.lakeapps.worthmeter.service;

import com.lakeapps.worthmeter.controller.CompanyController;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class ValuationApiTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String URL = "/api/companies/valuation";
    private final LocalDate today = LocalDate.now();
    private final LocalDate yearEnd = today.withDayOfMonth(1).minusDays(1);
    private final TestFilings filings = new TestFilings();
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CompanyController(
                    new TestDirectory(), filings, new ValuationService(filings, new ValuationInputValidator())))
            .build();

    // Offline fixtures only. Use the real validator, calculator and HTTP serialization.
    private static final class TestDirectory extends SecTickerService {
        TestDirectory() { super(JSON); }

        @Override
        public Optional<Company> findByTicker(String ticker) throws IOException {
            return switch (ticker) {
                case "TEST" -> Optional.of(new Company(123, "TEST", "Test company"));
                case "GOOGL" -> Optional.of(new Company(SecShareClasses.ALPHABET, "GOOGL", "Alphabet"));
                case "OFFLINE" -> throw new IOException("private upstream details");
                default -> Optional.empty();
            };
        }
    }

    private final class TestFilings extends SecCompanyFactsService {
        int profiles, facts, counts;
        boolean future, stale, missingCapex, conflict;
        int negativeIndex = -1;
        BigDecimal shares = BigDecimal.TEN;

        TestFilings() { super(JSON); }

        @Override
        public JsonNode getCompanyProfile(int cik) {
            profiles++;
            String symbol = cik == SecShareClasses.ALPHABET ? "GOOGL" : "TEST";
            return JSON.readTree("{\"sic\":\"7372\",\"tickers\":[\"" + symbol + "\"]}");
        }

        @Override
        public JsonNode loadCompanyFacts(int cik) {
            facts++;
            // Reproduce the SEC structure so extraction and matching run in the test.
            var operating = new ArrayList<String>();
            var capital = new ArrayList<String>();
            for (int i = 0; i < 4; i++) {
                operating.add(observation(i, 200));
                if (!missingCapex || i != 0) {
                    capital.add(observation(i, i == negativeIndex ? 210 : 100));
                }
            }
            if (conflict) {
                operating.add(observation(0, 201));
            }
            return JSON.readTree("""
                    {"facts":{"us-gaap":{
                        "NetCashProvidedByUsedInOperatingActivities":{"units":{"USD":[%s]}},
                        "PaymentsToAcquirePropertyPlantAndEquipment":{"units":{"USD":[%s]}}
                    }}}
                    """.formatted(String.join(",", operating), String.join(",", capital)));
        }

        private String observation(int index, int dollars) {
            return String.format(Locale.ROOT, """
                    {"start":"%s","end":"%s","val":%d,
                     "filed":"%s","accn":"annual-%d","form":"10-K"}
                    """, yearEnd.minusYears(index + 1).plusDays(1), yearEnd.minusYears(index),
                    dollars, future ? today.plusDays(1) : today, index);
        }

        @Override
        public Optional<SharesOutstanding> getLatestSharesOutstanding(
                SecTickerService.Company company, JsonNode profile, JsonNode facts) {
            counts++;
            return Optional.of(new SharesOutstanding(shares,
                    stale ? today.minusMonths(7) : today, today, "shares-report",
                    Map.of(), company.cik() == SecShareClasses.ALPHABET));
        }
    }

    private JsonNode request(String ticker, int expectedStatus) throws Exception {
        var request = get(URL);
        if (ticker != null) request.param("ticker", ticker);
        var response = mvc.perform(request).andReturn().getResponse();
        assertEquals(expectedStatus, response.getStatus());
        return JSON.readTree(response.getContentAsString());
    }

    @Test
    void validResultContainsOneEstimateAndSourceMetadata() throws Exception {
        var result = request("TEST", 200);
        assertEquals("VALID", result.path("status").asString());
        assertTrue(result.path("reason").isNull());
        assertEquals("TEST", result.path("ticker").asString());
        assertEquals("Test company", result.path("companyName").asString());
        assertEquals(123, result.path("cik").asInt());
        assertEquals("USD", result.path("currency").asString());
        assertEquals(new BigDecimal("122.77"), result.path("estimatedValuePerShare").decimalValue());
        var source = result.path("source");
        assertEquals("SEC EDGAR", source.path("provider").asString());
        assertEquals(yearEnd.toString(), source.path("fiscalYearEnd").asString());
        assertEquals(today.toString(), source.path("sharesAsOf").asString());
        assertEquals("annual-0", source.path("cashFlowAccession").asString());
        assertEquals("shares-report", source.path("sharesAccession").asString());
        var assumptions = result.path("assumptions");
        assertEquals(5, assumptions.path("forecastYears").asInt());
        assertEquals(0, assumptions.path("growthRate").decimalValue().signum());
        assertEquals(0, new BigDecimal("0.10").compareTo(assumptions.path("discountRate").decimalValue()));
        assertEquals(0, new BigDecimal("0.025").compareTo(assumptions.path("terminalGrowthRate").decimalValue()));
        assertFalse(result.has("history"));
        assertEquals(1, filings.profiles);
        assertEquals(1, filings.facts);
        assertEquals(1, filings.counts);
    }

    @Test
    void warningKeepsEstimateAndExplanationUnlessThereIsABlockingProblem() throws Exception {
        var warning = request("GOOGL", 200);
        assertEquals("WARNING", warning.path("status").asString());
        assertTrue(warning.path("reason").asString().contains("preferred"));
        assertTrue(warning.path("estimatedValuePerShare").isNumber());
        filings.stale = true;
        assertUnsupported(request("GOOGL", 200));
    }

    @Test
    void latestNegativeYearBlocksTheEstimate() throws Exception {
        filings.negativeIndex = 0;
        var result = request("TEST", 200);
        assertUnsupported(result);
        assertTrue(result.path("reason").asString().contains(yearEnd.toString()));
        assertEquals(0, filings.counts);
    }

    @Test
    void currentPolicyChecksOlderYearsEvenIfRecentThreeArePositive() throws Exception {
        filings.negativeIndex = 3;
        var result = request("TEST", 200);
        assertUnsupported(result);
        assertTrue(result.path("reason").asString().contains(yearEnd.minusYears(3).toString()));
    }

    @Test
    void missingCapitalSpendingCannotBeTreatedAsZero() throws Exception {
        filings.missingCapex = true;
        assertUnsupported(request("TEST", 200));
        assertEquals(0, filings.counts);
    }

    @Test
    void conflictingAmountsReturnAnExplanation() throws Exception {
        filings.conflict = true;
        var result = request("TEST", 200);
        assertUnsupported(result);
        assertTrue(result.path("reason").asString().contains("conflicting"));
    }

    @Test
    void futureFilingStopsBeforeRequestingShares() throws Exception {
        filings.future = true;
        assertUnsupported(request("TEST", 200));
        assertEquals(0, filings.counts);
    }

    private void assertUnsupported(JsonNode result) {
        assertEquals("UNSUPPORTED", result.path("status").asString());
        assertFalse(result.path("reason").asString().isBlank());
        assertTrue(result.path("estimatedValuePerShare").isNull());
        assertTrue(result.path("assumptions").isNull());
        assertTrue(result.path("source").isNull());
    }

    @Test
    void neverDisplaysAZeroPriceForAnEstimateBelowHalfACent() throws Exception {
        filings.shares = new BigDecimal("1000000");
        assertUnsupported(request("TEST", 200));
    }

    @Test
    void validationEndpointStillReturnsOnlyTheValidationDecision() throws Exception {
        var response = mvc.perform(get("/api/companies/validate").param("ticker", "GOOGL"))
                .andReturn().getResponse();
        assertEquals(200, response.getStatus());
        var result = JSON.readTree(response.getContentAsString());
        assertTrue(result.path("valid").asBoolean());
        assertEquals("WARNING", result.path("status").asString());
        assertFalse(result.has("estimatedValuePerShare"));
        assertEquals(1, filings.facts);
    }

    @Test
    void distinguishesMissingUnknownAndTemporarilyUnavailable() throws Exception {
        assertEquals("INVALID_TICKER", request(null, 400).path("code").asString());
        assertEquals("INVALID_TICKER", request("   ", 400).path("code").asString());
        assertEquals("NOT_FOUND", request("UNKNOWN", 404).path("code").asString());
        var error = request("OFFLINE", 502);
        assertEquals("SEC_UNAVAILABLE", error.path("code").asString());
        assertFalse(error.toString().contains("private upstream details"));
        assertEquals(0, filings.profiles);
    }
}