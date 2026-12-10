package com.worthmeter.backend.sec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SecTickerDirectoryTests {
    private static final String AGENT = "Example App contact@example.org";
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private final SecHttpClient client = mock(SecHttpClient.class);
    private final Clock clock = mock(Clock.class);
    private final SecTickerDirectory directory =
            new SecTickerDirectory(client, new SecTickerParser(JsonMapper.builder().build()), clock, AGENT);
    private String fixture;

    @BeforeEach
    void loadFixture() throws Exception {
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/sec/company-tickers.json"))) {
            fixture = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        when(clock.instant()).thenReturn(NOW);
        when(client.fetch(SecTickerDirectory.SOURCE, AGENT)).thenReturn(fixture);
    }

    @Test
    void normalizesCikAndTickerWithoutDroppingPunctuation() {
        assertThat(directory.findTicker(" exmp.a "))
                .containsExactly(new SecTickerDirectory.Company("EXMP.A", "Example Corporation", "0000000017"));
        assertThat(directory.findTicker("EXMP-A")).isEmpty();
        assertThat(directory.findTicker("EXMP-B")).hasSize(1);
        verify(client).fetch(SecTickerDirectory.SOURCE, AGENT);
    }

    @Test
    void searchesByNameAndTickerAndRetainsAmbiguousMatches() {
        assertThat(directory.findTicker("EXMP"))
                .extracting(SecTickerDirectory.Company::cik).containsExactly("0000000031", "0000000029");
        assertThat(directory.search("example corporation", 5))
                .extracting(SecTickerDirectory.Company::ticker).containsExactly("EXMP-B", "EXMP.A");
        assertThat(directory.search("example", 1))
                .extracting(SecTickerDirectory.Company::name).containsExactly("Example Labs");
        assertThat(directory.search("exmp", 2))
                .extracting(SecTickerDirectory.Company::ticker).containsExactly("EXMP", "EXMP");
        assertThat(directory.search("unknown", 10)).isEmpty();
    }

    @Test
    void rejectsInvalidQueriesBeforeFetching() {
        assertThatThrownBy(() -> directory.search(" ", 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> directory.search("example", 51)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> directory.findTicker(null)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(client);
    }

    @Test
    void expiresCacheAndSuppressesRepeatedFailedRefreshes() {
        assertThat(directory.findTicker("EXMP")).hasSize(2);
        when(clock.instant()).thenReturn(NOW.plusSeconds(86_400));
        when(client.fetch(SecTickerDirectory.SOURCE, AGENT)).thenReturn("{\"0\":{\"ticker\":\"EXMP\"}}", fixture);

        assertThatThrownBy(() -> directory.findTicker("EXMP"))
                .isInstanceOf(SecDirectoryException.class).hasMessageContaining("invalid company entry");
        assertThatThrownBy(() -> directory.findTicker("EXMP"))
                .isInstanceOf(SecDirectoryException.class).hasMessageContaining("paused");
        verify(client, times(2)).fetch(SecTickerDirectory.SOURCE, AGENT);

        when(clock.instant()).thenReturn(NOW.plusSeconds(86_430));
        assertThat(directory.findTicker("EXMP")).hasSize(2);
        verify(client, times(3)).fetch(SecTickerDirectory.SOURCE, AGENT);
    }
}
