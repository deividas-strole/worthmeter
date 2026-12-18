package com.lakeapps.worthmeter.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@Service
public class SecCompanyFactsService {

    private static final String SEC_URL =
            "https://data.sec.gov/api/xbrl/companyfacts/CIK%s.json";

    private static final int MAX_HISTORY_YEARS = 10;

    private final JsonMapper jsonMapper;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${sec.user-agent:}")
    private String userAgent;

    public SecCompanyFactsService(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public record AnnualCashFlow(
            LocalDate start,
            LocalDate end,
            BigDecimal amountUsd,
            LocalDate filed,
            String accessionNumber
    ) {}

    public String getCompanyFacts(int cik)
            throws IOException, InterruptedException {

        if (userAgent.isBlank()) {
            throw new IllegalStateException("SEC User-Agent is missing");
        }

        String formattedCik = String.format(Locale.ROOT, "%010d", cik);
        String url = SEC_URL.formatted(formattedCik);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("User-Agent", userAgent)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("SEC HTTP error: " + response.statusCode());
        }

        return response.body();
    }

    public List<AnnualCashFlow> getAnnualOperatingCashFlows(int cik)
            throws IOException, InterruptedException {

        JsonNode root = jsonMapper.readTree(getCompanyFacts(cik));

        JsonNode observations = root
                .path("facts")
                .path("us-gaap")
                .path("NetCashProvidedByUsedInOperatingActivities")
                .path("units")
                .path("USD");

        if (!observations.isArray()) {
            return List.of();
        }

        Map<LocalDate, AnnualCashFlow> annualCashFlows =
                new TreeMap<>(Comparator.reverseOrder());

        for (JsonNode fact : observations) {

            if (!fact.hasNonNull("start") ||
                    !fact.hasNonNull("end") ||
                    !fact.hasNonNull("filed") ||
                    !fact.hasNonNull("accn") ||
                    !fact.hasNonNull("form") ||
                    !fact.hasNonNull("val") ||
                    !fact.get("val").isNumber()) {
                continue;
            }

            String form = fact.get("form").asString();

            if (!form.equals("10-K") && !form.equals("10-K/A")) {
                continue;
            }

            LocalDate start = LocalDate.parse(
                    fact.get("start").asString()
            );

            LocalDate end = LocalDate.parse(
                    fact.get("end").asString()
            );

            LocalDate filed = LocalDate.parse(
                    fact.get("filed").asString()
            );

            long days = ChronoUnit.DAYS.between(start, end) + 1;

            if (days < 350 || days > 380) {
                continue;
            }

            AnnualCashFlow cashFlow = new AnnualCashFlow(
                    start,
                    end,
                    fact.get("val").decimalValue(),
                    filed,
                    fact.get("accn").asString()
            );

            AnnualCashFlow existing = annualCashFlows.get(end);

            if (existing == null || filed.isAfter(existing.filed())) {
                annualCashFlows.put(end, cashFlow);
            }
        }

        return annualCashFlows.values()
                .stream()
                .limit(MAX_HISTORY_YEARS)
                .toList();
    }
}