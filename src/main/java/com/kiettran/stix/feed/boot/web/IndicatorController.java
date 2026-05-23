package com.kiettran.stix.feed.boot.web;

import com.kiettran.stix.feed.boot.domain.Indicator;
import com.kiettran.stix.feed.boot.domain.PatternType;
import com.kiettran.stix.feed.boot.error.ErrorDetail;
import com.kiettran.stix.feed.boot.error.GlobalExceptionHandler.BadRequestException;
import com.kiettran.stix.feed.boot.error.GlobalExceptionHandler.ConflictException;
import com.kiettran.stix.feed.boot.error.GlobalExceptionHandler.NotFoundException;
import com.kiettran.stix.feed.boot.kafka.IndicatorPublisher;
import com.kiettran.stix.feed.boot.store.InMemoryIndicatorStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * STIX indicator endpoints: submit (single + batch), retrieve by id, query
 * with filters.
 *
 * <p>The framework-free counterpart splits the same four endpoints across
 * four handler classes (~400 lines total) plus explicit registration in
 * {@code Main.java}. Here, all four endpoints live in a single controller
 * and Spring discovers them through {@code @RestController}, dispatches
 * by method + path through {@code @PostMapping} / {@code @GetMapping}
 * annotations, and never requires a registration step.
 *
 * <p>Authorization (analyst role for {@code POST}, any authenticated
 * user for {@code GET}) lives in {@link
 * com.kiettran.stix.feed.boot.config.SecurityConfig SecurityConfig}'s
 * path matchers — not in any per-method check here. Validation runs
 * before the method body via {@code @Valid}, with the resulting {@code
 * MethodArgumentNotValidException} caught by {@link
 * com.kiettran.stix.feed.boot.error.GlobalExceptionHandler
 * GlobalExceptionHandler}. By the time {@code submit} executes, the
 * indicator has already been validated and the principal already has the
 * required role.
 *
 * <p>Two design choices preserved from the framework-free variant:
 *
 * <ul>
 *   <li><b>Publish-then-persist.</b> The Kafka publish runs before the
 *       store insert. Reverse the order and a successful insert with a
 *       failed publish would leave the indicator queryable locally but
 *       never reach downstream consumers. With this ordering, a Kafka
 *       outage produces a 503 and no local state change — clients can
 *       retry safely.</li>
 *   <li><b>Batch returns 207 on partial success.</b> A batch with mixed
 *       outcomes returns Multi-Status with per-item results so the
 *       client can tell which indicators were accepted, which conflicted,
 *       and which failed to publish.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/v1/indicators")
@Tag(name = "indicators", description = "STIX 2.1 indicator CRUD and query")
@SecurityRequirement(name = "bearerAuth")
@Validated
public class IndicatorController {

    private final IndicatorPublisher publisher;
    private final InMemoryIndicatorStore store;

    public IndicatorController(IndicatorPublisher publisher, InMemoryIndicatorStore store) {
        this.publisher = publisher;
        this.store = store;
    }

    @PostMapping
    @Operation(summary = "Submit a single STIX 2.1 indicator")
    public ResponseEntity<Indicator> submit(@RequestBody @Valid Indicator indicator) {
        publisher.publish(indicator, traceId());
        if (!store.putIfAbsent(indicator)) {
            throw new ConflictException("Indicator with this id already exists");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(indicator);
    }

    @PostMapping("/batch")
    @Operation(summary = "Submit up to 100 indicators in one request")
    public ResponseEntity<Map<String, Object>> submitBatch(@RequestBody @Valid List<Indicator> batch) {
        if (batch == null || batch.isEmpty()) {
            throw new BadRequestException("Empty batch");
        }
        if (batch.size() > 100) {
            throw new BadRequestException("Batch exceeds max size 100");
        }

        List<Map<String, Object>> items = new ArrayList<>(batch.size());
        int accepted = 0;
        int rejected = 0;
        for (int idx = 0; idx < batch.size(); idx++) {
            Indicator i = batch.get(idx);
            try {
                publisher.publish(i, traceId());
                if (!store.putIfAbsent(i)) {
                    items.add(itemResult(idx, i.id(), 409, "conflict", null));
                    rejected++;
                    continue;
                }
                items.add(itemResult(idx, i.id(), 201, null, null));
                accepted++;
            } catch (IndicatorPublisher.PublishException pe) {
                items.add(itemResult(idx, i.id(), 503, "kafka_unavailable", null));
                rejected++;
            }
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("total", batch.size());
        body.put("accepted", accepted);
        body.put("rejected", rejected);
        body.put("items", items);

        // Status mapping: 201 if everything succeeded, 400 if everything
        // failed, 207 Multi-Status for partial success.
        int status = (rejected == 0) ? 201 : (accepted == 0 ? 400 : 207);
        return ResponseEntity.status(status).body(body);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one indicator by id")
    public Indicator getById(@PathVariable String id) {
        if (!id.startsWith("indicator--")) {
            throw new BadRequestException("id must start with indicator--");
        }
        return store.findById(id)
            .orElseThrow(() -> new NotFoundException("Indicator not found"));
    }

    @GetMapping
    @Operation(summary = "Query indicators with filters")
    public InMemoryIndicatorStore.QueryResult query(
        @RequestParam(name = "pattern_type",     required = false) String patternTypeRaw,
        @RequestParam(name = "valid_from_after", required = false) String validFromAfterRaw,
        @RequestParam(name = "confidence_gte",   required = false) Integer confidenceGte,
        @RequestParam(name = "label",            required = false) List<String> labels,
        @RequestParam(name = "limit",            required = false, defaultValue = "50")  int limit,
        @RequestParam(name = "offset",           required = false, defaultValue = "0")   int offset
    ) {
        PatternType pt = parsePatternType(patternTypeRaw);
        OffsetDateTime vfa = parseInstant(validFromAfterRaw);
        if (confidenceGte != null && (confidenceGte < 0 || confidenceGte > 100)) {
            throw new BadRequestException("confidence_gte must be between 0 and 100");
        }
        return store.query(new InMemoryIndicatorStore.Query(
            pt, vfa, confidenceGte,
            labels == null ? List.of() : labels,
            limit, offset));
    }

    private static PatternType parsePatternType(String s) {
        if (s == null || s.isBlank()) return null;
        try { return PatternType.from(s); }
        catch (IllegalArgumentException e) {
            throw new BadRequestException("pattern_type must be one of [stix, snort, yara, pcre]");
        }
    }

    private static OffsetDateTime parseInstant(String s) {
        if (s == null || s.isBlank()) return null;
        try { return OffsetDateTime.parse(s); }
        catch (DateTimeParseException e) {
            throw new BadRequestException("valid_from_after must be ISO 8601");
        }
    }

    private static Map<String, Object> itemResult(int index, String id, int status,
                                                   String error, List<ErrorDetail> details) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("index", index);
        r.put("id", id);
        r.put("status", status);
        if (error != null) r.put("error", error);
        if (details != null && !details.isEmpty()) r.put("details", details);
        return r;
    }

    private String traceId() {
        String t = MDC.get(TraceIdFilter.TRACE_MDC_KEY);
        return (t == null) ? UUID.randomUUID().toString() : t;
    }
}
