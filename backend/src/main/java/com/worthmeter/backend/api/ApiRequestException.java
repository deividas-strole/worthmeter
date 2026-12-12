package com.worthmeter.backend.api;

import java.util.List;

import org.springframework.http.HttpStatus;

final class ApiRequestException extends RuntimeException {
    final HttpStatus status;
    final String code;
    final List<CompanyResponses.Identity> candidates;

    ApiRequestException(HttpStatus status, String code, String message, List<CompanyResponses.Identity> candidates) {
        super(message);
        this.status = status;
        this.code = code;
        this.candidates = candidates;
    }

    static ApiRequestException invalid(String code, String message) {
        return new ApiRequestException(HttpStatus.BAD_REQUEST, code, message, null);
    }
}
