package com.kiettran.stix.feed.boot.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Closed enumeration of STIX 2.1 pattern languages.
 *
 * Unlike open vocabularies, {@code pattern_type} is closed: an unknown
 * value is rejected at deserialization time with {@link
 * IllegalArgumentException}, which the global exception handler maps to a
 * 400 response. The {@code @JsonValue} / {@code @JsonCreator} pair makes
 * Jackson serialize the lowercase wire form (e.g. {@code "stix"}) while
 * the Java enum name stays upper-case.
 */
public enum PatternType {
    STIX("stix"),
    SNORT("snort"),
    YARA("yara"),
    PCRE("pcre");

    private final String value;
    PatternType(String value) { this.value = value; }

    @JsonValue public String value() { return value; }

    @JsonCreator
    public static PatternType from(String s) {
        if (s == null) return null;
        for (PatternType p : values()) {
            if (p.value.equalsIgnoreCase(s)) return p;
        }
        throw new IllegalArgumentException("Unknown pattern_type: " + s);
    }
}
