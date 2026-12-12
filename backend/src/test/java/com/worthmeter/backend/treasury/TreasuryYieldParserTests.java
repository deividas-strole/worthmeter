package com.worthmeter.backend.treasury;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Objects;

import org.junit.jupiter.api.Test;

class TreasuryYieldParserTests {
    private final TreasuryYieldParser parser = new TreasuryYieldParser();

    @Test
    void selectsLatestPublishedRateAcrossHolidayAndWeekend() throws Exception {
        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/treasury/yearly-yields.xml"))) {
            var observation = parser.latest(input.readAllBytes(), 2026, LocalDate.parse("2026-07-05")).orElseThrow();
            assertThat(observation.date()).isEqualTo(LocalDate.parse("2026-07-02"));
            assertThat(observation.ratePercent()).isEqualByComparingTo("4.125");
        }
    }

    @Test
    void acceptsReportedZeroAndIdenticalDuplicates() {
        var observation = parser.latest(feed(entry("0") + entry("0.00")), 2026, LocalDate.parse("2026-07-02"))
                .orElseThrow();
        assertThat(observation.ratePercent()).isEqualByComparingTo("0");
    }

    @Test
    void rejectsConflictingLatestRates() {
        assertThatThrownBy(() -> parser.latest(feed(entry("4.25") + entry("4.50")), 2026,
                LocalDate.parse("2026-07-02"))).hasMessageContaining("Conflicting");
    }

    @Test
    void distinguishesEmptyFeedFromMalformedData() {
        var asOf = LocalDate.parse("2026-07-02");
        assertThat(parser.latest(feed(""), 2026, asOf)).isEmpty();
        assertThatThrownBy(() -> parser.latest(feed(entry("N/A")), 2026, asOf))
                .hasMessageContaining("Invalid Treasury 10-year");
        assertThatThrownBy(() -> parser.latest(feed(entry("4.25")), 2025, asOf))
                .hasMessageContaining("requested year");
        assertThatThrownBy(() -> parser.latest("<html/>".getBytes(StandardCharsets.UTF_8), 2026, asOf))
                .hasMessageContaining("Atom feed");
    }

    @Test
    void rejectsDoctypeAndExternalEntities() {
        String xml = """
                <!DOCTYPE feed [<!ENTITY sample SYSTEM "file:///fictional-secret.txt">]>
                <feed xmlns="http://www.w3.org/2005/Atom">&sample;</feed>
                """;
        assertThatThrownBy(() -> parser.latest(xml.getBytes(StandardCharsets.UTF_8), 2026, LocalDate.of(2026, 7, 2)))
                .isInstanceOf(TreasuryYieldException.class).hasMessageContaining("parse Treasury XML");
    }

    static byte[] feed(String entries) {
        return ("""
                <feed xmlns="http://www.w3.org/2005/Atom"
                      xmlns:d="http://schemas.microsoft.com/ado/2007/08/dataservices"
                      xmlns:m="http://schemas.microsoft.com/ado/2007/08/dataservices/metadata">
                """ + entries + "</feed>").getBytes(StandardCharsets.UTF_8);
    }

    static String entry(String rate) {
        return entry("2026-07-02", rate);
    }

    static String entry(String date, String rate) {
        return """
                <entry><content><m:properties>
                <d:NEW_DATE>%sT00:00:00</d:NEW_DATE>
                <d:BC_10YEAR>%s</d:BC_10YEAR>
                </m:properties></content></entry>
                """.formatted(date, rate);
    }
}
