package dev.teamboard.org.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateOrgRequest(@NotBlank @Size(max = 120) String name) {
    public CreateOrgRequest {
        name = name == null ? null : name.trim();
    }
}
