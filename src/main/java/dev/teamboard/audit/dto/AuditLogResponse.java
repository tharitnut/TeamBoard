package dev.teamboard.audit.dto;

import dev.teamboard.audit.AuditLog;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AuditLogResponse(
        Long id,
        UUID orgId,
        UUID actorId,
        String entityType,
        UUID entityId,
        String action,
        Map<String, Object> changes,
        Instant createdAt) {

    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getOrgId(),
                log.getActorId(),
                log.getEntityType(),
                log.getEntityId(),
                log.getAction(),
                log.getChanges(),
                log.getCreatedAt());
    }
}
