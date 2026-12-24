package com.company.portal.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * Sign-ins that survive a page refresh. The browser holds a random code in a cookie that page scripts cannot
 * read. Disabling an account or changing its password ends its sessions.
 */
@Component
public class SignInSessions {

    private static final String COOKIE = "portal_session";
    private static final Duration LIFETIME = Duration.ofHours(12);
    private static final Duration REMEMBERED_LIFETIME = Duration.ofDays(30);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbcTemplate;

    public SignInSessions(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    record SignedInUser(UUID id, String username, String role) {
    }

    /** Without {@code remember}, the browser forgets the cookie when it closes. */
    public ResponseCookie start(UUID userId, boolean remember, HttpServletRequest request) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        jdbcTemplate.update("delete from portal_sessions where expires_at < ?", Timestamp.from(now));
        jdbcTemplate.update(
                "insert into portal_sessions (token_hash, user_id, created_at, expires_at) values (?, ?, ?, ?)",
                hash(token), userId, Timestamp.from(now),
                Timestamp.from(now.plus(remember ? REMEMBERED_LIFETIME : LIFETIME)));
        return cookie(token, remember ? REMEMBERED_LIFETIME : Duration.ofSeconds(-1), request);
    }

    /** Returns a cookie that removes the current one. */
    public ResponseCookie end(HttpServletRequest request) {
        token(request).ifPresent(token ->
                jdbcTemplate.update("delete from portal_sessions where token_hash = ?", hash(token)));
        return cookie("", Duration.ZERO, request);
    }

    /** Keeps this session, but not the user's others, after they change their password. */
    public void keepAfterPasswordChange(HttpServletRequest request) {
        token(request).ifPresent(token -> jdbcTemplate.update(
                "update portal_sessions set created_at = ? where token_hash = ?",
                Timestamp.from(Instant.now()), hash(token)));
    }

    Optional<SignedInUser> find(HttpServletRequest request) {
        return token(request).flatMap(token -> jdbcTemplate.query(
                "select u.id, u.username, u.account_role from portal_sessions s "
                        + "join portal_users u on u.id = s.user_id "
                        + "where s.token_hash = ? and s.expires_at > ? and u.enabled "
                        + "and s.created_at >= u.password_changed_at",
                (row, index) -> new SignedInUser(
                        row.getObject("id", UUID.class), row.getString("username"), row.getString("account_role")),
                hash(token), Timestamp.from(Instant.now())).stream().findFirst());
    }

    private static Optional<String> token(HttpServletRequest request) {
        return Optional.ofNullable(WebUtils.getCookie(request, COOKIE))
                .map(Cookie::getValue)
                .filter(value -> !value.isEmpty());
    }

    private static ResponseCookie cookie(String value, Duration maxAge, HttpServletRequest request) {
        // Hosts such as Render receive the visitor's HTTPS and pass the request on as HTTP.
        boolean secure = request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        return ResponseCookie.from(COOKIE, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path("/api")
                .maxAge(maxAge)
                .build();
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
