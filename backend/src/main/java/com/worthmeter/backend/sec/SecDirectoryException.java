package com.worthmeter.backend.sec;

import java.time.Instant;

public class SecDirectoryException extends RuntimeException {
    public enum Kind { INVALID_RESPONSE, UNAVAILABLE, CONFIGURATION }

    private final Kind kind;
    private final Instant retryNotBefore;

    public SecDirectoryException(String message) {
        this(message, null);
    }

    public SecDirectoryException(String message, Throwable cause) {
        this(message, cause, Kind.INVALID_RESPONSE, null);
    }

    private SecDirectoryException(String message, Throwable cause, Kind kind, Instant retryNotBefore) {
        super(message, cause);
        this.kind = kind;
        this.retryNotBefore = retryNotBefore;
    }

    static SecDirectoryException unavailable(String message, Instant retryNotBefore) {
        return new SecDirectoryException(message, null, Kind.UNAVAILABLE, retryNotBefore);
    }

    static SecDirectoryException transportFailure(String message, Throwable cause) {
        return new SecDirectoryException(message, cause, Kind.UNAVAILABLE, null);
    }

    static SecDirectoryException configuration(String message) {
        return new SecDirectoryException(message, null, Kind.CONFIGURATION, null);
    }

    public Kind kind() {
        return kind;
    }

    public Instant retryNotBefore() {
        return retryNotBefore;
    }

    Instant retryAfterCooldown(Instant cooldownEnd) {
        return retryNotBefore != null && retryNotBefore.isAfter(cooldownEnd) ? retryNotBefore : cooldownEnd;
    }

    SecDirectoryException withRetryDeadline(Instant deadline) {
        return kind == Kind.UNAVAILABLE
                ? new SecDirectoryException(getMessage(), this, kind, deadline) : this;
    }
}
