package com.company.portal.dto;

import java.time.Instant;
import java.util.UUID;

public record NotificationDto(
        UUID id,
        UUID documentId,
        String originalFilename,
        String folderName,
        String departmentName,
        String description,
        String uploadedBy,
        Instant createdAt,
        Instant readAt) {
}
