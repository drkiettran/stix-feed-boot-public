package com.kiettran.stix.feed.boot.error;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * One per-field issue, returned inside {@link ErrorResponse}'s {@code
 * details} array. Validation failures attach the offending field path
 * and a human-readable explanation.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorDetail(String field, String issue) {}
