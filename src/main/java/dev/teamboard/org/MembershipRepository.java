package dev.teamboard.org;

import dev.teamboard.org.dto.MemberResponse;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MembershipRepository extends JpaRepository<Membership, MembershipId> {

    Optional<Membership> findByIdOrgIdAndIdUserId(UUID orgId, UUID userId);

    boolean existsByIdOrgIdAndIdUserId(UUID orgId, UUID userId);

    @Query("""
            SELECT new dev.teamboard.org.dto.MemberResponse(u.id, u.email, u.displayName, m.role, m.joinedAt)
            FROM Membership m
            JOIN m.user u
            WHERE m.id.orgId = :orgId
            ORDER BY m.joinedAt ASC
            """)
    List<MemberResponse> findAllMembersForOrg(UUID orgId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Membership m WHERE m.id.orgId = :orgId")
    List<Membership> findAllByOrgIdForUpdate(UUID orgId);
}
