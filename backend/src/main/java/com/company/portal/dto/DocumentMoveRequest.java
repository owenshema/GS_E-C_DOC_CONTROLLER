package com.company.portal.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record DocumentMoveRequest(@NotNull UUID folderId) {
}
