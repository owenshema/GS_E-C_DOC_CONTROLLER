package com.company.portal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InvitationLookupRequest(@NotBlank @Size(max = 100) String token) {
}
