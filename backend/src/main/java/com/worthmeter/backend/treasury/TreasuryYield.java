package com.worthmeter.backend.treasury;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;

public record TreasuryYield(String tenor, BigDecimal ratePercent, LocalDate observationDate,
                            Instant retrievedAt, URI source) {}
