package com.worthmeter.backend.sec;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public final class SecCompanyProfileParser {
    private final ObjectMapper mapper;

    SecCompanyProfileParser(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public Profile parse(SecCompanyData submissions) {
        try {
            JsonNode root = mapper.readTree(submissions.json());
            if (root == null || !root.isObject()) {
                throw new SecDirectoryException("Expected a Submissions profile object.");
            }
            return new Profile(text(root, "sic"), text(root, "sicDescription"));
        } catch (JacksonException e) {
            throw new SecDirectoryException("Invalid SEC profile response.", e);
        }
    }

    private static String text(JsonNode root, String field) {
        JsonNode value = root.path(field);
        return value.isString() && !value.asString().isBlank() ? value.asString().strip() : null;
    }

    public record Profile(String sic, String industry) {}
}
