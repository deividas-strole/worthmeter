package com.worthmeter.backend.sec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SecCompanyDataServiceTests {
    private static final String CIK = "0000000017";
    private static final String AGENT = "Example App contact@example.org";
    private static final URI SUBMISSIONS = URI.create("https://data.sec.gov/submissions/CIK0000000017.json");
    private static final URI FACTS = URI.create("https://data.sec.gov/api/xbrl/companyfacts/CIK0000000017.json");
    private static final Instant NOW = Instant.parse("2026-03-01T00:00:00Z");

    private final Clock clock = mock(Clock.class);
    private final SecHttpClient client = mock(SecHttpClient.class);
    private final SecCompanyDataService service =
            new SecCompanyDataService(client, new SecCompanyDataParser(JsonMapper.builder().build()), clock, AGENT);

    @BeforeEach
    void setTime() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void retrievesAndCachesBothFeedsWithOriginalFilingMetadata() throws Exception {
        String submissions = fixture("submissions.json");
        String facts = fixture("company-facts.json");
        when(client.fetch(SUBMISSIONS, AGENT)).thenReturn(submissions);
        when(client.fetch(FACTS, AGENT)).thenReturn(facts);

        var profile = service.submissions(CIK);
        var companyFacts = service.companyFacts(CIK);
        assertThat(profile).isEqualTo(new SecCompanyData(CIK, "Example Corporation", SUBMISSIONS, NOW, submissions));
        assertThat(companyFacts).isEqualTo(new SecCompanyData(CIK, "Example Corporation", FACTS, NOW, facts));
        assertThat(service.submissions(CIK)).isSameAs(profile);
        assertThat(service.companyFacts(CIK)).isSameAs(companyFacts);
        verify(client).fetch(SUBMISSIONS, AGENT);
        verify(client).fetch(FACTS, AGENT);
    }

    @Test
    void rejectsInvalidCikBeforeCallingSec() {
        assertThatThrownBy(() -> service.submissions("17")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.companyFacts("0000000000")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(client);
    }

    @Test
    void doesNotServeExpiredDataWhenTheSourceIsUnavailable() throws Exception {
        String facts = fixture("company-facts.json");
        when(client.fetch(FACTS, AGENT)).thenReturn(facts)
                .thenThrow(new SecDirectoryException("SEC data source is temporarily unavailable."))
                .thenReturn(facts);
        service.companyFacts(CIK);

        Instant expired = NOW.plusSeconds(86_400);
        when(clock.instant()).thenReturn(expired);
        assertThatThrownBy(() -> service.companyFacts(CIK)).hasMessageContaining("unavailable");
        assertThatThrownBy(() -> service.companyFacts(CIK)).hasMessageContaining("paused");
        verify(client, times(2)).fetch(FACTS, AGENT);

        when(clock.instant()).thenReturn(expired.plusSeconds(30));
        assertThat(service.companyFacts(CIK).retrievedAt()).isEqualTo(expired.plusSeconds(30));
        verify(client, times(3)).fetch(FACTS, AGENT);
    }

    @Test
    void rejectsAResponseForAnotherCik() {
        when(client.fetch(FACTS, AGENT)).thenReturn("""
                {"cik":29,"entityName":"Another Example Company","facts":{}}
                """);
        assertThatThrownBy(() -> service.companyFacts(CIK))
                .isInstanceOf(SecDirectoryException.class).hasMessageContaining("requested CIK");
    }

    private String fixture(String name) throws Exception {
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/sec/" + name))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
