package com.kiettran.stix.feed.boot.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.kiettran.stix.feed.boot.validation.ValidIndicator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * STIX 2.1 Indicator (subset).
 *
 * Single-field validation rules are declared as
 * {@code jakarta.validation} annotations directly on the record components.
 * Cross-field rules — {@code modified ≥ created}, {@code valid_until >
 * valid_from} — live in the class-level {@link ValidIndicator} constraint
 * and its companion validator.
 *
 * <p>The framework-free counterpart pairs a plain {@code Indicator} record
 * with a hand-rolled {@code IndicatorValidator}, where every rule is one
 * explicit {@code if/add} line. The two approaches reach the same
 * validation outcome with the same per-field error structure, but the
 * declarative form here is roughly half the lines and Spring's {@code
 * @Valid} hook fires it automatically before any controller method body
 * runs.
 *
 * <p>The {@code @JsonInclude(NON_NULL)} setting drops optional fields like
 * {@code description} and {@code valid_until} from serialized output when
 * they're absent, keeping the wire payload compact without affecting the
 * input contract.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@ValidIndicator
public record Indicator(

    @JsonProperty("type")
    @Pattern(regexp = "^indicator$", message = "must equal \"indicator\"")
    String type,

    @JsonProperty("spec_version")
    @Pattern(regexp = "^2\\.1$", message = "must equal \"2.1\"")
    String specVersion,

    @JsonProperty("id")
    @Pattern(
        regexp = "^indicator--[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$",
        message = "must match indicator--<UUIDv4>"
    )
    String id,

    @JsonProperty("created")
    @NotNull(message = "is required (ISO 8601 UTC)")
    OffsetDateTime created,

    @JsonProperty("modified")
    @NotNull(message = "is required (ISO 8601 UTC)")
    OffsetDateTime modified,

    @JsonProperty("name")
    String name,

    @JsonProperty("description")
    String description,

    @JsonProperty("indicator_types")
    List<String> indicatorTypes,

    @JsonProperty("pattern")
    @NotBlank(message = "is required and must be non-empty")
    String pattern,

    @JsonProperty("pattern_type")
    @NotNull(message = "must be one of [stix, snort, yara, pcre]")
    PatternType patternType,

    @JsonProperty("pattern_version")
    String patternVersion,

    @JsonProperty("valid_from")
    @NotNull(message = "is required (ISO 8601 UTC)")
    OffsetDateTime validFrom,

    @JsonProperty("valid_until")
    OffsetDateTime validUntil,

    @JsonProperty("labels")
    List<String> labels,

    @JsonProperty("confidence")
    @Min(value = 0,   message = "must be between 0 and 100 inclusive")
    @Max(value = 100, message = "must be between 0 and 100 inclusive")
    Integer confidence
) {
    public static final String EXPECTED_TYPE = "indicator";
    public static final String EXPECTED_SPEC_VERSION = "2.1";
}
