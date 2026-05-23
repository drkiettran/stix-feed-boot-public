package com.kiettran.stix.feed.boot.security;

import com.kiettran.stix.feed.boot.config.AppProperties;
import com.kiettran.stix.feed.boot.config.AppProperties.JwtProperties;
import com.kiettran.stix.feed.boot.config.AppProperties.KafkaProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TokenIssuerTest {

    @Test
    void issuedTokenContainsExpectedClaims() {
        String secret = "this-is-a-test-secret-32-bytes-or-more!";
        AppProperties props = new AppProperties(
            new JwtProperties(secret, 600, "test-issuer"),
            new KafkaProperties("test-topic")
        );
        TokenIssuer issuer = new TokenIssuer(props);
        String token = issuer.issue("analyst", List.of("analyst", "reader"));

        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        Claims claims = Jwts.parser().verifyWith(key).build()
            .parseSignedClaims(token).getPayload();

        assertEquals("analyst", claims.getSubject());
        assertEquals("test-issuer", claims.getIssuer());
        Object roles = claims.get("roles");
        assertEquals(List.of("analyst", "reader"), roles);
    }
}
