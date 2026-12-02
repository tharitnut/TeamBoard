package dev.teamboard.org;

import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component("orgAccess")
public class OrgAccess {

    private final MembershipRepository membershipRepository;

    public OrgAccess(MembershipRepository membershipRepository) {
        this.membershipRepository = membershipRepository;
    }

    @Transactional(readOnly = true)
    public boolean hasRole(UUID orgId, String requiredRole) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        UUID userId = UUID.fromString(jwt.getSubject());
        Membership membership = membershipRepository.findByIdOrgIdAndIdUserId(orgId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Organization not found"));
        return membership.getRole().isAtLeast(Role.valueOf(requiredRole));
    }
}
