package com.lakeapps.worthmeter.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.Optional;

@Service
public class SecTickerService {

    private final JsonMapper jsonMapper;

    public SecTickerService(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    private static final String SEC_URL =
            "https://www.sec.gov/files/company_tickers.json";

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${sec.user-agent:}")
    private String userAgent;

    public record Company(int cik, String ticker, String name) {}

    public String getTickerDirectory()
            throws IOException, InterruptedException {

        if (userAgent.isBlank()) {
            throw new IllegalStateException("SEC User-Agent is missing");
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(SEC_URL))
                .header("User-Agent", userAgent)
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("SEC HTTP error: " + response.statusCode());
        }

        return response.body();
    }

    public Optional<Company> findByTicker(String ticker)
            throws IOException, InterruptedException {

        JsonNode directory = jsonMapper.readTree(getTickerDirectory());

        for (JsonNode company : directory) {
            if (company.get("ticker").asString()
                    .equalsIgnoreCase(ticker.trim())) {

                return Optional.of(new Company(
                        company.get("cik_str").asInt(),
                        company.get("ticker").asString(),
                        company.get("title").asString()
                ));
            }
        }

        return Optional.empty();
    }

}