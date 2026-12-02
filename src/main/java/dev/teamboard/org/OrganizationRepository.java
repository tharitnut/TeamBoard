package dev.teamboard.org;

import dev.teamboard.org.dto.OrgResponse;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    @Query("""
            SELECT new dev.teamboard.org.dto.OrgResponse(o.id, o.name, m.role, o.createdAt)
            FROM Membership m
            JOIN m.organization o
            WHERE m.id.userId = :userId
            ORDER BY o.createdAt ASC
            """)
    List<OrgResponse> findAllOrgsForUser(UUID userId);

    @Query("""
            SELECT new dev.teamboard.org.dto.OrgResponse(o.id, o.name, m.role, o.createdAt)
            FROM Membership m
            JOIN m.organization o
            WHERE o.id = :orgId AND m.id.userId = :userId
            """)
    Optional<OrgResponse> findOrgForUser(UUID orgId, UUID userId);
}
