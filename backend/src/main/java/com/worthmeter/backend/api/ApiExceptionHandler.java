package com.worthmeter.backend.api;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.worthmeter.backend.sec.SecDirectoryException;
import com.worthmeter.backend.treasury.TreasuryYieldException;

@RestControllerAdvice(basePackageClasses = CompanyController.class)
final class ApiExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private final Clock clock;

    ApiExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(ApiRequestException.class)
    ResponseEntity<ErrorResponse> request(ApiRequestException error) {
        return response(error.status, error.code, error.getMessage(), null,
                error.candidates == null ? null : new Details(error.candidates), requestId());
    }

    @ExceptionHandler(SecDirectoryException.class)
    ResponseEntity<ErrorResponse> sec(SecDirectoryException error) {
        return switch (error.kind()) {
            case INVALID_RESPONSE -> invalidUpstream();
            case UNAVAILABLE -> unavailable(error.retryNotBefore());
            case CONFIGURATION -> unexpected(error);
        };
    }

    @ExceptionHandler(TreasuryYieldException.class)
    ResponseEntity<ErrorResponse> treasury(TreasuryYieldException error) {
        return error.invalidResponse() ? invalidUpstream() : unavailable(error.retryNotBefore());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception error) {
        String id = requestId();
        LOGGER.error("API request {} failed ({})", id, error.getClass().getSimpleName());
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                "An unexpected error occurred.", null, null, id);
    }

    private ResponseEntity<ErrorResponse> invalidUpstream() {
        return response(HttpStatus.BAD_GATEWAY, "UPSTREAM_INVALID_RESPONSE",
                "The upstream source returned unusable data.", null, null, requestId());
    }

    private ResponseEntity<ErrorResponse> unavailable(Instant retryAt) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, "UPSTREAM_UNAVAILABLE",
                "Financial data is temporarily unavailable.", retryAt, null, requestId());
    }

    private ResponseEntity<ErrorResponse> response(HttpStatus status, String code, String message, Instant retryAt,
                                                    Details details, String id) {
        var builder = ResponseEntity.status(status);
        Instant now = clock.instant();
        if (retryAt != null && retryAt.isAfter(now) && !Instant.MAX.equals(retryAt)) {
            Duration delay = Duration.between(now, retryAt);
            long seconds = delay.getSeconds() + (delay.getNano() > 0 ? 1 : 0);
            builder.header(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
        }
        return builder.body(new ErrorResponse(code, message, id, details));
    }

    private static String requestId() {
        return UUID.randomUUID().toString();
    }

    record ErrorResponse(String code, String message, String requestId,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Details details) {}
    record Details(List<CompanyResponses.Identity> candidates) {}
}
