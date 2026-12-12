package com.worthmeter.backend.sec;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public final class SecFilingContextParser {
    private final ObjectMapper mapper;

    SecFilingContextParser(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public Map<String, Filing> parse(SecCompanyData document) {
        try {
            JsonNode recent = mapper.readTree(document.json()).path("filings").path("recent");
            JsonNode accessions = recent.path("accessionNumber");
            JsonNode forms = recent.path("form");
            JsonNode filed = recent.path("filingDate");
            JsonNode reports = recent.path("reportDate");
            JsonNode primary = recent.path("primaryDocument");
            if (!accessions.isArray() || !aligned(accessions, forms, filed, reports)
                    || (!primary.isMissingNode() && !aligned(accessions, primary))) {
                throw invalid();
            }
            Map<String, Filing> filings = new HashMap<>();
            for (int i = 0; i < accessions.size(); i++) {
                String accession = text(accessions.get(i));
                String form = text(forms.get(i));
                String report = text(reports.get(i));
                if (!accession.matches("[0-9]{10}-[0-9]{2}-[0-9]{6}") || form.isBlank()) {
                    throw invalid();
                }
                String filename = primary.isMissingNode() ? "" : text(primary.get(i));
                URI source = filename.matches("[A-Za-z0-9][A-Za-z0-9._-]*")
                        ? URI.create("https://www.sec.gov/Archives/edgar/data/" + Long.parseLong(document.cik())
                                + "/" + accession.replace("-", "") + "/" + filename)
                        : null;
                var filing = new Filing(accession, form, LocalDate.parse(text(filed.get(i))),
                        report.isEmpty() ? null : LocalDate.parse(report), source);
                Filing previous = filings.putIfAbsent(accession, filing);
                if (previous != null && !previous.equals(filing)) {
                    throw invalid();
                }
            }
            return Map.copyOf(filings);
        } catch (JacksonException | DateTimeParseException e) {
            throw new SecDirectoryException("Invalid SEC Submissions filing metadata.", e);
        }
    }

    private static boolean aligned(JsonNode accessions, JsonNode... columns) {
        for (JsonNode column : columns) {
            if (!column.isArray() || column.size() != accessions.size()) {
                return false;
            }
        }
        return true;
    }

    private static String text(JsonNode value) {
        if (!value.isString()) {
            throw invalid();
        }
        return value.asString();
    }

    private static SecDirectoryException invalid() {
        return new SecDirectoryException("Invalid SEC Submissions filing metadata.");
    }

    public record Filing(String accession, String form, LocalDate filedAt, LocalDate reportDate, URI source) {
        public boolean annual() {
            return form.equals("10-K") || form.equals("10-K/A");
        }

        public boolean transition() {
            return form.equals("10-KT") || form.equals("10-KT/A");
        }
    }
}
