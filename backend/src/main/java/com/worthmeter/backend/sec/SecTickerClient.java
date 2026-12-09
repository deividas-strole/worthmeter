package com.worthmeter.backend.sec;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
final class SecTickerClient {
    private static final URI DIRECTORY = URI.create("https://www.sec.gov/files/company_tickers.json");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final Duration MAX_RETRY_WAIT = Duration.ofSeconds(2);
    private static final int MAX_ATTEMPTS = 3;
    private static final Pattern DESCRIPTIVE_AGENT =
            Pattern.compile("[ -~]+\\s[^\\s@]+@[^\\s@]+\\.[^\\s@]+");

    private final HttpClient http;
    private final SecRequestLimiter limiter;

    SecTickerClient(HttpClient http, SecRequestLimiter limiter) {
        this.http = http;
        this.limiter = limiter;
    }

    String fetchDirectory(String userAgent) {
        if (!DESCRIPTIVE_AGENT.matcher(userAgent).matches()) {
            throw new SecDirectoryException("Set WORTHMETER_SEC_USER_AGENT to an application name and contact email.");
        }
        HttpRequest request = HttpRequest.newBuilder(DIRECTORY)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .timeout(TIMEOUT)
                .GET()
                .build();

        try {
            for (int attempt = 1; ; attempt++) {
                limiter.acquire();
                HttpResponse<String> response;
                try {
                    response = http.send(request, HttpResponse.BodyHandlers.ofString());
                } catch (IOException e) {
                    if (attempt == MAX_ATTEMPTS) {
                        throw new SecDirectoryException("SEC ticker directory request failed.", e);
                    }
                    Thread.sleep(backoff(attempt));
                    continue;
                }
                int status = response.statusCode();
                if (status == 200) {
                    return response.body();
                }
                if (status != 429 && status != 500 && status != 502 && status != 503 && status != 504) {
                    throw new SecDirectoryException("SEC ticker directory returned HTTP " + status + ".");
                }

                Instant now = Instant.now();
                Instant deadline = response.headers().firstValue("Retry-After")
                        .flatMap(value -> retryDeadline(value, now))
                        .orElse(now.plus(backoff(attempt)));
                // Preserve the pause across requests, even if this call cannot wait.
                limiter.pauseUntil(deadline);
                if (attempt == MAX_ATTEMPTS || deadline.isAfter(now.plus(MAX_RETRY_WAIT))) {
                    throw new SecDirectoryException("SEC ticker directory is temporarily unavailable.");
                }
                Duration wait = Duration.between(Instant.now(), deadline);
                if (!wait.isNegative()) {
                    Thread.sleep(wait);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SecDirectoryException("SEC ticker directory request was interrupted.", e);
        }
    }

    private static Duration backoff(int attempt) {
        return Duration.ofMillis(250L * attempt);
    }

    static Optional<Instant> retryDeadline(String value, Instant now) {
        if (value.matches("[0-9]+")) {
            try {
                return Optional.of(now.plusSeconds(Long.parseLong(value)));
            } catch (java.time.DateTimeException | ArithmeticException | NumberFormatException e) {
                return Optional.of(Instant.MAX);
            }
        }
        try {
            return Optional.of(ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }
}
