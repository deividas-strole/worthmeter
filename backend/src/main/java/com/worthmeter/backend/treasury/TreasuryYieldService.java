package com.worthmeter.backend.treasury;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import org.springframework.stereotype.Service;

@Service
public class TreasuryYieldService {
    private static final ZoneId EASTERN = ZoneId.of("America/New_York");
    private static final Duration CACHE_TTL = Duration.ofHours(2);
    private static final Duration FAILURE_COOLDOWN = Duration.ofSeconds(60);

    private final TreasuryYieldClient client;
    private final TreasuryYieldParser parser;
    private final Clock clock;
    private TreasuryYield cached;
    private Instant expiresAt = Instant.MIN;
    private Instant retryAt = Instant.MIN;

    TreasuryYieldService(TreasuryYieldClient client, TreasuryYieldParser parser, Clock clock) {
        this.client = client;
        this.parser = parser;
        this.clock = clock;
    }

    public synchronized TreasuryYield latest() {
        Instant now = clock.instant();
        if (cached != null && now.isBefore(expiresAt)) {
            return cached;
        }
        if (now.isBefore(retryAt)) {
            throw new TreasuryYieldException("Treasury yield refresh is temporarily paused.", retryAt, null);
        }

        LocalDate today = now.atZone(EASTERN).toLocalDate();
        try {
            cached = fetch(today.getYear(), today)
                    .or(() -> fetch(today.getYear() - 1, today))
                    .orElseThrow(() -> new TreasuryYieldException("No published Treasury 10-year yield found."));
            expiresAt = cached.retrievedAt().plus(CACHE_TTL);
            retryAt = Instant.MIN;
            return cached;
        } catch (TreasuryYieldException e) {
            cached = null;
            Instant cooldown = clock.instant().plus(FAILURE_COOLDOWN);
            retryAt = e.retryNotBefore().isAfter(cooldown) ? e.retryNotBefore() : cooldown;
            throw e;
        }
    }

    private Optional<TreasuryYield> fetch(int year, LocalDate asOf) {
        var feed = client.fetch(year);
        return parser.latest(feed.xml(), year, asOf)
                .map(observation -> new TreasuryYield("10Y", observation.ratePercent(),
                        observation.date(), feed.retrievedAt(), feed.source()));
    }
}
