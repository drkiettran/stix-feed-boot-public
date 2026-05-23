package com.kiettran.stix.feed.boot.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * In-memory directory of test users used for development and integration
 * testing.
 *
 * <p>This is a deliberately minimal authentication source. Production
 * deployments would integrate an external identity provider (Keycloak,
 * Auth0, an enterprise SSO endpoint) by implementing Spring Security's
 * {@code UserDetailsService} extension point and replacing this class.
 * The three usernames hardcoded below — {@code analyst}, {@code reader},
 * {@code admin} — exist solely so the smoke tests, integration tests, and
 * Swagger UI have a known set of credentials to authenticate with.
 *
 * <p>Passwords are bcrypt-hashed at construction time using the {@link
 * PasswordEncoder} bean, so plaintext passwords never sit in memory after
 * the constructor returns. Verification uses {@code encoder.matches},
 * which performs a constant-time comparison internally.
 */
@Component
public class UserStore {

    public record User(String username, String hashedPassword, List<String> roles) {}

    private final Map<String, User> users = new HashMap<>();
    private final PasswordEncoder encoder;

    public UserStore(PasswordEncoder encoder) {
        this.encoder = encoder;
        addUser("analyst", "analyst-pass", List.of("analyst", "reader"));
        addUser("reader",  "reader-pass",  List.of("reader"));
        addUser("admin",   "admin-pass",   List.of("analyst", "reader"));
    }

    private void addUser(String username, String plaintext, List<String> roles) {
        users.put(username, new User(username, encoder.encode(plaintext), roles));
    }

    public Optional<User> authenticate(String username, String password) {
        User u = users.get(username);
        if (u == null) return Optional.empty();
        if (!encoder.matches(password, u.hashedPassword())) return Optional.empty();
        return Optional.of(u);
    }
}
