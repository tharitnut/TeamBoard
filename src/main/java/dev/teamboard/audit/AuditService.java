package dev.teamboard.audit;

import dev.teamboard.audit.dto.AuditLogResponse;
import dev.teamboard.common.PageResponse;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void record(
            UUID orgId,
            UUID actorId,
            String entityType,
            UUID entityId,
            String action,
            Map<String, Object> changes) {
        auditLogRepository.save(new AuditLog(orgId, actorId, entityType, entityId, action, changes));
    }

    public static Map<String, Object> change(Object from, Object to) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("from", from);
        entry.put("to", to);
        return entry;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> listAudit(
            UUID orgId,
            String entityType,
            UUID entityId,
            UUID actorId,
            Pageable pageable) {
        int size = Math.min(pageable.getPageSize(), 100);
        Pageable bounded = PageRequest.of(
                pageable.getPageNumber(),
                size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));

        Specification<AuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("orgId"), orgId));
            if (entityType != null && !entityType.isBlank()) {
                predicates.add(cb.equal(root.get("entityType"), entityType.trim()));
            }
            if (entityId != null) {
                predicates.add(cb.equal(root.get("entityId"), entityId));
            }
            if (actorId != null) {
                predicates.add(cb.equal(root.get("actorId"), actorId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AuditLogResponse> page = auditLogRepository.findAll(spec, bounded).map(AuditLogResponse::from);
        return PageResponse.from(page);
    }
}
