package com.worthmeter.backend.sec;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SecCompanyDataService {
    private static final int MAX_ENTRIES = 32;
    private static final int MAX_CACHED_CHARACTERS = 16_000_000;
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final Duration FAILURE_COOLDOWN = Duration.ofSeconds(30);
    private static final URI SEC_DATA = URI.create("https://data.sec.gov");

    private final SecHttpClient client;
    private final SecCompanyDataParser parser;
    private final Clock clock;
    private final String userAgent;
    private final LinkedHashMap<URI, CacheEntry> cache = new LinkedHashMap<>(16, 0.75f, true);

    SecCompanyDataService(SecHttpClient client, SecCompanyDataParser parser, Clock clock,
                          @Value("${worthmeter.sec.user-agent:}") String userAgent) {
        this.client = client;
        this.parser = parser;
        this.clock = clock;
        this.userAgent = userAgent.strip();
    }

    public SecCompanyData submissions(String cik) {
        return load(cik, "/submissions/CIK", "name", "filings");
    }

    public SecCompanyData companyFacts(String cik) {
        return load(cik, "/api/xbrl/companyfacts/CIK", "entityName", "facts");
    }

    private synchronized SecCompanyData load(String cik, String path, String nameField, String objectField) {
        if (cik == null || !cik.matches("[0-9]{10}") || cik.equals("0000000000")) {
            throw new IllegalArgumentException("Supply a nonzero, ten-digit SEC CIK.");
        }
        URI source = SEC_DATA.resolve(path + cik + ".json");
        CacheEntry entry = cache.get(source);
        if (entry != null && clock.instant().isBefore(entry.expiresAt())) {
            if (entry.data() == null) {
                throw SecDirectoryException.unavailable("SEC company data refresh is temporarily paused.", entry.expiresAt());
            }
            return entry.data();
        }

        try {
            String body = client.fetch(source, userAgent);
            if (body.length() > MAX_CACHED_CHARACTERS) {
                throw new SecDirectoryException("SEC company data exceeds the supported document size.");
            }
            SecCompanyData data = parser.parse(cik, source, clock.instant(), body, nameField, objectField);
            remember(source, new CacheEntry(data, data.retrievedAt().plus(CACHE_TTL)));
            return data;
        } catch (SecDirectoryException e) {
            Instant retryAt = e.retryAfterCooldown(clock.instant().plus(FAILURE_COOLDOWN));
            remember(source, new CacheEntry(null, retryAt));
            throw e.withRetryDeadline(retryAt);
        }
    }

    private void remember(URI source, CacheEntry entry) {
        cache.put(source, entry);
        long characters = cache.values().stream()
                .filter(value -> value.data() != null)
                .mapToLong(value -> value.data().json().length())
                .sum();
        while (cache.size() > MAX_ENTRIES || characters > MAX_CACHED_CHARACTERS) {
            CacheEntry removed = cache.pollFirstEntry().getValue();
            if (removed.data() != null) {
                characters -= removed.data().json().length();
            }
        }
    }

    private record CacheEntry(SecCompanyData data, Instant expiresAt) {}
}
