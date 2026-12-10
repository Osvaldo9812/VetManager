package com.vetmanager.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import com.vetmanager.users.persistence.Permission;
import com.vetmanager.users.persistence.Role;
import com.vetmanager.users.persistence.UserAccount;
import com.vetmanager.users.persistence.UserAccountRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("mysql")
public class AuthService {

    private static final Duration SESSION_LIFETIME = Duration.ofHours(8);
    private static final Duration REFRESH_LIFETIME = Duration.ofMinutes(30);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserAccountRepository accounts;
    private final AuthSessionStore sessions;
    private final AccessTokens tokens;
    private final PasswordEncoder passwords;
    private final String dummyHash;

    AuthService(UserAccountRepository accounts, AuthSessionStore sessions, AccessTokens tokens, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.tokens = tokens;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(newRefreshToken());
    }

    @Transactional
    Optional<Grant> login(String login, String password, String previousToken) {
        Optional<UserAccount> account = accounts.findForLogin(login.strip());
        if (!validPasswordLength(password)) {
            return Optional.empty();
        }
        if (account.isEmpty()) {
            passwords.matches(password, dummyHash);
            return Optional.empty();
        }
        UserAccount user = account.get();
        if (!user.matchesPassword(password, passwords) || user.getDisabledAt() != null) {
            return Optional.empty();
        }
        logout(previousToken);
        Instant now = Instant.now();
        Instant expiry = now.plus(SESSION_LIFETIME);
        return Optional.of(grant(user, sessions.create(user.getId(), expiry), expiry, now));
    }

    @Transactional
    Optional<Grant> refresh(String token) {
        if (!validToken(token)) {
            return Optional.empty();
        }
        byte[] hash = hash(token);
        Optional<Long> sessionId = sessions.sessionFor(hash);
        if (sessionId.isEmpty()) {
            return Optional.empty();
        }
        long id = sessionId.get();
        var session = sessions.lock(id);
        var refresh = sessions.lockToken(hash);
        Instant now = Instant.now();
        if (session.revoked() || !session.expiry().isAfter(now)) {
            return Optional.empty();
        }
        if (refresh.consumed()) {
            sessions.revoke(id);
            return Optional.empty();
        }
        if (!refresh.expiry().isAfter(now)) {
            sessions.revoke(id);
            return Optional.empty();
        }
        Optional<UserAccount> user = activeUser(session.userId());
        if (user.isEmpty()) {
            sessions.revoke(id);
            return Optional.empty();
        }
        sessions.consume(hash);
        return Optional.of(grant(user.get(), id, session.expiry(), now));
    }

    @Transactional
    Long logout(String token) {
        if (!validToken(token)) return null;
        return sessions.sessionFor(hash(token)).map(id -> {
            var session = sessions.lock(id);
            sessions.revoke(id);
            return session.userId();
        }).orElse(null);
    }

    @Transactional(readOnly = true)
    Optional<Identity> authenticate(long userId, long sessionId) {
        return sessions.isActive(sessionId, userId) ? activeUser(userId).map(this::identity) : Optional.empty();
    }

    static boolean validPasswordLength(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private Optional<UserAccount> activeUser(long userId) {
        return accounts.findById(userId).filter(user -> user.getDisabledAt() == null);
    }

    private Identity identity(UserAccount user) {
        var roles = user.getRoles();
        return new Identity(user.getId().toString(), user.getName(),
                roles.stream().map(Role::getCode).sorted().toList(),
                roles.stream().flatMap(role -> role.getPermissions().stream())
                        .map(Permission::getCode).distinct().sorted().toList());
    }

    private Grant grant(UserAccount user, long sessionId, Instant sessionExpiry, Instant now) {
        String refresh = newRefreshToken();
        Instant refreshExpiry = now.plus(REFRESH_LIFETIME);
        if (refreshExpiry.isAfter(sessionExpiry)) {
            refreshExpiry = sessionExpiry;
        }
        sessions.addToken(sessionId, hash(refresh), refreshExpiry);
        var jwt = tokens.issue(user.getId(), sessionId, sessionExpiry);
        return new Grant(jwt.getTokenValue(), jwt.getExpiresAt(), refresh, refreshExpiry, identity(user));
    }

    private static String newRefreshToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static boolean validToken(String token) {
        return token != null && token.length() == 43 && token.matches("[A-Za-z0-9_-]+");
    }

    private static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 no disponible", exception);
        }
    }

    public record Identity(String id, String name, List<String> roles, List<String> permissions) {}
    record Grant(String access, Instant expiresAt, String refresh, Instant refreshExpiry, Identity user) {
        @Override
        public String toString() {
            return "Grant[redacted]";
        }
    }
}
