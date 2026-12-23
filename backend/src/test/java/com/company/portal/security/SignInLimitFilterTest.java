package com.company.portal.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SignInLimitFilterTest {

    private final SignInLimitFilter filter = new SignInLimitFilter();

    @Test
    void blocksAfterTooManyDifferentWrongPasswords() throws Exception {
        for (int attempt = 0; attempt < SignInLimitFilter.MAX_WRONG_PASSWORDS; attempt++) {
            assertThat(signIn("alice", "guess" + attempt, "1.1.1.1")).isEqualTo(401);
        }

        assertThat(signIn("Alice", "right", "1.1.1.1")).isEqualTo(429);
        assertThat(signIn("alice", "right", "2.2.2.2")).isEqualTo(200);
        assertThat(signIn("bob", "right", "1.1.1.1")).isEqualTo(200);
    }

    @Test
    void repeatingOneOldPasswordDoesNotBlock() throws Exception {
        for (int attempt = 0; attempt < 50; attempt++) {
            signIn("alice", "old-password", "1.1.1.1");
        }
        assertThat(signIn("alice", "right", "1.1.1.1")).isEqualTo(200);
    }

    private int signIn(String username, String password, String address) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.setRemoteAddr(address);
        request.addHeader("Authorization", "Basic " + Base64.getEncoder()
                .encodeToString((username + ':' + password).getBytes(StandardCharsets.UTF_8)));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) ->
                ((MockHttpServletResponse) res).setStatus(password.equals("right") ? 200 : 401));
        return response.getStatus();
    }
}
