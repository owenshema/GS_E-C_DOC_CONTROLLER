package com.company.portal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank
        @Size(max = 254)
        String email,
        @Size(max = 80)
        String displayName) {
}
