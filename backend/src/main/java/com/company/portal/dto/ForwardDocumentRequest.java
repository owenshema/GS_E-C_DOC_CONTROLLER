package com.company.portal.dto;

import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record ForwardDocumentRequest(
        @NotEmpty
        @Size(max = 10)
        List<@Email @Size(max = 254) String> recipients) {
}
