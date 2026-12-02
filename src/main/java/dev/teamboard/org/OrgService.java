package dev.teamboard.org;

import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.org.dto.CreateOrgRequest;
import dev.teamboard.org.dto.OrgResponse;
import dev.teamboard.org.dto.UpdateOrgRequest;
import dev.teamboard.user.User;
import dev.teamboard.user.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrgService {

    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;

    public OrgService(
            OrganizationRepository organizationRepository,
            MembershipRepository membershipRepository,
            UserRepository userRepository) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public OrgResponse createOrg(UUID userId, CreateOrgRequest request) {
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED, "User not found"));
        Organization org = organizationRepository.saveAndFlush(new Organization(request.name(), userId));
        membershipRepository.saveAndFlush(new Membership(org, creator, Role.OWNER));
        return new OrgResponse(org.getId(), org.getName(), Role.OWNER, org.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<OrgResponse> listMyOrgs(UUID userId) {
        return organizationRepository.findAllOrgsForUser(userId);
    }

    @Transactional(readOnly = true)
    public OrgResponse getOrg(UUID orgId, UUID userId) {
        return organizationRepository.findOrgForUser(orgId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Organization not found"));
    }

    @Transactional
    public OrgResponse updateOrg(UUID orgId, UpdateOrgRequest request) {
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Organization not found"));
        org.rename(request.name());
        return new OrgResponse(org.getId(), org.getName(), Role.OWNER, org.getCreatedAt());
    }

    @Transactional
    public void deleteOrg(UUID orgId) {
        organizationRepository.deleteById(orgId);
    }
}
