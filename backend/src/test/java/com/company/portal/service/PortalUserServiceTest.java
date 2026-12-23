package com.company.portal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;
import com.company.portal.repository.PortalUserRepository;

class PortalUserServiceTest {

    private PortalUserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private MailService mailService;
    private PortalUserService userService;

    @BeforeEach
    void setUp() {
        userRepository = mock(PortalUserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        mailService = mock(MailService.class);
        userService = new PortalUserService(userRepository, passwordEncoder, mailService, "http://portal.test");
    }

    @Test
    void createsRegularUserAndEmailsTheGeneratedPassword() {
        when(userRepository.saveAndFlush(any(PortalUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var created = userService.createUser(" Alice@Example.com ", "");

        assertThat(created.username()).isEqualTo("alice@example.com");
        assertThat(created.displayName()).isEqualTo("alice");
        assertThat(created.email()).isEqualTo("alice@example.com");
        assertThat(created.preferredLanguage()).isEqualTo("en");
        assertThat(created.role()).isEqualTo("USER");
        var savedUser = org.mockito.ArgumentCaptor.forClass(PortalUser.class);
        verify(userRepository).saveAndFlush(savedUser.capture());
        var email = org.mockito.ArgumentCaptor.forClass(MailService.Email.class);
        verify(mailService).send(email.capture());
        assertThat(email.getValue().recipients()).containsExactly("alice@example.com");
        String text = email.getValue().text();
        String password = text.split("Temporary password: ")[1].split("\n")[0];
        assertThat(password).hasSize(16);
        assertThat(passwordEncoder.matches(password, savedUser.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void resetPasswordEmailsAWorkingPasswordToTheUser() {
        java.util.UUID id = java.util.UUID.randomUUID();
        PortalUser user = new PortalUser(
                "alice@example.com", "Alice", passwordEncoder.encode("a-long-initial-password"), PortalUserRole.USER);
        when(userRepository.findById(id)).thenReturn(Optional.of(user));

        userService.resetPassword(id, "admin@example.com");

        var email = org.mockito.ArgumentCaptor.forClass(MailService.Email.class);
        verify(mailService).send(email.capture());
        assertThat(email.getValue().recipients()).containsExactly("alice@example.com");
        String password = email.getValue().text().split("Temporary password: ")[1].split("\n")[0];
        assertThat(passwordEncoder.matches(password, user.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches("a-long-initial-password", user.getPasswordHash())).isFalse();
    }

    @Test
    void resetPasswordRejectsOwnAccountAndAccountsWithoutEmail() {
        java.util.UUID id = java.util.UUID.randomUUID();
        when(userRepository.findById(id))
                .thenReturn(Optional.of(new PortalUser("owen", "Owen", "hash", PortalUserRole.USER)));

        assertThatThrownBy(() -> userService.resetPassword(id, "admin")).hasMessageContaining("no email");
        assertThatThrownBy(() -> userService.resetPassword(id, "owen")).hasMessageContaining("Settings");
        verify(mailService, never()).send(any());
    }

    @Test
    void rejectsUsernamesThatAreNotEmails() {
        assertThatThrownBy(() -> userService.createUser("alice", ""))
                .isInstanceOf(ResponseStatusException.class);
        verify(userRepository, never()).saveAndFlush(any(PortalUser.class));
        verify(mailService, never()).send(any());
    }

    @Test
    void doesNotLetAnEmailAccountChangeItsUsername() {
        PortalUser user = new PortalUser("alice@example.com", "Alice", "hash", PortalUserRole.USER);
        when(userRepository.findByUsernameIgnoreCase("alice@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateProfile(
                "alice@example.com", "Alice", "bob@example.com", "en"))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(user.getUsername()).isEqualTo("alice@example.com");
    }

    @Test
    void changesPasswordOnlyAfterCheckingCurrentPassword() {
        String oldPassword = "a-long-initial-password";
        PortalUser user = new PortalUser("alice", "alice", passwordEncoder.encode(oldPassword), PortalUserRole.USER);
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));

        userService.changePassword("alice", oldPassword, "another-long-password");

        assertThat(passwordEncoder.matches("another-long-password", user.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches(oldPassword, user.getPasswordHash())).isFalse();
    }

    @Test
    void rejectsPasswordChangeWhenCurrentPasswordIsWrong() {
        PortalUser user = new PortalUser("alice", "alice", passwordEncoder.encode("a-long-initial-password"), PortalUserRole.USER);
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.changePassword("alice", "wrong-current-password", "another-long-password"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));

        assertThat(passwordEncoder.matches("a-long-initial-password", user.getPasswordHash())).isTrue();
    }

    @Test
    void updatesDisplayNameEmailAndLanguageForTheAuthenticatedUser() {
        PortalUser user = new PortalUser("alice", "alice", passwordEncoder.encode("a-long-initial-password"), PortalUserRole.USER);
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));

        var updated = userService.updateProfile("alice", " Alice Example ", "alice@example.com ", "ko");

        assertThat(updated.username()).isEqualTo("alice@example.com");
        assertThat(updated.displayName()).isEqualTo("Alice Example");
        assertThat(updated.email()).isEqualTo("alice@example.com");
        assertThat(updated.preferredLanguage()).isEqualTo("ko");
        assertThat(updated.role()).isEqualTo("USER");
    }

    @Test
    void rejectsUnsupportedProfileLanguage() {
        PortalUser user = new PortalUser("alice", "alice", passwordEncoder.encode("a-long-initial-password"), PortalUserRole.USER);
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateProfile("alice", "Alice", null, "fr"))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(((ResponseStatusException) exception).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void doesNotRequireBootstrapCredentialsWhenAnAdminAlreadyExists() {
        when(userRepository.existsByRole(PortalUserRole.ADMIN)).thenReturn(true);

        userService.ensureBootstrapAdmin("", "");

        verify(userRepository, never()).saveAndFlush(any(PortalUser.class));
    }

    @Test
    void requiresBootstrapCredentialsWhenNoAdminExists() {
        when(userRepository.existsByRole(PortalUserRole.ADMIN)).thenReturn(false);

        assertThatThrownBy(() -> userService.ensureBootstrapAdmin("", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PORTAL_ADMIN_USERNAME");

        verify(userRepository, never()).saveAndFlush(any(PortalUser.class));
    }
}
