package dev.teamboard.project;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    Optional<Project> findByIdAndOrgId(UUID id, UUID orgId);

    boolean existsByIdAndOrgId(UUID id, UUID orgId);

    List<Project> findAllByOrgIdOrderByCreatedAtAsc(UUID orgId);

    List<Project> findAllByOrgIdAndArchivedOrderByCreatedAtAsc(UUID orgId, boolean archived);

    boolean existsByOrgIdAndName(UUID orgId, String name);
}
