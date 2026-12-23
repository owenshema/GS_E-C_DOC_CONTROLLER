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
    void invitesANewUserToCreateTheirOwnPasswordOnce() {
        PortalUser user = createInvitedUser();
        String token = invitationToken();
        when(userRepository.findByInviteTokenHash(user.getInviteTokenHash())).thenReturn(Optional.of(user));

        assertThat(user.getUsername()).isEqualTo("alice@example.com");
        assertThat(user.getRole()).isEqualTo(PortalUserRole.USER);
        assertThat(user.getInviteTokenHash()).doesNotContain(token);
        assertThat(userService.getInvitation(token).username()).isEqualTo("alice@example.com");
        assertThatThrownBy(() -> userService.acceptInvitation(token, "short")).hasMessageContaining("12 characters");
        assertThat(user.isInvitePending()).isTrue();

        userService.acceptInvitation(token, "a-long-new-password");

        assertThat(passwordEncoder.matches("a-long-new-password", user.getPasswordHash())).isTrue();
        assertThat(user.isInvitePending()).isFalse();
        assertThatThrownBy(() -> userService.acceptInvitation(token, "another-long-password"))
                .hasMessageContaining("expired or was already used");
    }

    @Test
    void refusesExpiredInvitationsAndThoseOfDisabledUsers() {
        PortalUser user = createInvitedUser();
        String token = invitationToken();
        when(userRepository.findByInviteTokenHash(user.getInviteTokenHash())).thenReturn(Optional.of(user));

        user.setEnabled(false);
        assertThatThrownBy(() -> userService.getInvitation(token)).hasMessageContaining("expired");
        user.setEnabled(true);
        user.invite(user.getInviteTokenHash(), java.time.Instant.now().minusSeconds(1));
        assertThatThrownBy(() -> userService.acceptInvitation(token, "a-long-new-password"))
                .hasMessageContaining("expired");
    }

    @Test
    void invitationEmailEscapesTheDisplayName() {
        when(userRepository.saveAndFlush(any(PortalUser.class))).thenAnswer(call -> call.getArgument(0));

        userService.createUser("alice@example.com", "<b>Alice</b>");

        var email = org.mockito.ArgumentCaptor.forClass(MailService.Email.class);
        verify(mailService).send(email.capture());
        assertThat(email.getValue().html()).contains("&lt;b&gt;Alice&lt;/b&gt;").doesNotContain("<b>Alice");
    }

    @Test
    void adminsCanDisableOthersButNotThemselves() {
        java.util.UUID id = java.util.UUID.randomUUID();
        PortalUser user = new PortalUser("alice@example.com", "Alice", "hash", PortalUserRole.ADMIN);
        when(userRepository.findById(id)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.setEnabled(id, false, "Alice@example.com"))
                .hasMessageContaining("own account");
        assertThat(userService.setEnabled(id, false, "admin@example.com").enabled()).isFalse();
        assertThatThrownBy(() -> userService.resetPassword(id, "admin@example.com")).hasMessageContaining("Enable");
        assertThat(userService.setEnabled(id, true, "admin@example.com").enabled()).isTrue();
    }

    private PortalUser createInvitedUser() {
        when(userRepository.saveAndFlush(any(PortalUser.class))).thenAnswer(call -> call.getArgument(0));
        userService.createUser(" Alice@Example.com ", "");
        var saved = org.mockito.ArgumentCaptor.forClass(PortalUser.class);
        verify(userRepository).saveAndFlush(saved.capture());
        return saved.getValue();
    }

    private String invitationToken() {
        var email = org.mockito.ArgumentCaptor.forClass(MailService.Email.class);
        verify(mailService).send(email.capture());
        assertThat(email.getValue().recipients()).containsExactly("alice@example.com");
        assertThat(email.getValue().text()).doesNotContain("Temporary password");
        return email.getValue().text().split("http://portal.test/#invite=")[1].split("\n")[0];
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
