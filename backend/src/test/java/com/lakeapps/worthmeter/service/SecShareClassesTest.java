package com.lakeapps.worthmeter.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class SecShareClassesTest {
    // Small offline fixtures based on the SEC cover pages, not a live feed.
    // Meta 0001628280-26-066773 and Alphabet 0001652044-26-000084.
    private static final LocalDate END = LocalDate.parse("2026-09-30");
    private static final LocalDate FILED = LocalDate.parse("2026-10-22");

    private String instance(String contents) {
        return """
                <xbrl xmlns="http://www.xbrl.org/2003/instance"
                    xmlns:xbrli="http://www.xbrl.org/2003/instance"
                    xmlns:dei="http://xbrl.sec.gov/dei/2026"
                    xmlns:xbrldi="http://xbrl.org/2006/xbrldi"
                    xmlns:us-gaap="http://fasb.org/us-gaap/2026"
                    xmlns:goog="http://abc.xyz/20260930">
                  <unit id="shares"><measure>xbrli:shares</measure></unit>
                  %s
                </xbrl>
                """.formatted(contents);
    }

    private String row(String id, String member, String date, int cik, long shares) {
        return """
                <context id="%s"><entity>
                  <identifier scheme="http://www.sec.gov/CIK">%010d</identifier>
                  <segment><xbrldi:explicitMember dimension="us-gaap:StatementClassOfStockAxis">
                    %s
                  </xbrldi:explicitMember></segment>
                </entity><period><instant>%s</instant></period></context>
                <dei:EntityCommonStockSharesOutstanding contextRef="%s" unitRef="shares">%d</dei:EntityCommonStockSharesOutstanding>
                """.formatted(id, cik, member, date, id, shares);
    }

    private final String a = row("a", "us-gaap:CommonClassAMember", "2026-10-16",
            SecShareClasses.META, 2214472367L);
    private final String b = row("b", "us-gaap:CommonClassBMember", "2026-10-16",
            SecShareClasses.META, 341768886L);

    @Test
    void metaCountsEachClassOnce() throws Exception {
        var result = SecShareClasses.read(instance(a + b + b.replace("\"b\"", "\"b2\"")),
                SecShareClasses.META, END, FILED).orElseThrow();
        assertEquals(new BigDecimal("2556241253"), result.total());
        assertEquals(LocalDate.parse("2026-10-16"), result.date());
        assertFalse(result.preferredDetected());
    }

    @Test
    void alphabetCountsAllThreeClassesAndFlagsPreferred() throws Exception {
        int cik = SecShareClasses.ALPHABET;
        String date = "2026-10-21";
        String xml = instance(row("a", "us-gaap:CommonClassAMember", date, cik, 5888000000L)
                + row("b", "us-gaap:CommonClassBMember", date, cik, 827000000L)
                + row("c", "goog:CapitalClassCMember", date, cik, 5579000000L)
                + "<dei:TradingSymbol>GOOGM</dei:TradingSymbol>");
        var result = SecShareClasses.read(xml, cik, END, LocalDate.parse("2026-10-29")).orElseThrow();
        assertEquals(new BigDecimal("12294000000"), result.total());
        assertTrue(result.preferredDetected());
        assertTrue(SecShareClasses.supports(cik, "GOOG"));
        assertTrue(SecShareClasses.supports(cik, "GOOGL"));
        assertFalse(SecShareClasses.supports(cik, "GOOGM"));
    }

    @Test
    void rejectsIncompleteConflictingOrMismatchedData() throws Exception {
        for (String invalid : new String[] {
                a, b, a + b.replace("2026-10-16", "2026-10-15"),
                a + b.replace("0001326801", "0001652044"),
                a + b.replace("CommonClassBMember", "CommonClassDMember"),
                a + b.replace("341768886", "0"),
                a + b.replace("341768886", "1.5"),
                a + b.replace("unitRef=\"shares\"", "unitRef=\"USD\""),
                a + b + b.replace("\"b\"", "\"b2\"").replace("341768886", "341768885")
        }) {
            assertTrue(SecShareClasses.read(instance(invalid), SecShareClasses.META, END, FILED).isEmpty());
        }
    }
}
