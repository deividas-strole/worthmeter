package com.worthmeter.backend.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.worthmeter.backend.financials.CompanyFinancials.Coverage;
import com.worthmeter.backend.financials.CompanyFinancials.FinancingReview;
import com.worthmeter.backend.financials.CompanyFinancials.ListingReview;
import com.worthmeter.backend.financials.CompanyFinancials.Period;
import com.worthmeter.backend.financials.CompanyFinancials.ShareReview;
import com.worthmeter.backend.financials.CompanyFinancials.VerifiedEvidence;
import com.worthmeter.backend.financials.ValuationEvidenceSource;

@SpringBootTest(properties = "worthmeter.sec.user-agent=WorthMeter Tests tests@example.org")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ApiContractTests {
    private static final String ROOT = "/api/v1";
    private static final String CIK = "0000000017";
    private static final Instant NOW = Instant.parse("2026-03-01T15:00:00Z");
    private static final LocalDate AS_OF = LocalDate.parse("2026-03-01");
    private static final LocalDate SHARES_DATE = LocalDate.parse("2026-02-01");
    private static final URI EVIDENCE = URI.create("https://www.sec.gov/Archives/edgar/data/17/fictional.htm");
    private static final String TICKERS = """
            {"0":{"ticker":"EXMP","title":"Example Corporation","cik_str":17},
             "1":{"ticker":"EXMP","title":"Example Other","cik_str":29},
             "2":{"ticker":"UNSP","title":"Example Unsupported","cik_str":31}}
            """;
    private static final String YIELD = """
            <feed xmlns="http://www.w3.org/2005/Atom"
                  xmlns:d="http://schemas.microsoft.com/ado/2007/08/dataservices"
                  xmlns:m="http://schemas.microsoft.com/ado/2007/08/dataservices/metadata">
              <entry><content><m:properties>
                <d:NEW_DATE>2026-02-27T00:00:00</d:NEW_DATE><d:BC_10YEAR>4.25</d:BC_10YEAR>
              </m:properties></content></entry>
            </feed>
            """;

    @MockitoBean
    HttpClient http;
    @Autowired
    WebApplicationContext context;
    @Autowired
    Clock clock;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void healthAndInvalidInputsNeverCallUpstream() throws Exception {
        mvc.perform(get(ROOT + "/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get(ROOT + "/companies/search")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"));
        mvc.perform(get(ROOT + "/companies/search").param("q", "a".repeat(101)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_QUERY"));
        for (String limit : List.of("0", "51", "1.5", "", "999999999999999999")) {
            mvc.perform(get(ROOT + "/companies/search").param("q", "x").param("limit", limit))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_LIMIT"));
        }
        mvc.perform(get(ROOT + "/companies/EX_MP/profile")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TICKER"));
        mvc.perform(get(ROOT + "/companies/EXMP/financials").param("cik", "0000000000"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_CIK"));
        verifyNoInteractions(http);
    }

    @Test
    void searchAndProfileResolveIdentityAndShareDirectoryCache() throws Exception {
        secFixtures();
        mvc.perform(get(ROOT + "/companies/search").param("q", "exmp"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].cik").value(CIK))
                .andExpect(jsonPath("$.retrievedAt").value(NOW.toString())).andExpect(jsonPath("$.stale").value(false));
        mvc.perform(get(ROOT + "/companies/search").param("q", "Does not exist"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results").isEmpty());
        mvc.perform(get(ROOT + "/companies/EXMP/financials"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("AMBIGUOUS_TICKER"))
                .andExpect(jsonPath("$.requestId").isNotEmpty()).andExpect(jsonPath("$.details.candidates.length()").value(2));
        mvc.perform(get(ROOT + "/companies/EXMP/profile").param("cik", "0000000031"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMPANY_NOT_FOUND"));
        mvc.perform(get(ROOT + "/companies/unknown/profile"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMPANY_NOT_FOUND"));
        when(clock.instant()).thenReturn(NOW.plusSeconds(20));
        mvc.perform(get(ROOT + "/companies/exmp/profile").param("cik", CIK))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sic").value("3571"))
                .andExpect(jsonPath("$.industry").value("Example Industry"))
                .andExpect(jsonPath("$.coverage.status").value("SUPPORTED"))
                .andExpect(jsonPath("$.retrievedAt.tickerDirectory").value(NOW.toString()))
                .andExpect(jsonPath("$.retrievedAt.submissions").value(NOW.plusSeconds(20).toString()));
        mvc.perform(get(ROOT + "/companies/EXMP/profile").param("cik", "0000000029"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coverage.status").value("UNVERIFIED"));
        mvc.perform(get(ROOT + "/companies/UNSP/profile"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coverage.status").value("UNSUPPORTED"));
        verify(http).send(org.mockito.ArgumentMatchers.argThat((HttpRequest request) ->
                request.uri().getPath().endsWith("company_tickers.json")),
                org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
    }

    @Test
    void eligibleFinancialsPreserveExactValuesProvenanceAndSourceTimestamps() throws Exception {
        secFixtures();
        mvc.perform(get(ROOT + "/companies/EXMP/profile").param("cik", CIK)).andExpect(status().isOk());
        when(clock.instant()).thenReturn(NOW.plusSeconds(30));
        String latest = "$.annualCashFlows[2]";
        mvc.perform(get(ROOT + "/companies/EXMP/financials").param("cik", CIK))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asOf").value(AS_OF.toString()))
                .andExpect(jsonPath("$.valuationEligibility.supported").value(true))
                .andExpect(jsonPath(latest + ".fiscalYear").value(2025))
                .andExpect(jsonPath(latest + ".operatingCashFlow.amount").value("9007199254740993"))
                .andExpect(jsonPath(latest + ".debtProceeds.amount").value("0"))
                .andExpect(jsonPath(latest + ".debtProceeds.provenance.concept").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath(latest + ".debtProceeds.provenance.reviewSourceUrl").value(EVIDENCE.toString()))
                .andExpect(jsonPath(latest + ".operatingCashFlow.provenance.accessionNumber").value(accession(2025)))
                .andExpect(jsonPath(latest + ".operatingCashFlow.provenance.filingUrl").value(
                        "https://www.sec.gov/Archives/edgar/data/17/000000001726000001/annual.htm"))
                .andExpect(jsonPath(latest + ".reportedFreeCashFlow.amount").value("9007199254740992"))
                .andExpect(jsonPath("$.totalDebt").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.valuationInputs.methodVersion").value("FCFE_DCF_V1"))
                .andExpect(jsonPath("$.valuationInputs.baseFcfe.amount").value("9007199254740992"))
                .andExpect(jsonPath("$.valuationInputs.baseFcfe.periodEnds[*]").value(
                        org.hamcrest.Matchers.contains("2023-12-31", "2024-12-31", "2025-12-31")))
                .andExpect(jsonPath("$.valuationInputs.sharesOutstanding.basis").value("COMMON_POINT_IN_TIME"))
                .andExpect(jsonPath("$.retrievedAt.submissions").value(NOW.toString()))
                .andExpect(jsonPath("$.retrievedAt.companyFacts").value(NOW.plusSeconds(30).toString()))
                .andExpect(jsonPath("$.stale").value(false));
    }

    @Test
    void unsupportedListingRetainsPartialHistoricalFacts() throws Exception {
        secFixtures();
        mvc.perform(get(ROOT + "/companies/UNSP/financials"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annualCashFlows[2].reportedFreeCashFlow.amount").value("9007199254740992"))
                .andExpect(jsonPath("$.annualCashFlows[2].debtProceeds").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.sharesOutstanding").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.valuationInputs").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.valuationEligibility.supported").value(false))
                .andExpect(jsonPath("$.valuationEligibility.reasons[*].code").value(
                        org.hamcrest.Matchers.hasItem("UNSUPPORTED_LISTING")));
    }

    @Test
    void treasuryUsesOfficialDateAndPreservesCachedRetrievalTime() throws Exception {
        var yield = response(200, YIELD.getBytes(StandardCharsets.UTF_8), Map.of());
        when(http.sendAsync(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any()))
                .thenReturn(CompletableFuture.completedFuture(yield));
        mvc.perform(get(ROOT + "/market/risk-free-rate")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ratePercent").value("4.25"))
                .andExpect(jsonPath("$.observationDate").value("2026-02-27"))
                .andExpect(jsonPath("$.sourceUrl").value(org.hamcrest.Matchers.endsWith("=2026")));
        when(clock.instant()).thenReturn(NOW.plusSeconds(60));
        mvc.perform(get(ROOT + "/market/risk-free-rate")).andExpect(status().isOk())
                .andExpect(jsonPath("$.retrievedAt").value(NOW.toString()));
        verify(http).sendAsync(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any());
    }

    @Test
    void returnsBadGatewayForInvalidUpstreamPayloadWithoutLeakingIt() throws Exception {
        var invalid = response(200, "<html>Provider internals</html>", Map.of());
        when(http.send(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(invalid);
        mvc.perform(get(ROOT + "/companies/search").param("q", "exmp"))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("UPSTREAM_INVALID_RESPONSE"))
                .andExpect(jsonPath("$.message").value("The upstream source returned unusable data."));
    }

    @Test
    void expiredDataIsWithheldOnUpstreamThrottleWithRetryDeadline() throws Exception {
        var success = response(200, TICKERS, Map.of());
        var throttled = response(429, "", Map.of("Retry-After", List.of("180")));
        when(http.send(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(success).thenReturn(throttled);
        mvc.perform(get(ROOT + "/companies/search").param("q", "exmp")).andExpect(status().isOk());
        when(clock.instant()).thenReturn(NOW.plusSeconds(86_400));
        mvc.perform(get(ROOT + "/companies/search").param("q", "exmp"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"))
                .andExpect(header().string("Retry-After", "180")).andExpect(jsonPath("$.results").doesNotExist());
        mvc.perform(get(ROOT + "/companies/search").param("q", "exmp"))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "180"))
                .andExpect(jsonPath("$.results").doesNotExist());
        verify(http, times(2)).send(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
        verify(http, never()).sendAsync(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any());
    }

    private void secFixtures() throws Exception {
        when(http.send(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenAnswer(call -> {
            HttpRequest request = call.getArgument(0);
            String path = request.uri().getPath();
            if (path.endsWith("company_tickers.json")) {
                return response(200, TICKERS, Map.of());
            }
            String cik = path.substring(path.lastIndexOf("CIK") + 3, path.length() - 5);
            return response(200, path.startsWith("/submissions/") ? submissions(cik) : facts(cik), Map.of());
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> HttpResponse<T> response(int status, T body, Map<String, List<String>> headers) {
        HttpResponse<T> result = mock(HttpResponse.class);
        when(result.statusCode()).thenReturn(status);
        when(result.body()).thenReturn(body);
        when(result.headers()).thenReturn(HttpHeaders.of(headers, (key, value) -> true));
        return result;
    }

    private static String submissions(String cik) {
        return """
                {"cik":"%s","name":"Fictional Example","sic":"3571","sicDescription":"Example Industry",
                 "filings":{"recent":{"accessionNumber":["%s","%s","%s"],
                    "form":["10-K","10-K","10-K"],"filingDate":["2024-02-15","2025-02-15","2026-02-15"],
                    "reportDate":["2023-12-31","2024-12-31","2025-12-31"],
                    "primaryDocument":["annual.htm","annual.htm","annual.htm"]}}}
                """.formatted(cik, accession(2023), accession(2024), accession(2025));
    }

    private static String facts(String cik) {
        return """
                {"cik":%d,"entityName":"Fictional Example","facts":{"us-gaap":{
                  "NetCashProvidedByUsedInOperatingActivities":{"units":{"USD":[%s]}},
                  "PaymentsToAcquirePropertyPlantAndEquipment":{"units":{"USD":[%s]}}
                },"dei":{"EntityCommonStockSharesOutstanding":{"units":{"shares":[
                  {"end":"2026-02-01","val":10000000,"accn":"%s","filed":"2026-02-15","form":"10-K"}
                ]}}}}}
                """.formatted(Long.parseLong(cik), amounts("9007199254740993"), amounts("1"), accession(2025));
    }

    private static String amounts(String amount) {
        return IntStream.rangeClosed(2023, 2025).mapToObj(year -> """
                {"start":"%d-01-01","end":"%d-12-31","val":%s,"accn":"%s","filed":"%d-02-15","form":"10-K","fy":%d}
                """.formatted(year, year, amount, accession(year), year + 1, year)).collect(Collectors.joining(","));
    }

    private static String accession(int year) {
        return "0000000017-%02d-000001".formatted(year - 1999);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixtures {
        @Bean
        @Primary
        Clock apiClock() {
            return mock(Clock.class);
        }

        @Bean
        ValuationEvidenceSource fictionalEvidence() {
            return (cik, listing, asOf) -> {
                if ("UNSP".equals(listing)) {
                    return Optional.of(new VerifiedEvidence(cik, listing, new ListingReview(Coverage.UNSUPPORTED,
                            EVIDENCE), null, List.of()));
                }
                if (!CIK.equals(cik)) {
                    return Optional.empty();
                }
                var financing = IntStream.rangeClosed(2023, 2025).mapToObj(year -> new FinancingReview(
                        new Period(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31)),
                        accession(year), true, true, EVIDENCE)).toList();
                return Optional.of(new VerifiedEvidence(cik, listing, new ListingReview(Coverage.ELIGIBLE, EVIDENCE),
                        new ShareReview(SHARES_DATE, accession(2025), AS_OF, new BigDecimal("10000000"), EVIDENCE),
                        financing));
            };
        }
    }
}
