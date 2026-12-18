package com.lakeapps.worthmeter.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;

@Service
public class SecCompanyFactsService {

    private static final String SEC_URL =
            "https://data.sec.gov/api/xbrl/companyfacts/CIK%s.json";

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${sec.user-agent:}")
    private String userAgent;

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
}