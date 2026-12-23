package com.company.portal.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Pauses sign-in for a username from one address after too many different wrong passwords. Repeats of the
 * same wrong password count once, so an open tab that still polls with an old password is not a guesser.
 */
class SignInLimitFilter extends OncePerRequestFilter {

    static final int MAX_WRONG_PASSWORDS = 10;
    private static final long WINDOW_NANOS = Duration.ofMinutes(15).toNanos();
    private static final int MAX_TRACKED = 10_000;

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String[] credentials = credentials(request.getHeader("Authorization"));
        if (credentials == null) {
            chain.doFilter(request, response);
            return;
        }

        String key = credentials[0].trim().toLowerCase(Locale.ROOT) + '|' + request.getRemoteAddr();
        Attempts previous = attempts.get(key);
        if (previous != null && previous.expired()) {
            attempts.remove(key, previous);
            previous = null;
        }
        if (previous != null && previous.count() >= MAX_WRONG_PASSWORDS) {
            response.setStatus(429);
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"message\":\"Too many wrong passwords. Wait 15 minutes, then try again.\"}");
            return;
        }

        chain.doFilter(request, response);
        if (response.getStatus() == HttpServletResponse.SC_UNAUTHORIZED) {
            if (attempts.size() >= MAX_TRACKED) {
                attempts.values().removeIf(Attempts::expired);
            }
            attempts.computeIfAbsent(key, ignored -> new Attempts()).add(credentials[1].hashCode());
        }
    }

    private static String[] credentials(String header) {
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) {
            return null;
        }
        try {
            String decoded = new String(
                    Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
            int separator = decoded.indexOf(':');
            return separator < 0
                    ? null
                    : new String[] {decoded.substring(0, separator), decoded.substring(separator + 1)};
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static final class Attempts {

        private final long startedAt = System.nanoTime();
        private final Set<Integer> passwords = new HashSet<>();

        synchronized void add(int password) {
            passwords.add(password);
        }

        synchronized int count() {
            return passwords.size();
        }

        boolean expired() {
            return System.nanoTime() - startedAt > WINDOW_NANOS;
        }
    }
}
