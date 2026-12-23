package com.company.portal.service;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.company.portal.dto.NotificationDto;
import com.company.portal.entity.PortalDocument;
import com.company.portal.entity.PortalNotification;
import com.company.portal.entity.PortalUser;
import com.company.portal.repository.PortalNotificationRepository;
import com.company.portal.repository.PortalUserRepository;

@Service
public class NotificationService {

    private final PortalNotificationRepository notificationRepository;
    private final PortalUserRepository userRepository;

    public NotificationService(
            PortalNotificationRepository notificationRepository,
            PortalUserRepository userRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void createForDocument(PortalDocument document) {
        List<PortalNotification> notifications = userRepository.findAllByEnabledTrue().stream()
                .map(user -> new PortalNotification(user, document))
                .toList();
        notificationRepository.saveAll(notifications);
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> listForUser(String username) {
        PortalUser user = findUser(username);
        return notificationRepository.findTop100ByRecipient_IdOrderByCreatedAtDesc(user.getId()).stream()
                .map(NotificationService::toDto)
                .toList();
    }

    @Transactional
    public void markRead(UUID notificationId, String username) {
        PortalUser user = findUser(username);
        PortalNotification notification = notificationRepository
                .findByIdAndRecipient_Id(notificationId, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found."));
        notification.markRead();
    }

    private PortalUser findUser(String username) {
        return userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User account not found."));
    }

    private static NotificationDto toDto(PortalNotification notification) {
        PortalDocument document = notification.getDocument();
        return new NotificationDto(
                notification.getId(),
                document.getId(),
                document.getOriginalFilename(),
                document.getFolder() == null ? null : document.getFolder().getName(),
                document.getDepartment() == null ? null : document.getDepartment().getName(),
                document.getDescription(),
                document.getUploadedBy() == null ? null : document.getUploadedBy().getDisplayName(),
                notification.getCreatedAt(),
                notification.getReadAt());
    }
}
