package com.company.portal.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class CachingPasswordEncoderTest {

    @Test
    void remembersOnlySuccessfulChecksForTheSameHash() {
        PasswordEncoder delegate = mock(PasswordEncoder.class);
        when(delegate.matches("right", "hash")).thenReturn(true);
        CachingPasswordEncoder encoder = new CachingPasswordEncoder(delegate);

        assertThat(encoder.matches("right", "hash")).isTrue();
        assertThat(encoder.matches("right", "hash")).isTrue();
        verify(delegate, times(1)).matches("right", "hash");

        assertThat(encoder.matches("wrong", "hash")).isFalse();
        assertThat(encoder.matches("wrong", "hash")).isFalse();
        verify(delegate, times(2)).matches("wrong", "hash");

        assertThat(encoder.matches("right", "hash-after-password-change")).isFalse();
    }
}
