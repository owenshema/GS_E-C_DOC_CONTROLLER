package com.company.portal.service;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.stream.StreamSupport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.company.portal.entity.PortalDocument;
import com.company.portal.entity.PortalNotification;
import com.company.portal.entity.PortalUser;
import com.company.portal.entity.PortalUserRole;
import com.company.portal.repository.PortalNotificationRepository;
import com.company.portal.repository.PortalUserRepository;

class NotificationServiceTest {

    private PortalNotificationRepository notificationRepository;
    private PortalUserRepository userRepository;
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationRepository = mock(PortalNotificationRepository.class);
        userRepository = mock(PortalUserRepository.class);
        notificationService = new NotificationService(notificationRepository, userRepository);
    }

    @Test
    void createsAnUploadNotificationForEveryActiveUser() {
        PortalUser firstUser = new PortalUser("alice@example.com", "Alice", "hash", PortalUserRole.USER);
        PortalUser secondUser = new PortalUser("admin@example.com", "Admin", "hash", PortalUserRole.ADMIN);
        PortalDocument document = mock(PortalDocument.class);
        when(userRepository.findAllByEnabledTrue()).thenReturn(List.of(firstUser, secondUser));

        notificationService.createForDocument(document);

        verify(notificationRepository).saveAll(argThat((Iterable<PortalNotification> notifications) -> {
            List<PortalNotification> saved = StreamSupport.stream(notifications.spliterator(), false).toList();
            List<PortalUser> recipients = saved.stream().map(PortalNotification::getRecipient).toList();
            return saved.size() == 2
                    && saved.stream().allMatch(notification -> notification.getDocument() == document)
                    && recipients.size() == 2
                    && recipients.contains(firstUser)
                    && recipients.contains(secondUser);
        }));
    }
}
