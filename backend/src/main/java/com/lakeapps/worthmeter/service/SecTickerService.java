package com.lakeapps.worthmeter.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Service
public class SecTickerService {

    private static final String SEC_URL =
            "https://www.sec.gov/files/company_tickers.json";

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${sec.user-agent:}")
    private String userAgent;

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
}