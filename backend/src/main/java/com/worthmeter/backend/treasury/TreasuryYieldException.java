package com.worthmeter.backend.treasury;

import java.time.Instant;

public final class TreasuryYieldException extends RuntimeException {
    private final Instant retryNotBefore;

    TreasuryYieldException(String message) {
        this(message, Instant.MIN, null);
    }

    TreasuryYieldException(String message, Throwable cause) {
        this(message, Instant.MIN, cause);
    }

    TreasuryYieldException(String message, Instant retryNotBefore, Throwable cause) {
        super(message, cause);
        this.retryNotBefore = retryNotBefore;
    }

    Instant retryNotBefore() {
        return retryNotBefore;
    }
}
