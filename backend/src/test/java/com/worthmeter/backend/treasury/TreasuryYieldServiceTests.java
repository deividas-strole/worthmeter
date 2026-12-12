package com.worthmeter.backend.treasury;

import static com.worthmeter.backend.treasury.TreasuryYieldParserTests.entry;
import static com.worthmeter.backend.treasury.TreasuryYieldParserTests.feed;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TreasuryYieldServiceTests {
    private static final Instant NOW = Instant.parse("2026-07-05T19:00:00Z");
    private final Clock clock = mock(Clock.class);
    private final TreasuryYieldClient client = mock(TreasuryYieldClient.class);
    private final TreasuryYieldService service = new TreasuryYieldService(client, new TreasuryYieldParser(), clock);

    @BeforeEach
    void setClock() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void refreshesAtTwoHourBoundaryAndKeepsOriginalRetrievalTimeOnCacheHit() {
        Instant expiry = NOW.plusSeconds(7200);
        when(client.fetch(2026)).thenReturn(response(2026, NOW, entry("4.25")),
                response(2026, expiry, entry("4.30")));
        var first = service.latest();
        assertThat(first.tenor()).isEqualTo("10Y");
        assertThat(first.source().toString()).endsWith("=2026");
        assertThat(first.observationDate()).isEqualTo(LocalDate.parse("2026-07-02"));
        assertThat(first.retrievedAt()).isEqualTo(NOW);
        when(clock.instant()).thenReturn(expiry.minusSeconds(1));
        assertThat(service.latest()).isSameAs(first);
        when(clock.instant()).thenReturn(expiry);
        assertThat(service.latest().ratePercent()).isEqualByComparingTo("4.30");
        verify(client, times(2)).fetch(2026);
    }

    @Test
    void checksPreviousYearOnlyAfterValidEmptyYearAndUsesEasternDate() {
        Instant januaryFirst = Instant.parse("2026-01-01T05:01:00Z");
        when(clock.instant()).thenReturn(januaryFirst);
        when(client.fetch(2026)).thenReturn(response(2026, januaryFirst, entry("2026-01-02", "4.30")));
        when(client.fetch(2025)).thenReturn(response(2025, januaryFirst, entry("2025-12-31", "4.25")));
        var result = service.latest();
        assertThat(result.observationDate()).isEqualTo(LocalDate.parse("2025-12-31"));
        assertThat(result.source().toString()).endsWith("=2025");
        verify(client).fetch(2026);
        verify(client).fetch(2025);

        Instant stillDecember = januaryFirst.minusSeconds(120);
        when(clock.instant()).thenReturn(stillDecember);
        new TreasuryYieldService(client, new TreasuryYieldParser(), clock).latest();
        verify(client, times(2)).fetch(2025);
        verifyNoMoreInteractions(client);
    }

    @Test
    void withholdsExpiredResultAndSuppressesRequestsUntilRetryAfter() {
        Instant expiry = NOW.plusSeconds(7200);
        Instant retryAt = expiry.plusSeconds(180);
        when(client.fetch(2026)).thenReturn(response(2026, NOW, entry("4.25")))
                .thenThrow(new TreasuryYieldException("Treasury yield feed returned HTTP 429.", retryAt, null))
                .thenReturn(response(2026, retryAt, entry("4.30")));
        service.latest();
        when(clock.instant()).thenReturn(expiry);
        assertThatThrownBy(service::latest).hasMessageContaining("429");
        when(clock.instant()).thenReturn(retryAt.minusSeconds(1));
        assertThatThrownBy(service::latest).hasMessageContaining("paused");
        verify(client, times(2)).fetch(2026);
        verifyNoMoreInteractions(client);
        when(clock.instant()).thenReturn(retryAt);
        assertThat(service.latest().ratePercent()).isEqualByComparingTo("4.30");
    }

    @Test
    void malformedFeedHasSixtySecondCooldownAndNoYearFallback() {
        when(client.fetch(2026)).thenReturn(response(2026, NOW, entry("bad")),
                response(2026, NOW.plusSeconds(60), entry("4.25")));
        assertThatThrownBy(service::latest).hasMessageContaining("Invalid Treasury");
        when(clock.instant()).thenReturn(NOW.plusSeconds(59));
        assertThatThrownBy(service::latest).hasMessageContaining("paused");
        verify(client).fetch(2026);
        verifyNoMoreInteractions(client);
        when(clock.instant()).thenReturn(NOW.plusSeconds(60));
        assertThat(service.latest().ratePercent()).isEqualByComparingTo("4.25");
    }

    @Test
    void sharesOneRefreshBetweenTwoCallers() throws Exception {
        var fetching = new CountDownLatch(1);
        var complete = new CountDownLatch(1);
        when(client.fetch(2026)).thenAnswer(call -> {
            fetching.countDown();
            assertThat(complete.await(5, TimeUnit.SECONDS)).isTrue();
            return response(2026, NOW, entry("4.25"));
        });
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit((Callable<TreasuryYield>) service::latest);
            try {
                assertThat(fetching.await(5, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit((Callable<TreasuryYield>) service::latest);
                complete.countDown();
                assertThat(second.get(5, TimeUnit.SECONDS)).isSameAs(first.get(5, TimeUnit.SECONDS));
            } finally {
                complete.countDown();
            }
        }
        verify(client).fetch(2026);
    }

    private static TreasuryYieldClient.Feed response(int year, Instant at, String entries) {
        return new TreasuryYieldClient.Feed(URI.create("https://example.org/xml?year=" + year), at, feed(entries));
    }
}
