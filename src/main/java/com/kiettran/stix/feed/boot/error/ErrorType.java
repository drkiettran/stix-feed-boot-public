package com.kiettran.stix.feed.boot.error;

/**
 * Closed enumeration of error categories the API can emit.
 *
 * Each entry pairs an HTTP status code with a stable string code that
 * appears in the {@code error} field of {@link ErrorResponse}. Clients
 * can dispatch on the string code rather than parsing the status, and
 * the status-to-code mapping is centralized here so it cannot drift
 * across endpoints.
 */
public enum ErrorType {
    BAD_REQUEST(400, "bad_request"),
    VALIDATION_FAILED(400, "validation_failed"),
    UNAUTHORIZED(401, "unauthorized"),
    FORBIDDEN(403, "forbidden"),
    NOT_FOUND(404, "not_found"),
    METHOD_NOT_ALLOWED(405, "method_not_allowed"),
    CONFLICT(409, "conflict"),
    INTERNAL_ERROR(500, "internal_error"),
    KAFKA_UNAVAILABLE(503, "kafka_unavailable");

    private final int status;
    private final String code;
    ErrorType(int status, String code) { this.status = status; this.code = code; }
    public int status() { return status; }
    public String code() { return code; }
}
