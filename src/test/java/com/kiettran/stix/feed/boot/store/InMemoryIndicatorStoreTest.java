package com.kiettran.stix.feed.boot.store;

import com.kiettran.stix.feed.boot.domain.Indicator;
import com.kiettran.stix.feed.boot.domain.PatternType;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryIndicatorStoreTest {

    private final InMemoryIndicatorStore store = new InMemoryIndicatorStore();

    private Indicator newIndicator(PatternType pt, int conf, List<String> labels) {
        OffsetDateTime t = OffsetDateTime.of(2026, 5, 5, 14, 0, 0, 0, ZoneOffset.UTC);
        return new Indicator(
            "indicator", "2.1", "indicator--" + UUID.randomUUID(),
            t, t, "test", null, List.of("malicious-activity"),
            "[ipv4-addr:value = '203.0.113.1']", pt, "2.1",
            t, t.plusDays(30), labels, conf
        );
    }

    @Test
    void putIfAbsentDetectsConflict() {
        Indicator i = newIndicator(PatternType.STIX, 80, List.of("phishing"));
        assertTrue(store.putIfAbsent(i));
        assertFalse(store.putIfAbsent(i));
        assertEquals(1, store.size());
    }

    @Test
    void queryFiltersByPatternType() {
        store.putIfAbsent(newIndicator(PatternType.STIX, 70, List.of("a")));
        store.putIfAbsent(newIndicator(PatternType.STIX, 80, List.of("b")));
        store.putIfAbsent(newIndicator(PatternType.YARA, 90, List.of("c")));
        InMemoryIndicatorStore.QueryResult r = store.query(
            new InMemoryIndicatorStore.Query(PatternType.STIX, null, null, List.of(), 50, 0));
        assertEquals(2, r.total());
    }

    @Test
    void queryHonorsPagination() {
        for (int i = 0; i < 7; i++) store.putIfAbsent(newIndicator(PatternType.STIX, 70, List.of()));
        InMemoryIndicatorStore.QueryResult p1 = store.query(
            new InMemoryIndicatorStore.Query(null, null, null, List.of(), 3, 0));
        assertEquals(7, p1.total());
        assertEquals(3, p1.items().size());
    }
}
