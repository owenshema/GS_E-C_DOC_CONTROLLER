package com.company.portal.config;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Counts the requests that may have changed data. The random part makes every restart look like a change.
 * It assumes a single backend, which is how the portal runs.
 */
@Component
public class ChangeCounter extends OncePerRequestFilter {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final String startId = UUID.randomUUID().toString();
    private final AtomicLong changes = new AtomicLong();

    public String version() {
        return startId + '-' + changes.get();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(request, response);
        if (!READ_METHODS.contains(request.getMethod()) && response.getStatus() < 400) {
            changes.incrementAndGet();
        }
    }
}
