package com.company.portal.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Remembers successful password checks for a few minutes. Every request carries the password, and the
 * deliberately slow BCrypt check on each one would overload a small server.
 *
 * <p>Entries are keyed by an HMAC with a random in-memory key, never the password itself, and include
 * the stored hash, so changing a password makes its old entries useless immediately.
 */
class CachingPasswordEncoder implements PasswordEncoder {

    private static final long LIFETIME_NANOS = Duration.ofMinutes(10).toNanos();
    private static final int MAX_ENTRIES = 1000;

    private final PasswordEncoder delegate;
    private final SecretKeySpec key;
    private final Map<String, Long> successes = new ConcurrentHashMap<>();

    CachingPasswordEncoder(PasswordEncoder delegate) {
        this.delegate = delegate;
        byte[] secret = new byte[32];
        new SecureRandom().nextBytes(secret);
        this.key = new SecretKeySpec(secret, "HmacSHA256");
    }

    @Override
    public String encode(CharSequence rawPassword) {
        return delegate.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null) {
            return false;
        }
        String entry = hmac(encodedPassword + '\0' + rawPassword);
        long now = System.nanoTime();
        Long checkedAt = successes.get(entry);
        if (checkedAt != null && now - checkedAt < LIFETIME_NANOS) {
            return true;
        }
        if (!delegate.matches(rawPassword, encodedPassword)) {
            return false;
        }
        if (successes.size() >= MAX_ENTRIES) {
            successes.clear();
        }
        successes.put(entry, now);
        return true;
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        return delegate.upgradeEncoding(encodedPassword);
    }

    private String hmac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return Base64.getEncoder().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
