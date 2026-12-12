package com.worthmeter.backend.sec;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SecTickerDirectory {
    static final URI SOURCE = URI.create("https://www.sec.gov/files/company_tickers.json");
    private static final Duration CACHE_TTL = Duration.ofHours(24);
    private static final Duration FAILURE_COOLDOWN = Duration.ofSeconds(30);
    private static final Comparator<Company> COMPANY_ORDER = Comparator.comparing(Company::ticker)
            .thenComparing(Company::name)
            .thenComparing(Company::cik);

    private final SecHttpClient client;
    private final SecTickerParser parser;
    private final Clock clock;
    private final String userAgent;

    private Snapshot snapshot;
    private Instant expiresAt = Instant.MIN;
    private Instant retryAt = Instant.MIN;

    SecTickerDirectory(SecHttpClient client, SecTickerParser parser, Clock clock,
                       @Value("${worthmeter.sec.user-agent:}") String userAgent) {
        this.client = client;
        this.parser = parser;
        this.clock = clock;
        this.userAgent = userAgent.strip();
    }

    public List<Company> search(String query, int limit) {
        return searchWithTimestamp(query, limit).companies();
    }

    public Matches searchWithTimestamp(String query, int limit) {
        if (query == null || query.isBlank() || query.strip().length() > 100 || limit < 1 || limit > 50) {
            throw new IllegalArgumentException("Supply a search query up to 100 characters and a limit from 1 to 50.");
        }
        String normalized = query.strip().toUpperCase(Locale.ROOT);
        Snapshot current = directory();
        var matches = current.companies().stream()
                .map(company -> new Match(company, rank(company, normalized)))
                .filter(match -> match.rank() < 4)
                .sorted(Comparator.comparingInt(Match::rank).thenComparing(Match::company, COMPANY_ORDER))
                .limit(limit)
                .map(Match::company)
                .toList();
        return new Matches(matches, current.retrievedAt());
    }

    // Return every exact match so callers can resolve ambiguity explicitly.
    public List<Company> findTicker(String ticker) {
        return findTickerWithTimestamp(ticker).companies();
    }

    public Matches findTickerWithTimestamp(String ticker) {
        if (ticker == null || ticker.isBlank() || ticker.strip().length() > 32) {
            throw new IllegalArgumentException("Supply a ticker up to 32 characters.");
        }
        String symbol = ticker.strip().toUpperCase(Locale.ROOT);
        Snapshot current = directory();
        var matches = current.companies().stream()
                .filter(company -> company.ticker().equals(symbol))
                .sorted(COMPANY_ORDER)
                .toList();
        return new Matches(matches, current.retrievedAt());
    }

    private synchronized Snapshot directory() {
        Instant now = clock.instant();
        if (now.isBefore(expiresAt)) {
            return snapshot;
        }
        if (now.isBefore(retryAt)) {
            throw SecDirectoryException.unavailable("SEC ticker directory refresh is temporarily paused.", retryAt);
        }
        try {
            String body = client.fetch(SOURCE, userAgent);
            Instant retrievedAt = clock.instant();
            snapshot = new Snapshot(parser.parse(body), retrievedAt);
            expiresAt = clock.instant().plus(CACHE_TTL);
            return snapshot;
        } catch (SecDirectoryException e) {
            retryAt = e.retryAfterCooldown(clock.instant().plus(FAILURE_COOLDOWN));
            throw e.withRetryDeadline(retryAt);
        }
    }

    private static int rank(Company company, String query) {
        if (company.ticker().equals(query)) {
            return 0;
        }
        if (company.ticker().startsWith(query)) {
            return 1;
        }
        String name = company.name().toUpperCase(Locale.ROOT);
        if (name.startsWith(query)) {
            return 2;
        }
        return name.contains(query) ? 3 : 4;
    }

    public record Company(String ticker, String name, String cik) {}
    public record Matches(List<Company> companies, Instant retrievedAt) {}
    private record Snapshot(Set<Company> companies, Instant retrievedAt) {}
    private record Match(Company company, int rank) {}
}
