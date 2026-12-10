package com.worthmeter.backend.sec;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

@Component
public final class SecFactExtractor {
    private final ObjectReader reader;

    SecFactExtractor(ObjectMapper mapper) {
        this.reader = mapper.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    public List<Observation> extract(SecCompanyData document, Collection<Concept> concepts) {
        JsonNode facts;
        try {
            JsonNode root = reader.readTree(document.json());
            facts = root == null ? null : root.path("facts");
        } catch (JacksonException e) {
            throw new SecDirectoryException("SEC Company Facts document is not valid JSON.", e);
        }
        if (facts == null || !facts.isObject()) {
            throw new SecDirectoryException("Expected an SEC Company Facts document.");
        }

        List<Observation> observations = new ArrayList<>();
        for (Concept concept : new LinkedHashSet<>(concepts)) {
            JsonNode tag = facts.path(concept.taxonomy()).path(concept.tag());
            if (tag.isMissingNode()) {
                continue;
            }
            JsonNode units = tag.path("units");
            if (!units.isObject()) {
                throw invalid(concept, "units");
            }
            for (var unit : units.properties()) {
                if (!unit.getValue().isArray()) {
                    throw invalid(concept, "unit observations");
                }
                for (JsonNode row : unit.getValue()) {
                    observations.add(observation(document, concept, unit.getKey(), row));
                }
            }
        }
        return List.copyOf(observations);
    }

    private static Observation observation(SecCompanyData document, Concept concept, String unit, JsonNode row) {
        if (!row.isObject()) {
            throw invalid(concept, "observation");
        }
        JsonNode amount = row.path("val");
        if (!amount.isNumber() && !amount.isNull() && !amount.isMissingNode()) {
            throw invalid(concept, "val");
        }
        BigDecimal value = amount.isNumber() ? amount.decimalValue() : null;
        LocalDate start = date(row, "start", concept);
        LocalDate end = date(row, "end", concept);
        if (end == null || (start != null && start.isAfter(end))) {
            throw invalid(concept, "reporting period");
        }
        return new Observation(document.cik(), concept, unit, value, start, end,
                text(row, "accn", concept), date(row, "filed", concept),
                text(row, "form", concept), fiscalYear(row, concept),
                text(row, "fp", concept), text(row, "frame", concept),
                document.source(), document.retrievedAt());
    }

    private static Integer fiscalYear(JsonNode row, Concept concept) {
        JsonNode value = row.path("fy");
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw invalid(concept, "fy");
        }
        return value.asInt();
    }

    private static LocalDate date(JsonNode row, String field, Concept concept) {
        String value = text(row, field, concept);
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw invalid(concept, field);
        }
    }

    private static String text(JsonNode row, String field, Concept concept) {
        JsonNode value = row.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (!value.isString() || value.asString().isBlank()) {
            throw invalid(concept, field);
        }
        return value.asString();
    }

    private static SecDirectoryException invalid(Concept concept, String field) {
        return new SecDirectoryException("Invalid SEC Company Facts " + field + " for "
                + concept.taxonomy() + ":" + concept.tag() + ".");
    }

    public record Concept(String taxonomy, String tag) {}

    public record Observation(String cik, Concept concept, String unit, BigDecimal value,
                              LocalDate start, LocalDate end, String accessionNumber, LocalDate filedAt,
                              String form, Integer fiscalYear, String fiscalPeriod, String frame,
                              URI source, Instant retrievedAt) {}
}
