package com.company.portal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.entity.PortalMessage;
import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;
import com.company.portal.repository.PortalDocumentRepository;
import com.company.portal.repository.PortalMessageRecipientRepository;
import com.company.portal.repository.PortalMessageRepository;
import com.company.portal.repository.PortalUserRepository;
import com.company.portal.storage.FileStorageService;

class MessageServiceTest {

    @TempDir
    Path storageDirectory;

    private PortalMessageRepository messageRepository;
    private MailService mailService;
    private MessageService messageService;

    @BeforeEach
    void setUp() {
        messageRepository = mock(PortalMessageRepository.class);
        mailService = mock(MailService.class);
        PortalUserRepository userRepository = mock(PortalUserRepository.class);
        for (String name : List.of("alice", "bob")) {
            String email = name + "@example.com";
            when(userRepository.findByUsernameIgnoreCase(email))
                    .thenReturn(Optional.of(new PortalUser(email, name, "hash", PortalUserRole.USER)));
        }
        messageService = new MessageService(
                messageRepository,
                mock(PortalMessageRecipientRepository.class),
                userRepository,
                mock(PortalDocumentRepository.class),
                new FileStorageService(storageDirectory.toString()),
                mailService);
    }

    @Test
    void emailsAttachmentToPortalAndExternalRecipients() {
        when(mailService.isConfigured()).thenReturn(true);

        var sent = send(List.of("Bob@example.com", "guest@other.com", "bob@example.com"));

        assertThat(sent.emailStatus()).isEqualTo("SENT");
        assertThat(sent.recipients()).containsExactly("bob@example.com", "guest@other.com");
        var email = org.mockito.ArgumentCaptor.forClass(MailService.Email.class);
        verify(mailService).send(email.capture());
        assertThat(email.getValue().replyTo()).isEqualTo("alice@example.com");
        assertThat(email.getValue().attachmentName()).isEqualTo("plan.txt");
        assertThat(email.getValue().attachment().exists()).isTrue();
    }

    @Test
    void keepsTheInboxCopyWhenEmailFails() {
        when(mailService.isConfigured()).thenReturn(true);
        doThrow(new ResponseStatusException(HttpStatus.BAD_GATEWAY)).when(mailService).send(any());

        assertThat(send(List.of("bob@example.com")).emailStatus()).isEqualTo("FAILED");
        verify(messageRepository).saveAndFlush(any(PortalMessage.class));
    }

    @Test
    void rejectsExternalOnlyMessagesWhenEmailIsNotConfigured() {
        doThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE)).when(mailService).requireConfigured();

        assertThatThrownBy(() -> send(List.of("guest@other.com"))).isInstanceOf(ResponseStatusException.class);
        verify(messageRepository, never()).saveAndFlush(any(PortalMessage.class));
    }

    @Test
    void hidesAttachmentsFromUsersWhoAreNotOnTheMessage() {
        UUID id = UUID.randomUUID();
        PortalUser sender = mock(PortalUser.class);
        when(sender.getId()).thenReturn(UUID.randomUUID());
        PortalMessage message = new PortalMessage(sender, "Private", "Body");
        message.attach("plan.txt", UUID.randomUUID().toString(), "text/plain", 4);
        when(messageRepository.findById(id)).thenReturn(Optional.of(message));

        assertThatThrownBy(() -> messageService.getAttachment(id, "bob@example.com"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    private com.company.portal.dto.MessageDto send(List<String> recipients) {
        return messageService.send(
                "alice@example.com", recipients, "Plan", "See attached.",
                new MockMultipartFile("file", "plan.txt", "text/plain", "plan".getBytes()), null);
    }
}
