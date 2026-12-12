package com.worthmeter.backend.sec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecHttpClientTests {
    private static final String AGENT = "Example App contact@example.org";
    private final HttpClient http = mock(HttpClient.class);
    private final Clock clock = Clock.systemUTC();
    private final SecHttpClient client = new SecHttpClient(http, new SecRequestLimiter(clock), clock);

    @Test
    void requiresAContactBeforeSending() {
        assertThatThrownBy(() -> client.fetch(SecTickerDirectory.SOURCE, "WorthMeter"))
                .isInstanceOf(SecDirectoryException.class).hasMessageContaining("WORTHMETER_SEC_USER_AGENT");
        verifyNoInteractions(http);
    }

    @Test
    void retriesTransientErrorsAndSetsHeadersAndTimeout() throws Exception {
        var unavailable = response(503, Map.of());
        var success = response(200, Map.of());
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(unavailable, success);

        assertThat(client.fetch(SecTickerDirectory.SOURCE, AGENT)).isEqualTo("{}");
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(request.capture(), any());
        assertThat(request.getValue().headers().firstValue("User-Agent")).contains(AGENT);
        assertThat(request.getValue().timeout()).contains(Duration.ofSeconds(10));
        assertThat(request.getValue().uri().toString()).endsWith("/files/company_tickers.json");
    }

    @Test
    void remembersLongRetryAfterWithoutKeepingTheCallerWaiting() throws Exception {
        var throttled = response(429, Map.of("Retry-After", List.of("120")));
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(throttled);

        assertThatThrownBy(() -> client.fetch(SecTickerDirectory.SOURCE, AGENT)).isInstanceOf(SecDirectoryException.class);
        var facts = java.net.URI.create("https://data.sec.gov/api/xbrl/companyfacts/CIK0000000017.json");
        assertThatThrownBy(() -> client.fetch(facts, AGENT)).hasMessageContaining("paused");
        verify(http).send(any(), any());
    }

    @Test
    void stopsAfterThreeAttempts() throws Exception {
        var unavailable = response(503, Map.of());
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenReturn(unavailable);

        assertThatThrownBy(() -> client.fetch(SecTickerDirectory.SOURCE, AGENT)).isInstanceOf(SecDirectoryException.class);
        verify(http, times(3)).send(any(), any());
    }

    @Test
    void understandsHttpDateRetryAfterAndIgnoresMalformedValues() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        assertThat(SecHttpClient.retryDeadline("Thu, 1 Jan 2026 00:00:15 GMT", now))
                .contains(now.plusSeconds(15));
        assertThat(SecHttpClient.retryDeadline("bad-header", now)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status, Map<String, List<String>> headers) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.headers()).thenReturn(HttpHeaders.of(headers, (name, value) -> true));
        when(response.body()).thenReturn("{}");
        return response;
    }
}
