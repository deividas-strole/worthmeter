package com.worthmeter.backend.sec;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
final class SecHttpClient {
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final Duration MAX_RETRY_WAIT = Duration.ofSeconds(2);
    private static final int MAX_ATTEMPTS = 3;
    private static final Pattern DESCRIPTIVE_AGENT =
            Pattern.compile("[ -~]+\\s[^\\s@]+@[^\\s@]+\\.[^\\s@]+");

    private final HttpClient http;
    private final SecRequestLimiter limiter;
    private final Clock clock;

    SecHttpClient(HttpClient http, SecRequestLimiter limiter, Clock clock) {
        this.http = http;
        this.limiter = limiter;
        this.clock = clock;
    }

    String fetch(URI source, String userAgent) {
        if (!DESCRIPTIVE_AGENT.matcher(userAgent).matches()) {
            throw SecDirectoryException.configuration("Set WORTHMETER_SEC_USER_AGENT to an application name and contact email.");
        }
        HttpRequest request = HttpRequest.newBuilder(source)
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
                        throw SecDirectoryException.transportFailure("SEC data source request failed.", e);
                    }
                    Thread.sleep(backoff(attempt));
                    continue;
                }
                int status = response.statusCode();
                if (status == 200) {
                    return response.body();
                }
                if (status != 429 && status != 500 && status != 502 && status != 503 && status != 504) {
                    throw new SecDirectoryException("SEC data source returned HTTP " + status + ".");
                }

                Instant now = clock.instant();
                Instant deadline = response.headers().firstValue("Retry-After")
                        .flatMap(value -> retryDeadline(value, now))
                        .orElse(now.plus(backoff(attempt)));
                // Preserve the pause across requests, even if this call cannot wait.
                limiter.pauseUntil(deadline);
                if (attempt == MAX_ATTEMPTS || deadline.isAfter(now.plus(MAX_RETRY_WAIT))) {
                    throw SecDirectoryException.unavailable("SEC data source is temporarily unavailable.", deadline);
                }
                Duration wait = Duration.between(clock.instant(), deadline);
                if (!wait.isNegative()) {
                    Thread.sleep(wait);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw SecDirectoryException.transportFailure("SEC data source request was interrupted.", e);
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
