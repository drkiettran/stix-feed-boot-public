package com.kiettran.stix.feed.boot.security;

import com.kiettran.stix.feed.boot.config.AppProperties;
import io.jsonwebtoken.Jwts;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Mints HS256 JWTs used by the {@code POST /api/v1/auth/token} endpoint.
 *
 * <p>Spring Security's resource-server support handles token
 * <i>verification</i> declaratively (see {@link
 * com.kiettran.stix.feed.boot.config.SecurityConfig SecurityConfig}), but
 * not <i>issuance</i> — that's a deliberate scope choice in
 * resource-server design. Tokens have to come from somewhere, so this
 * class wraps {@code jjwt} to produce them.
 *
 * <p>The implementation is nearly identical to the framework-free
 * counterpart's issuer. The interesting asymmetry between the two
 * variants is on the verification side, not here: framework-free uses
 * about 80 lines for the verifier and filter together; this variant uses
 * zero lines, replacing them with the {@code JwtDecoder} bean
 * declaration.
 *
 * <p>The 32-byte minimum check on the secret guards against accidental
 * use of a too-short development secret in HS256 mode (RFC 7518 §3.2
 * requires the key be at least as long as the hash output).
 */
@Component
public class TokenIssuer {

    private final SecretKey key;
    private final Duration ttl;
    private final String issuer;

    public TokenIssuer(AppProperties props) {
        byte[] keyBytes = props.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                "JWT_SECRET must be at least 32 bytes for HS256 (got " + keyBytes.length + ")");
        }
        this.key = new SecretKeySpec(keyBytes, "HmacSHA256");
        this.ttl = Duration.ofSeconds(props.jwt().ttlSeconds());
        this.issuer = props.jwt().issuer();
    }

    public String issue(String subject, List<String> roles) {
        Instant now = Instant.now();
        Instant exp = now.plus(ttl);
        return Jwts.builder()
            .subject(subject)
            .issuer(issuer)
            .issuedAt(Date.from(now))
            .expiration(Date.from(exp))
            .claims(Map.of("roles", roles))
            .signWith(key, Jwts.SIG.HS256)
            .compact();
    }

    public long ttlSeconds() { return ttl.toSeconds(); }
}
