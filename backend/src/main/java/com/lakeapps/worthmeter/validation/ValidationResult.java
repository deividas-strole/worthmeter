package com.lakeapps.worthmeter.validation;

// "valid" keeps the existing API flag. The meter uses status to decide what to show.
public record ValidationResult(Status status, boolean valid, String reason) {

    public enum Status { VALID, WARNING, UNSUPPORTED }

    public ValidationResult {
        if (status == null || valid != (status != Status.UNSUPPORTED)) {
            throw new IllegalArgumentException("Inconsistent validation status");
        }
        if (status == Status.VALID && reason != null) {
            throw new IllegalArgumentException("VALID has no message");
        }
        if (status != Status.VALID && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A user-facing explanation is required");
        }
    }

    public static ValidationResult passed() {
        return new ValidationResult(Status.VALID, true, null);
    }

    public static ValidationResult warning(String reason) {
        return new ValidationResult(Status.WARNING, true, reason);
    }

    public static ValidationResult unsupported(String reason) {
        return new ValidationResult(Status.UNSUPPORTED, false, reason);
    }
}
