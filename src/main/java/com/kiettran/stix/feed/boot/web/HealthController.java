package com.kiettran.stix.feed.boot.web;

import com.kiettran.stix.feed.boot.kafka.IndicatorPublisher;
import com.kiettran.stix.feed.boot.store.InMemoryIndicatorStore;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Liveness and readiness endpoints, kept on the same paths
 * ({@code /health}, {@code /ready}) as the framework-free variant so the
 * smoke tests and any external monitoring work identically against
 * either implementation.
 *
 * <p>Spring Boot Actuator already provides {@code /actuator/health} and
 * {@code /actuator/info} with richer functionality. They're left enabled
 * (declared {@code permitAll()} in {@code SecurityConfig}) as a bonus
 * for orchestration platforms that expect Actuator paths, while the
 * thin {@code /health} and {@code /ready} aliases here preserve wire
 * compatibility with the framework-free variant.
 *
 * <p>{@code /health} is purely a liveness check — does the application
 * process exist and respond. {@code /ready} additionally probes the
 * Kafka publisher and the indicator store, returning 503 if either is
 * unhealthy. This split matters under orchestration: liveness failures
 * trigger restarts, readiness failures only remove the instance from
 * load balancing.
 */
@RestController
@Tag(name = "health", description = "Liveness and readiness probes")
public class HealthController {

    private final IndicatorPublisher publisher;
    private final InMemoryIndicatorStore store;

    public HealthController(IndicatorPublisher publisher, InMemoryIndicatorStore store) {
        this.publisher = publisher;
        this.store = store;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }

    @GetMapping("/ready")
    public ResponseEntity<Map<String, Object>> ready() {
        Map<String, String> checks = new LinkedHashMap<>();
        checks.put("kafka", publisher.isHealthy() ? "UP" : "DOWN");
        checks.put("store", store.isHealthy() ? "UP" : "DOWN");
        boolean ready = checks.values().stream().allMatch("UP"::equals);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", ready ? "READY" : "NOT_READY");
        body.put("checks", checks);
        return ready ? ResponseEntity.ok(body) : ResponseEntity.status(503).body(body);
    }
}
