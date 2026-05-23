package com.kiettran.stix.feed.boot.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kiettran.stix.feed.boot.error.ErrorResponse;
import com.kiettran.stix.feed.boot.error.ErrorType;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Replaces the framework-free variant's {@code JwtFilter} +
 * {@code JwtTokenVerifier} pair with declarative configuration.
 *
 * <p>The most striking property of this class is what's <i>not</i> here:
 * zero lines of token-parsing code. Spring Security's resource-server
 * support, given a {@link JwtDecoder} bean, handles header extraction,
 * signature verification, expiry checking, and population of the
 * {@code SecurityContext} for every request. The application contributes
 * three things:
 *
 * <ol>
 *   <li>A {@code JwtDecoder} bean that knows the shared HS256 secret.</li>
 *   <li>A {@code JwtAuthenticationConverter} that translates the {@code
 *       roles} claim from the JWT body into Spring Security
 *       {@code GrantedAuthority} values (with the conventional {@code
 *       ROLE_} prefix that {@code .hasRole()} expects).</li>
 *   <li>An {@code HttpSecurity} chain that names which paths require which
 *       authority, and custom auth/access-denied handlers that emit the
 *       same JSON {@link ErrorResponse} shape as every other error in the
 *       service.</li>
 * </ol>
 *
 * <p>The path matchers below split the API into three tiers: fully public
 * (health, docs, token issuance), reads (any authenticated user), and
 * writes (analyst role required). Re-tiering an endpoint is a one-line
 * configuration change here; in the framework-free variant it's a code
 * change inside the relevant handler.
 *
 * <p>HS256 is chosen for symmetry with the issuer in {@link
 * com.kiettran.stix.feed.boot.security.TokenIssuer TokenIssuer}. A
 * production deployment would typically swap to RS256 with a JWKS endpoint;
 * the {@code JwtDecoder} bean is the natural extension point.
 */
@Configuration
public class SecurityConfig {

    private final AppProperties props;
    private final ObjectMapper objectMapper;

    public SecurityConfig(AppProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        byte[] keyBytes = props.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                "JWT_SECRET must be at least 32 bytes for HS256 (got " + keyBytes.length + ")");
        }
        SecretKeySpec key = new SecretKeySpec(keyBytes, "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(
            org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256
        ).build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        // Spring Security expects authorities prefixed with "ROLE_" when
        // .hasRole("X") is used in the matchers. The roles claim in the JWT
        // is unprefixed (e.g. "analyst"); this converter applies the prefix
        // and uppercases for case-insensitive matching.
        Converter<Jwt, Collection<GrantedAuthority>> rolesConverter = jwt -> {
            Object roles = jwt.getClaim("roles");
            if (roles instanceof List<?> list) {
                return list.stream()
                    .map(String::valueOf)
                    .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r.toUpperCase()))
                    .toList();
            }
            return List.of();
        };
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(rolesConverter);
        return converter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           JwtAuthenticationConverter converter) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                // Public — no JWT required
                .requestMatchers("/health", "/ready",
                                 "/actuator/**",
                                 "/api/v1/auth/token",
                                 "/v3/api-docs/**", "/openapi.yaml",
                                 "/docs", "/docs/**",
                                 "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Indicator submission requires analyst role
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/indicators",
                                                                            "/api/v1/indicators/**")
                    .hasRole("ANALYST")
                // Reads require any authenticated user (analyst or reader)
                .requestMatchers("/api/v1/indicators/**").authenticated()
                .anyRequest().authenticated()
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint((req, res, ex) -> writeError(res, ErrorType.UNAUTHORIZED,
                    "Missing or invalid Bearer token"))
                .accessDeniedHandler((req, res, ex) -> writeError(res, ErrorType.FORBIDDEN,
                    "Insufficient role for this operation"))
            )
            .exceptionHandling(eh -> eh
                .authenticationEntryPoint(new HttpStatusEntryPoint(org.springframework.http.HttpStatus.UNAUTHORIZED))
            );
        return http.build();
    }

    /**
     * Emits an {@link ErrorResponse} JSON body for auth and access-denied
     * failures. Uses the trace id already attached to MDC by
     * {@code TraceIdFilter} when present, falling back to a fresh UUID
     * for the rare cases where the security chain rejects a request before
     * trace setup ran.
     */
    private void writeError(jakarta.servlet.http.HttpServletResponse res,
                            ErrorType type, String message) throws java.io.IOException {
        String traceId = MDC.get("traceId");
        if (traceId == null) traceId = UUID.randomUUID().toString();
        ErrorResponse body = new ErrorResponse(
            OffsetDateTime.now(), type.status(), type.code(), message, null, traceId);
        res.setStatus(type.status());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setHeader("X-Trace-Id", traceId);
        objectMapper.writeValue(res.getOutputStream(), body);
    }
}
