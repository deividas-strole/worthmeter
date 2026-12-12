package com.worthmeter.backend.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
final class HealthController {
    @GetMapping("/api/v1/health")
    Health health() {
        return new Health("UP");
    }

    record Health(String status) {}
}
