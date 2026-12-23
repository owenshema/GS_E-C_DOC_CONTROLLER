package com.company.portal.dto;

import java.time.Instant;
import java.util.UUID;

public record FolderDto(UUID id, String name, UUID parentId, String path, Instant createdAt) {
}
