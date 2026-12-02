package dev.teamboard.org.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateOrgRequest(@NotBlank @Size(max = 120) String name) {
    public UpdateOrgRequest {
        name = name == null ? null : name.trim();
    }
}
