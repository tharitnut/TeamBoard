package dev.teamboard.org;

import dev.teamboard.audit.AuditService;
import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.org.dto.AddMemberRequest;
import dev.teamboard.org.dto.MemberResponse;
import dev.teamboard.org.dto.UpdateMemberRoleRequest;
import dev.teamboard.user.User;
import dev.teamboard.user.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberService {

    private final MembershipRepository membershipRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public MemberService(
            MembershipRepository membershipRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.membershipRepository = membershipRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<MemberResponse> listMembers(UUID orgId) {
        return membershipRepository.findAllMembersForOrg(orgId);
    }

    @Transactional
    public MemberResponse addMember(UUID orgId, UUID actorId, AddMemberRequest request) {
        Membership actor = membershipRepository.findByIdOrgIdAndIdUserId(orgId, actorId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Organization not found"));
        if (request.role() == Role.OWNER && actor.getRole() != Role.OWNER) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Only OWNER can grant OWNER role");
        }

        User target = userRepository.findByEmail(User.normalizeEmail(request.email()))
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "User not found"));
        if (membershipRepository.existsByIdOrgIdAndIdUserId(orgId, target.getId())) {
            throw new ApiException(ErrorCode.ALREADY_MEMBER, "User is already a member of this organization");
        }

        Organization org = organizationRepository.getReferenceById(orgId);
        Membership saved;
        try {
            saved = membershipRepository.saveAndFlush(new Membership(org, target, request.role()));
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(ErrorCode.ALREADY_MEMBER, "User is already a member of this organization");
        }
        auditService.record(
                orgId,
                actorId,
                "MEMBERSHIP",
                target.getId(),
                "MEMBER_ADDED",
                Map.of("role", AuditService.change(null, saved.getRole().name())));
        return new MemberResponse(
                target.getId(), target.getEmail(), target.getDisplayName(), saved.getRole(), saved.getJoinedAt());
    }

    @Transactional
    public MemberResponse updateRole(UUID orgId, UUID actorId, UUID targetUserId, UpdateMemberRoleRequest request) {
        List<Membership> locked = membershipRepository.findAllByOrgIdForUpdate(orgId);
        Membership target = findMember(locked, targetUserId);

        if (target.getRole() == Role.OWNER && request.role() != Role.OWNER && countOwners(locked) <= 1) {
            throw new ApiException(ErrorCode.LAST_OWNER, "Organization must keep at least one OWNER");
        }

        Role previousRole = target.getRole();
        target.changeRole(request.role());
        if (previousRole != request.role()) {
            auditService.record(
                    orgId,
                    actorId,
                    "MEMBERSHIP",
                    targetUserId,
                    "MEMBER_ROLE_CHANGED",
                    Map.of("role", AuditService.change(previousRole.name(), request.role().name())));
        }
        User user = target.getUser();
        return new MemberResponse(
                user.getId(), user.getEmail(), user.getDisplayName(), target.getRole(), target.getJoinedAt());
    }

    @Transactional
    public void removeMember(UUID orgId, UUID actorId, UUID targetUserId) {
        List<Membership> locked = membershipRepository.findAllByOrgIdForUpdate(orgId);
        Membership actor = findMember(locked, actorId);
        Membership target = findMember(locked, targetUserId);

        if (target.getRole() == Role.OWNER && actor.getRole() != Role.OWNER) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Only OWNER can remove an OWNER");
        }
        if (target.getRole() == Role.OWNER && countOwners(locked) <= 1) {
            throw new ApiException(ErrorCode.LAST_OWNER, "Organization must keep at least one OWNER");
        }

        Role previousRole = target.getRole();
        membershipRepository.delete(target);
        auditService.record(
                orgId,
                actorId,
                "MEMBERSHIP",
                targetUserId,
                "MEMBER_REMOVED",
                Map.of("role", AuditService.change(previousRole.name(), null)));
    }

    private static Membership findMember(List<Membership> memberships, UUID userId) {
        return memberships.stream()
                .filter(m -> m.getUserId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Member not found"));
    }

    private static long countOwners(List<Membership> memberships) {
        return memberships.stream().filter(m -> m.getRole() == Role.OWNER).count();
    }
}
