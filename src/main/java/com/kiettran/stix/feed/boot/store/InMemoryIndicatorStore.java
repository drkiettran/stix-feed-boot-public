package com.kiettran.stix.feed.boot.store;

import com.kiettran.stix.feed.boot.domain.Indicator;
import com.kiettran.stix.feed.boot.domain.PatternType;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Thread-safe in-memory store for indicators.
 *
 * The choice of an in-memory backing is deliberate and matches the
 * framework-free counterpart byte-for-byte at the data-structure level.
 * Production deployments would persist to PostgreSQL or Elasticsearch, but
 * the goal of running both implementations side by side is to compare how
 * each handles HTTP, validation, security, and messaging — not how each
 * integrates with a database. Holding the store layer constant removes
 * one variable from the comparison.
 *
 * <p>The only structural difference from the framework-free version is
 * {@code @Component}: that annotation makes this a singleton bean managed
 * by Spring, so the controllers and the publisher receive the same
 * instance via constructor injection without a manual wiring step.
 *
 * <p>{@link #putIfAbsent} returns false on duplicate id, which the
 * controllers translate into a 409 Conflict response. This single-writer-
 * wins semantic prevents accidental overwrite of an existing indicator.
 */
@Component
public class InMemoryIndicatorStore {

    private final ConcurrentMap<String, Indicator> byId = new ConcurrentHashMap<>();

    /** @return true if newly stored, false if id already existed (caller maps to 409). */
    public boolean putIfAbsent(Indicator indicator) {
        return byId.putIfAbsent(indicator.id(), indicator) == null;
    }

    public Optional<Indicator> findById(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    public int size() { return byId.size(); }

    public boolean isHealthy() { return true; }

    public QueryResult query(Query q) {
        List<Indicator> all = new ArrayList<>(byId.values());
        List<Indicator> filtered = all.stream()
            .filter(i -> q.patternType() == null || q.patternType() == i.patternType())
            .filter(i -> q.validFromAfter() == null
                         || (i.validFrom() != null && i.validFrom().isAfter(q.validFromAfter())))
            .filter(i -> q.confidenceGte() == null
                         || (i.confidence() != null && i.confidence() >= q.confidenceGte()))
            .filter(i -> q.labels().isEmpty()
                         || (i.labels() != null && !Collections.disjoint(i.labels(), q.labels())))
            .sorted(Comparator.comparing(Indicator::created, Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
        int total = filtered.size();
        int from  = Math.min(q.offset(), total);
        int to    = Math.min(from + q.limit(), total);
        return new QueryResult(total, q.limit(), q.offset(), filtered.subList(from, to));
    }

    public record Query(
        PatternType patternType,
        OffsetDateTime validFromAfter,
        Integer confidenceGte,
        List<String> labels,
        int limit,
        int offset
    ) {
        public Query {
            if (labels == null) labels = List.of();
            if (limit <= 0)   limit  = 50;
            if (limit > 200)  limit  = 200;
            if (offset < 0)   offset = 0;
        }
    }

    public record QueryResult(int total, int limit, int offset, List<Indicator> items) {}
}
