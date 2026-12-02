package dev.teamboard.org.dto;

import dev.teamboard.org.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateMemberRoleRequest(@NotNull Role role) {
}
