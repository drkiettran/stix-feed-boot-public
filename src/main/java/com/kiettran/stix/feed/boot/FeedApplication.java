package com.kiettran.stix.feed.boot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Spring Boot entry point.
 *
 * Compare with the framework-free counterpart in stix-feed-raw, where Main
 * acts as the explicit composition root: every collaborator is constructed
 * by hand, every dependency is passed via constructor, and the full graph
 * is visible in one method. Here, that wiring is performed by Spring's
 * annotation processors at startup.
 *
 * <p>{@code @SpringBootApplication} enables component scanning,
 * autoconfiguration, and configuration support. {@code
 * @ConfigurationPropertiesScan} discovers {@code @ConfigurationProperties}
 * records (here, {@link com.kiettran.stix.feed.boot.config.AppProperties
 * AppProperties}) without requiring a separate {@code @EnableConfigurationProperties}
 * declaration.
 *
 * <p>The trade is that the dependency graph is now an emergent property of
 * the classpath rather than an explicit object diagram readable from one
 * file. The benefit is roughly 70 lines of construction code that no longer
 * has to be written or maintained.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FeedApplication {

    public static void main(String[] args) {
        SpringApplication.run(FeedApplication.class, args);
    }
}
