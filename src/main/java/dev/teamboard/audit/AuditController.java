package dev.teamboard.audit;

import dev.teamboard.audit.dto.AuditLogResponse;
import dev.teamboard.common.PageResponse;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'ADMIN')")
    public PageResponse<AuditLogResponse> listAudit(
            @PathVariable UUID orgId,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) UUID actorId,
            @PageableDefault(size = 20) Pageable pageable) {
        return auditService.listAudit(orgId, entityType, entityId, actorId, pageable);
    }
}
