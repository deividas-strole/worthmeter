package com.worthmeter.backend.treasury;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class TreasuryYieldClientTests {
    private static final Instant NOW = Instant.parse("2026-12-11T16:00:00Z");
    private final HttpClient http = mock(HttpClient.class);
    private final TreasuryYieldClient client = new TreasuryYieldClient(http, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void requestsOfficialNominalYearWithTimeout() {
        var success = response(200, null);
        when(http.sendAsync(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any()))
                .thenReturn(CompletableFuture.completedFuture(success));
        var result = client.fetch(2026);

        var captured = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).sendAsync(captured.capture(), any());
        var request = captured.getValue();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.uri().toString()).isEqualTo(
                "https://home.treasury.gov/resource-center/data-chart-center/interest-rates/pages/xml"
                + "?data=daily_treasury_yield_curve&field_tdr_date_value=2026");
        assertThat(request.timeout()).contains(Duration.ofSeconds(10));
        assertThat(result.retrievedAt()).isEqualTo(NOW);
        assertThat(result.xml()).containsExactly(1, 2);
    }

    @Test
    void preservesNumericAndHttpDateRetryAfterWithoutRetryingInClient() {
        var numeric = response(429, "180");
        var date = response(503, "Fri, 11 Dec 2026 16:05:00 GMT");
        when(http.sendAsync(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any()))
                .thenReturn(CompletableFuture.completedFuture(numeric))
                .thenReturn(CompletableFuture.completedFuture(date));
        assertThatThrownBy(() -> client.fetch(2026)).isInstanceOfSatisfying(TreasuryYieldException.class,
                e -> assertThat(e.retryNotBefore()).isEqualTo(NOW.plusSeconds(180)));
        assertThatThrownBy(() -> client.fetch(2026)).isInstanceOfSatisfying(TreasuryYieldException.class,
                e -> assertThat(e.retryNotBefore()).isEqualTo(NOW.plusSeconds(300)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void cancelsDownloadWhenWholeRequestTimesOut() throws Exception {
        CompletableFuture<HttpResponse<byte[]>> pending = mock(CompletableFuture.class);
        when(pending.get(10_000, TimeUnit.MILLISECONDS)).thenThrow(new TimeoutException());
        when(http.sendAsync(any(), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<byte[]>>any()))
                .thenReturn(pending);
        assertThatThrownBy(() -> client.fetch(2026)).hasMessageContaining("timed out");
        verify(pending).cancel(true);
    }

    @Test
    void cancelsStreamAtBodySizeLimit() {
        var subscriber = new TreasuryYieldClient.BoundedBody();
        Flow.Subscription subscription = mock(Flow.Subscription.class);
        subscriber.onSubscribe(subscription);
        subscriber.onNext(List.of(ByteBuffer.allocate(TreasuryYieldClient.MAX_BODY_BYTES + 1)));
        assertThatThrownBy(() -> subscriber.getBody().toCompletableFuture().join())
                .hasRootCauseMessage("Treasury XML exceeded the response size limit.");
        verify(subscription).cancel();
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<byte[]> response(int status, String retryAfter) {
        HttpResponse<byte[]> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(new byte[]{1, 2});
        when(response.headers()).thenReturn(HttpHeaders.of(
                retryAfter == null ? Map.of() : Map.of("Retry-After", List.of(retryAfter)), (k, v) -> true));
        return response;
    }
}
