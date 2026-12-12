package com.worthmeter.backend.api;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import com.worthmeter.backend.treasury.TreasuryYieldService;

@RestController
final class MarketController {
    private final TreasuryYieldService treasury;

    MarketController(TreasuryYieldService treasury) {
        this.treasury = treasury;
    }

    @GetMapping("/api/v1/market/risk-free-rate")
    Rate rate() {
        var yield = treasury.latest();
        return new Rate(yield.tenor(), CompanyFinancialsMapper.decimal(yield.ratePercent()), yield.observationDate(),
                yield.retrievedAt(), "US_TREASURY", yield.source(), false);
    }

    record Rate(String tenor, String ratePercent, LocalDate observationDate, Instant retrievedAt,
                String source, URI sourceUrl, boolean stale) {}
}
