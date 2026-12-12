package com.worthmeter.backend.financials;

import java.time.LocalDate;
import java.util.Optional;

@FunctionalInterface
public interface ValuationEvidenceSource {
    Optional<CompanyFinancials.VerifiedEvidence> find(String cik, String listing, LocalDate asOf);
}
