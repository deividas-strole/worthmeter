package com.worthmeter.backend.sec;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

@Component
final class SecRequestLimiter {
    // One request start per 200 ms across this application's SEC client.
    private static final Duration MIN_INTERVAL = Duration.ofMillis(200);
    private long lastRequest = System.nanoTime() - MIN_INTERVAL.toNanos();
    private Instant pausedUntil = Instant.MIN;
    private final Clock clock;

    SecRequestLimiter(Clock clock) {
        this.clock = clock;
    }

    synchronized void acquire() throws InterruptedException {
        if (clock.instant().isBefore(pausedUntil)) {
            throw SecDirectoryException.unavailable("SEC requests are temporarily paused.", pausedUntil);
        }
        long waitNanos = MIN_INTERVAL.toNanos() - (System.nanoTime() - lastRequest);
        if (waitNanos > 0) {
            Thread.sleep(Duration.ofNanos(waitNanos));
        }
        lastRequest = System.nanoTime();
    }

    synchronized void pauseUntil(Instant deadline) {
        if (deadline.isAfter(pausedUntil)) {
            pausedUntil = deadline;
        }
    }
}
