package org.company.api.controllers;

import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {
    public record Health(String status, Instant timestamp, String version) {}
    @GetMapping("/health")
    Health health() { return new Health("healthy", Instant.now(), "1.0.0"); }
}
