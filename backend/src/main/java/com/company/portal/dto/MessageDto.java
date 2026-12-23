package com.company.portal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MessageDto(
        UUID id,
        String senderName,
        String senderAddress,
        List<String> recipients,
        String subject,
        String body,
        Instant sentAt,
        Instant readAt,
        String emailStatus,
        String attachmentFilename,
        String attachmentContentType,
        Long attachmentSizeBytes) {
}
