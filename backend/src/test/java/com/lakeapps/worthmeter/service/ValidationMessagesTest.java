package com.lakeapps.worthmeter.service;

import com.lakeapps.worthmeter.service.SecCompanyFactsService.AnnualFreeCashFlow;
import com.lakeapps.worthmeter.service.SecCompanyFactsService.SharesOutstanding;
import com.lakeapps.worthmeter.service.SecTickerService.Company;
import com.lakeapps.worthmeter.validation.ValidationResult;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.lakeapps.worthmeter.validation.ValidationResult.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class ValidationMessagesTest {
    private final ValuationInputValidator validator = new ValuationInputValidator();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final JsonNode facts = mapper.readTree("{\"facts\":{\"us-gaap\":{}}}");
    private final Company alphabet = new Company(SecShareClasses.ALPHABET, "GOOGL", "Alphabet");

    private SharesOutstanding count(LocalDate date, boolean preferred) {
        return new SharesOutstanding(BigDecimal.TEN, date, date, "test", Map.of(), preferred);
    }

    @Test
    void passingChecksHaveNoMessage() {
        var result = validator.assessShares(new Company(320193, "AAPL", "Apple"),
                facts, count(LocalDate.now(), false));
        assertEquals(VALID, result.status());
        assertTrue(result.valid());
        assertNull(result.reason());
    }

    @Test
    void bothAlphabetTickersGetAnExplanationOfWhyTheEstimateMayBeHigh() {
        for (String ticker : List.of("GOOGL", "GOOG")) {
            var result = validator.assessShares(new Company(alphabet.cik(), ticker, "Alphabet"),
                    facts, count(LocalDate.now(), true));
            assertEquals(WARNING, result.status());
            assertTrue(result.valid());
            assertTrue(result.reason().contains("too high"));
            assertTrue(result.reason().contains("preferred"));
        }
    }

    @Test
    void staleSharesOrPossibleSplitBlockAnOtherwiseAllowedWarning() {
        var stale = validator.assessShares(alphabet, facts, count(LocalDate.now().minusMonths(7), true));
        assertEquals(UNSUPPORTED, stale.status());
        assertFalse(stale.valid());
        assertTrue(stale.reason().contains("six months"));

        var splitFacts = mapper.readTree("""
                {"facts":{"us-gaap":{"StockholdersEquityNoteStockSplitConversionRatio1":{
                  "units":{"pure":[{"end":"%s","filed":"%s","val":2,"accn":"test"}]}
                }}}}
                """.formatted(LocalDate.now(), LocalDate.now()));
        var split = validator.assessShares(alphabet, splitFacts, count(LocalDate.now(), true));
        assertEquals(UNSUPPORTED, split.status());
        assertTrue(split.reason().contains("stock split"));
    }

    @Test
    void preferredExceptionIsLimitedToReviewedAlphabetCommonStock() {
        var result = validator.assessShares(new Company(SecShareClasses.META, "META", "Meta"),
                facts, count(LocalDate.now(), true));
        assertEquals(UNSUPPORTED, result.status());
        assertFalse(result.valid());
        assertTrue(result.reason().contains("preferred"));
    }

    @Test
    void distinguishesMissingDataFromNegativeCashFlowAndBanking() {
        String missing = validator.validateCashFlowHistory(List.of()).orElseThrow();
        assertTrue(missing.contains("three consecutive years"));
        LocalDate end = LocalDate.now().minusMonths(2);
        var negative = new AnnualFreeCashFlow(end.minusYears(1).plusDays(1), end,
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.valueOf(-9), end, "test");
        String reason = validator.validateCashFlowHistory(
                List.of(negative, negative, negative)).orElseThrow();
        assertTrue(reason.contains("negative"));
        assertTrue(reason.contains(end.toString()));
        var bank = validator.validateCompanyProfile(mapper.readTree("{\"sic\":\"6021\"}"),
                new Company(19617, "JPM", "JPMorgan")).orElseThrow();
        assertTrue(bank.contains("Banks"));
    }

    @Test
    void warningsAndUnsupportedResultsRequireAnExplanation() {
        assertThrows(IllegalArgumentException.class, () -> ValidationResult.warning(" "));
        assertThrows(IllegalArgumentException.class, () -> ValidationResult.unsupported(null));
    }
}
