package com.worthmeter.backend.sec;

import java.net.URI;
import java.time.Instant;

/** SEC document and provenance retained for downstream filing and fact selection. */
public record SecCompanyData(String cik, String companyName, URI source, Instant retrievedAt, String json) {}
