package com.lakeapps.worthmeter.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
public class SecTickerService {

    private static final String SEC_URL =
            "https://www.sec.gov/files/company_tickers.json";

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final JsonMapper jsonMapper;

    private JsonNode cachedDirectory;
    private Instant cacheExpiresAt = Instant.EPOCH;

    @Value("${sec.user-agent:}")
    private String userAgent;

    public SecTickerService(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public record Company(int cik, String ticker, String name) {}

    @Scheduled(initialDelay = 0,
            fixedDelay = 1,
            timeUnit = TimeUnit.HOURS)
    public void refreshTickerDirectory() {

        try {
            getCachedDirectory();
        } catch (IOException e) {
            System.err.println("SEC refresh failed: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String downloadTickerDirectory()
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

    private synchronized JsonNode getCachedDirectory()
            throws IOException, InterruptedException {

        if (cachedDirectory == null ||
                !Instant.now().isBefore(cacheExpiresAt)) {

            JsonNode directory = jsonMapper.readTree(
                    downloadTickerDirectory()
            );

            if (directory == null ||
                    !directory.isObject() ||
                    directory.size() == 0) {

                throw new IOException("Invalid SEC ticker directory");
            }

            cachedDirectory = directory;
            cacheExpiresAt = Instant.now().plus(Duration.ofHours(24));

            System.out.println("SEC ticker directory downloaded");
        }

        return cachedDirectory;
    }

    public String getTickerDirectory()
            throws IOException, InterruptedException {

        return getCachedDirectory().toString();
    }

    public Optional<Company> findByTicker(String ticker)
            throws IOException, InterruptedException {

        String symbol = ticker.trim();
        if (symbol.equalsIgnoreCase("Google") || symbol.equalsIgnoreCase("Alphabet")) {
            symbol = "GOOGL";
        }

        JsonNode directory = getCachedDirectory();

        for (JsonNode company : directory) {
            if (company.get("ticker").asString()
                    .equalsIgnoreCase(symbol)) {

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