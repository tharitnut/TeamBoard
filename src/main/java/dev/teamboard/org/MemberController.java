package dev.teamboard.org;

import dev.teamboard.org.dto.AddMemberRequest;
import dev.teamboard.org.dto.MemberResponse;
import dev.teamboard.org.dto.UpdateMemberRoleRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orgs/{orgId}/members")
public class MemberController {

    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public List<MemberResponse> listMembers(@PathVariable UUID orgId) {
        return memberService.listMembers(orgId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'ADMIN')")
    public MemberResponse addMember(
            @PathVariable UUID orgId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AddMemberRequest request) {
        return memberService.addMember(orgId, UUID.fromString(jwt.getSubject()), request);
    }

    @PatchMapping("/{userId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'OWNER')")
    public MemberResponse updateRole(
            @PathVariable UUID orgId,
            @PathVariable UUID userId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateMemberRoleRequest request) {
        return memberService.updateRole(orgId, UUID.fromString(jwt.getSubject()), userId, request);
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'ADMIN')")
    public void removeMember(
            @PathVariable UUID orgId,
            @PathVariable UUID userId,
            @AuthenticationPrincipal Jwt jwt) {
        memberService.removeMember(orgId, UUID.fromString(jwt.getSubject()), userId);
    }
}
