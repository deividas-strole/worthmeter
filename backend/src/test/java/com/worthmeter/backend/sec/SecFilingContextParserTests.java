package com.worthmeter.backend.sec;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SecFilingContextParserTests {
    private final SecFilingContextParser parser = new SecFilingContextParser(JsonMapper.builder().build());

    @Test
    void joinsColumnsAndBuildsFilingLink() {
        var filings = parser.parse(document("""
                {"filings":{"recent":{"accessionNumber":["0000000017-26-000001"],"form":["10-K"],
                  "filingDate":["2026-02-15"],"reportDate":["2025-12-31"],"primaryDocument":["annual.htm"]}}}
                """));
        var filing = filings.get("0000000017-26-000001");
        assertThat(filing.annual()).isTrue();
        assertThat(filing.reportDate()).isEqualTo(LocalDate.parse("2025-12-31"));
        assertThat(filing.filedAt()).isEqualTo(LocalDate.parse("2026-02-15"));
        assertThat(filing.source().toString())
                .isEqualTo("https://www.sec.gov/Archives/edgar/data/17/000000001726000001/annual.htm");
    }

    @Test
    void rejectsMisalignedColumns() {
        assertThatThrownBy(() -> parser.parse(document("""
                {"filings":{"recent":{"accessionNumber":["0000000017-26-000001"],"form":[],
                   "filingDate":["2026-02-15"],"reportDate":["2025-12-31"]}}}
                """))).isInstanceOf(SecDirectoryException.class).hasMessageContaining("filing metadata");
    }

    private static SecCompanyData document(String json) {
        return new SecCompanyData("0000000017", "Fictional Example Corporation",
                URI.create("https://example.org/submissions"), Instant.EPOCH, json);
    }
}
