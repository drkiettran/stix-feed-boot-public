package com.kiettran.stix.feed.boot.domain;

import java.util.Set;

/**
 * STIX 2.1 indicator-type open vocabulary.
 *
 * STIX vocabularies suffixed "-ov" are open: a value not present in this
 * set is still valid. Membership here is informational only, used by the
 * {@link #contains} helper for callers that want to flag non-standard
 * values. The validator deliberately does not reject unknown values to
 * preserve compatibility with extensions and vendor-specific types.
 */
public final class IndicatorTypeOV {
    public static final Set<String> VALUES = Set.of(
        "anomalous-activity", "anonymization", "benign", "compromised",
        "malicious-activity", "attribution", "unknown"
    );
    private IndicatorTypeOV() {}
    public static boolean contains(String v) { return VALUES.contains(v); }
}
