package com.kiettran.stix.feed.boot.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly-typed configuration bound from the {@code stix-feed.*} prefix in
 * {@code application.yml}.
 *
 * Spring Boot's relaxed binding maps environment variables into the same
 * tree: {@code JWT_SECRET} resolves to {@code stix-feed.jwt.secret},
 * {@code KAFKA_TOPIC} to {@code stix-feed.kafka.topic}, and so on. The
 * application can be deployed by setting environment variables alone, no
 * YAML edits required.
 *
 * <p>Records are immutable, type-safe, and serialize predictably. Compare
 * with the framework-free version's {@code AppConfig.fromEnvironment()},
 * which performs the same mapping by hand using {@code System.getenv} and
 * explicit type coercion. The framework absorbs roughly 40 lines of
 * env-loading code; the cost is that binding now happens through reflection
 * at startup rather than through a single readable method.
 */
@ConfigurationProperties(prefix = "stix-feed")
public record AppProperties(
    JwtProperties jwt,
    KafkaProperties kafka
) {

    public record JwtProperties(
        String secret,
        long ttlSeconds,
        String issuer
    ) {}

    public record KafkaProperties(
        String topic
    ) {}
}
