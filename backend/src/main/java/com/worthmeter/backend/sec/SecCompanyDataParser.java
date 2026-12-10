package com.worthmeter.backend.sec;

import java.net.URI;
import java.time.Instant;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
final class SecCompanyDataParser {
    private final ObjectMapper mapper;

    SecCompanyDataParser(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    SecCompanyData parse(String cik, URI source, Instant retrievedAt, String body,
                         String nameField, String objectField) {
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JacksonException e) {
            throw new SecDirectoryException("SEC company data is not valid JSON.");
        }
        if (root == null || !root.isObject()) {
            throw new SecDirectoryException("SEC company data has an invalid shape.");
        }
        JsonNode id = root.path("cik");
        String rawCik = id.isString() ? id.asString() : id.isIntegralNumber() ? id.toString() : "";
        JsonNode name = root.path(nameField);
        if (!rawCik.matches("[0-9]{1,10}") || !("0".repeat(10 - rawCik.length()) + rawCik).equals(cik)
                || !name.isString() || name.asString().isBlank() || !root.path(objectField).isObject()) {
            throw new SecDirectoryException("SEC company data does not match the requested CIK or expected structure.");
        }
        return new SecCompanyData(cik, name.asString(), source, retrievedAt, body);
    }
}
