package com.company.portal.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Accepts the sign-in cookie, only together with a header naming the account. Other websites cannot add that
 * header, and a tab left open by one user cannot act as another who signed in later in the same browser.
 */
class SignInSessionFilter extends OncePerRequestFilter {

    static final String ACCOUNT_HEADER = "X-Portal-Account";
    /** Sent when the page has just been opened and does not know who is signed in. */
    static final String ANY_ACCOUNT = "any";

    private final SignInSessions sessions;
    private final RequestAttributeSecurityContextRepository contextRepository =
            new RequestAttributeSecurityContextRepository();

    SignInSessionFilter(SignInSessions sessions) {
        this.sessions = sessions;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Starting a session always needs the password.
        return request.getHeader(ACCOUNT_HEADER) == null
                || request.getHeader("Authorization") != null
                || request.getRequestURI().equals("/api/auth/session");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String account = request.getHeader(ACCOUNT_HEADER);
        sessions.find(request)
                .filter(user -> account.equals(ANY_ACCOUNT) || account.equals(user.id().toString()))
                .ifPresent(user -> {
                    SecurityContext context = SecurityContextHolder.createEmptyContext();
                    // The same kind of principal as signing in with a password gives.
                    UserDetails details = User.withUsername(user.username()).password("").roles(user.role()).build();
                    context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                            details, null, details.getAuthorities()));
                    SecurityContextHolder.setContext(context);
                    contextRepository.saveContext(context, request, response);
                });
        chain.doFilter(request, response);
    }
}
