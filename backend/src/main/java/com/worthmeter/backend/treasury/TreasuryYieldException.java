package com.worthmeter.backend.treasury;

import java.time.Instant;

public final class TreasuryYieldException extends RuntimeException {
    private final Instant retryNotBefore;
    private final boolean invalidResponse;

    TreasuryYieldException(String message) {
        this(message, null);
    }

    TreasuryYieldException(String message, Throwable cause) {
        this(message, Instant.MIN, cause, true);
    }

    TreasuryYieldException(String message, Instant retryNotBefore, Throwable cause) {
        this(message, retryNotBefore, cause, false);
    }

    private TreasuryYieldException(String message, Instant retryNotBefore, Throwable cause, boolean invalidResponse) {
        super(message, cause);
        this.retryNotBefore = retryNotBefore;
        this.invalidResponse = invalidResponse;
    }

    public Instant retryNotBefore() {
        return retryNotBefore;
    }

    public boolean invalidResponse() {
        return invalidResponse;
    }
}
