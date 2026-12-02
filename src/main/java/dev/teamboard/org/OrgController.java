package dev.teamboard.org;

import dev.teamboard.org.dto.CreateOrgRequest;
import dev.teamboard.org.dto.OrgResponse;
import dev.teamboard.org.dto.UpdateOrgRequest;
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
@RequestMapping("/api/v1/orgs")
public class OrgController {

    private final OrgService orgService;

    public OrgController(OrgService orgService) {
        this.orgService = orgService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrgResponse createOrg(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateOrgRequest request) {
        return orgService.createOrg(UUID.fromString(jwt.getSubject()), request);
    }

    @GetMapping
    public List<OrgResponse> listMyOrgs(@AuthenticationPrincipal Jwt jwt) {
        return orgService.listMyOrgs(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{orgId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public OrgResponse getOrg(@PathVariable UUID orgId, @AuthenticationPrincipal Jwt jwt) {
        return orgService.getOrg(orgId, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/{orgId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'OWNER')")
    public OrgResponse updateOrg(@PathVariable UUID orgId, @Valid @RequestBody UpdateOrgRequest request) {
        return orgService.updateOrg(orgId, request);
    }

    @DeleteMapping("/{orgId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'OWNER')")
    public void deleteOrg(@PathVariable UUID orgId) {
        orgService.deleteOrg(orgId);
    }
}
