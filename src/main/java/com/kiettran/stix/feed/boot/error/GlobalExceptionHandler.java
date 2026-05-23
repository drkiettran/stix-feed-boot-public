package com.kiettran.stix.feed.boot.error;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.kiettran.stix.feed.boot.kafka.IndicatorPublisher;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Centralized exception-to-{@link ErrorResponse} mapping for the whole
 * application.
 *
 * <p>The framework-free counterpart implements the same dispatch as a
 * filter ({@code ErrorFilter}) that wraps the chain in a try/catch and
 * maps {@code RuntimeException} subtypes to status codes. Spring MVC
 * provides a more granular alternative through
 * {@code @RestControllerAdvice}: each exception type gets its own
 * handler method, dispatch is type-based rather than positional in a
 * filter chain, and the resulting response shape is a typed
 * {@link ResponseEntity} rather than a manually-written JSON body.
 *
 * <p>Each handler below maps to one specific error category: validation,
 * malformed JSON, Kafka unavailability, conflict, not-found, bad request,
 * and a fallthrough for unexpected exceptions. The catch-all is logged
 * at {@code ERROR} level so the trace id can correlate the response a
 * client sees to the stack trace on the server.
 *
 * <p>{@code MethodArgumentNotValidException} (raised when {@code @Valid}
 * fails on a {@code @RequestBody} parameter) and
 * {@code ConstraintViolationException} (raised by
 * {@code @ConstraintValidator} on path/query parameters) both map to the
 * same {@code validation_failed} response shape, so callers see one
 * consistent error format regardless of which validation hook fired.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private String traceId() {
        String t = MDC.get("traceId");
        return (t == null) ? UUID.randomUUID().toString() : t;
    }

    /** {@code @Valid} or {@code @ConstraintValidator} failure on a {@code @RequestBody}. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleBodyValidation(MethodArgumentNotValidException ex) {
        List<ErrorDetail> details = new ArrayList<>();
        ex.getBindingResult().getFieldErrors().forEach(fe ->
            details.add(new ErrorDetail(fe.getField(), fe.getDefaultMessage())));
        ex.getBindingResult().getGlobalErrors().forEach(ge ->
            details.add(new ErrorDetail(ge.getObjectName(), ge.getDefaultMessage())));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse.of(ErrorType.VALIDATION_FAILED,
                "Indicator validation failed", details, traceId()));
    }

    /** Bean-level constraint violations on path or query parameters. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        List<ErrorDetail> details = new ArrayList<>();
        for (ConstraintViolation<?> cv : ex.getConstraintViolations()) {
            String path = cv.getPropertyPath() == null ? "" : cv.getPropertyPath().toString();
            details.add(new ErrorDetail(path, cv.getMessage()));
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse.of(ErrorType.VALIDATION_FAILED,
                "Validation failed", details, traceId()));
    }

    /**
     * Malformed JSON or unknown enum values during deserialization. The
     * underlying cause is unwrapped so the resulting message names the
     * specific input problem rather than the wrapping exception type.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        String message = "Malformed JSON";
        Throwable cause = ex.getMostSpecificCause();
        if (cause instanceof InvalidFormatException ife) {
            message = "Malformed JSON: " + ife.getOriginalMessage();
        } else if (cause != null) {
            message = "Malformed JSON: " + cause.getMessage();
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse.of(ErrorType.BAD_REQUEST, message, traceId()));
    }

    /**
     * Kafka publish failure from {@link IndicatorPublisher}. The 503
     * status with the {@code kafka_unavailable} code signals the failure
     * is downstream and that the client may safely retry — no local
     * state was written before the publish failed.
     */
    @ExceptionHandler(IndicatorPublisher.PublishException.class)
    public ResponseEntity<ErrorResponse> handlePublishFailure(IndicatorPublisher.PublishException ex) {
        log.warn("Publish failure: {}", ex.toString());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(ErrorResponse.of(ErrorType.KAFKA_UNAVAILABLE,
                "Failed to publish to Kafka", traceId()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(ErrorResponse.of(ErrorType.CONFLICT, ex.getMessage(), traceId()));
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(ErrorResponse.of(ErrorType.NOT_FOUND, ex.getMessage(), traceId()));
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(BadRequestException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse.of(ErrorType.BAD_REQUEST, ex.getMessage(), traceId()));
    }

    /**
     * Catch-all for unexpected exceptions. Always logged at ERROR level
     * with the full stack trace so the server log can be correlated to
     * the trace id the client sees.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleFallthrough(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ErrorResponse.of(ErrorType.INTERNAL_ERROR, "Unexpected error", traceId()));
    }

    public static class ConflictException extends RuntimeException {
        public ConflictException(String msg) { super(msg); }
    }
    public static class NotFoundException extends RuntimeException {
        public NotFoundException(String msg) { super(msg); }
    }
    public static class BadRequestException extends RuntimeException {
        public BadRequestException(String msg) { super(msg); }
    }
}
