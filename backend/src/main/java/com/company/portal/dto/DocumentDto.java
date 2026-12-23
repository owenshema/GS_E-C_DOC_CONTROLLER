package com.company.portal.dto;

import java.time.Instant;
import java.util.UUID;

public record DocumentDto(
        UUID id,
        String originalFilename,
        String contentType,
        long sizeBytes,
        Instant uploadedAt,
        UUID folderId,
        String folderName,
        UUID departmentId,
        String departmentName,
        String description,
        UUID uploadedById,
        String uploadedBy) {
}
