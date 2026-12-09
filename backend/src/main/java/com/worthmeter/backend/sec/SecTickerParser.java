package com.worthmeter.backend.sec;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
final class SecTickerParser {
    private static final int MAX_ROWS = 50_000;
    private final ObjectMapper mapper;

    SecTickerParser(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    Set<SecTickerDirectory.Company> parse(String body) {
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JacksonException e) {
            throw new SecDirectoryException("SEC ticker directory is not valid JSON.");
        }
        if (root == null || !root.isObject() || root.isEmpty() || root.size() > MAX_ROWS) {
            throw new SecDirectoryException("SEC ticker directory has an invalid shape or size.");
        }

        Set<SecTickerDirectory.Company> companies = new HashSet<>();
        for (JsonNode row : root) {
            JsonNode ticker = row.path("ticker");
            JsonNode name = row.path("title");
            JsonNode cik = row.path("cik_str");
            if (!ticker.isString() || !name.isString() || !cik.isIntegralNumber()
                    || !cik.canConvertToLong() || cik.asLong() < 1 || cik.asLong() > 9_999_999_999L) {
                throw new SecDirectoryException("SEC ticker directory contains an invalid company entry.");
            }
            String symbol = ticker.asString().strip().toUpperCase(Locale.ROOT);
            String title = name.asString().strip();
            if (symbol.isEmpty() || title.isEmpty() || symbol.length() > 32 || title.length() > 512) {
                throw new SecDirectoryException("SEC ticker directory contains an invalid company name or ticker.");
            }
            companies.add(new SecTickerDirectory.Company(
                    symbol, title, String.format(Locale.ROOT, "%010d", cik.asLong())));
        }
        return Set.copyOf(companies);
    }
}
