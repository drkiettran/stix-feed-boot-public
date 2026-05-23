package com.kiettran.stix.feed.boot.web;

import com.kiettran.stix.feed.boot.error.ErrorResponse;
import com.kiettran.stix.feed.boot.error.ErrorType;
import com.kiettran.stix.feed.boot.security.TokenIssuer;
import com.kiettran.stix.feed.boot.security.UserStore;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Token issuance endpoint.
 *
 * <p>Resource-server provides JWT verification declaratively (configured
 * in {@link com.kiettran.stix.feed.boot.config.SecurityConfig
 * SecurityConfig}) but does not mint tokens — that's a deliberate
 * separation in OAuth2 terminology, since in production deployments the
 * authorization server and resource server are usually different
 * processes. This controller fills the issuance role so the smoke tests
 * and Swagger UI have a working credential exchange.
 *
 * <p>The endpoint is registered as {@code permitAll()} in {@code
 * SecurityConfig}: clients without a token must be able to reach it,
 * since obtaining a token is precisely what they're calling it for.
 *
 * <p>The credential check delegates to {@link UserStore#authenticate},
 * which uses bcrypt with constant-time comparison internally. On
 * success, {@link TokenIssuer#issue} produces an HS256 JWT with subject,
 * issuer, issued-at, expiration, and a {@code roles} claim that
 * {@code SecurityConfig}'s {@code JwtAuthenticationConverter} translates
 * into Spring authorities.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "auth", description = "Token issuance")
public class AuthController {

    public record TokenRequest(@NotBlank String username, @NotBlank String password) {}

    private final UserStore users;
    private final TokenIssuer issuer;

    public AuthController(UserStore users, TokenIssuer issuer) {
        this.users = users;
        this.issuer = issuer;
    }

    @PostMapping("/token")
    @Operation(summary = "Exchange username and password for a JWT")
    public ResponseEntity<?> token(@RequestBody(required = false) TokenRequest req) {
        if (req == null || req.username() == null || req.password() == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(ErrorType.BAD_REQUEST,
                    "username and password are required", traceId()));
        }
        Optional<UserStore.User> u = users.authenticate(req.username(), req.password());
        if (u.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(ErrorType.UNAUTHORIZED,
                    "Invalid credentials", traceId()));
        }
        String token = issuer.issue(u.get().username(), u.get().roles());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("access_token", token);
        body.put("token_type", "Bearer");
        body.put("expires_in", issuer.ttlSeconds());
        return ResponseEntity.ok(body);
    }

    private String traceId() {
        String t = MDC.get(TraceIdFilter.TRACE_MDC_KEY);
        return (t == null) ? UUID.randomUUID().toString() : t;
    }
}
