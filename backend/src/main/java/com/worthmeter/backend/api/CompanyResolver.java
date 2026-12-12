package com.worthmeter.backend.api;

import java.time.Instant;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.worthmeter.backend.sec.SecTickerDirectory;
import com.worthmeter.backend.sec.SecTickerDirectory.Company;

@Component
final class CompanyResolver {
    private final SecTickerDirectory directory;

    CompanyResolver(SecTickerDirectory directory) {
        this.directory = directory;
    }

    CompanyResponses.Search search(String query, String rawLimit) {
        if (query == null || query.isBlank() || query.strip().length() > 100) {
            throw ApiRequestException.invalid("INVALID_QUERY", "Supply a search query of 1 to 100 characters.");
        }
        int limit = 20;
        if (rawLimit != null) {
            try {
                if (!rawLimit.matches("[0-9]+")) {
                    throw new NumberFormatException();
                }
                limit = Integer.parseInt(rawLimit);
            } catch (NumberFormatException e) {
                throw invalidLimit();
            }
            if (limit < 1 || limit > 50) {
                throw invalidLimit();
            }
        }
        var matches = directory.searchWithTimestamp(query, limit);
        return new CompanyResponses.Search(matches.companies().stream().map(CompanyResolver::identity).toList(),
                matches.retrievedAt(), false);
    }

    Selection resolve(String ticker, String cik) {
        String symbol = ticker.strip().toUpperCase(Locale.ROOT);
        if (!symbol.matches("[A-Z0-9][A-Z0-9.-]{0,31}")) {
            throw ApiRequestException.invalid("INVALID_TICKER", "Supply a valid ticker of 1 to 32 characters.");
        }
        if (cik != null && (!cik.matches("[0-9]{10}") || "0000000000".equals(cik))) {
            throw ApiRequestException.invalid("INVALID_CIK", "Supply a nonzero, ten-digit CIK.");
        }
        var matches = directory.findTickerWithTimestamp(symbol);
        var candidates = matches.companies().stream()
                .filter(company -> cik == null || cik.equals(company.cik()))
                .map(CompanyResolver::identity).distinct().toList();
        if (candidates.isEmpty()) {
            throw new ApiRequestException(HttpStatus.NOT_FOUND, "COMPANY_NOT_FOUND", "Company not found.", null);
        }
        if (candidates.stream().map(CompanyResponses.Identity::cik).distinct().count() > 1) {
            throw new ApiRequestException(HttpStatus.CONFLICT, "AMBIGUOUS_TICKER",
                    "Select the company by CIK and retry.", candidates);
        }
        return new Selection(candidates.getFirst(), matches.retrievedAt());
    }

    private static ApiRequestException invalidLimit() {
        return ApiRequestException.invalid("INVALID_LIMIT", "Supply an integer limit from 1 to 50.");
    }

    private static CompanyResponses.Identity identity(Company company) {
        return new CompanyResponses.Identity(company.ticker(), company.name(), company.cik());
    }

    record Selection(CompanyResponses.Identity identity, Instant directoryRetrievedAt) {}
}
