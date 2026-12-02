package dev.teamboard.org.dto;

import dev.teamboard.org.Role;
import java.time.Instant;
import java.util.UUID;

public record MemberResponse(UUID userId, String email, String displayName, Role role, Instant joinedAt) {
}
