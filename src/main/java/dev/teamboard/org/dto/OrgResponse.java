package dev.teamboard.org.dto;

import dev.teamboard.org.Role;
import java.time.Instant;
import java.util.UUID;

public record OrgResponse(UUID id, String name, Role role, Instant createdAt) {
}
