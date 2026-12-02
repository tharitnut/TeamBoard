package dev.teamboard.org;

import dev.teamboard.org.dto.CreateOrgRequest;
import dev.teamboard.org.dto.OrgResponse;
import dev.teamboard.org.dto.UpdateOrgRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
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

@Tag(name = "Organizations", description = "Organization lifecycle")
@ApiResponses({
    @ApiResponse(responseCode = "401", description = "Unauthenticated", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "403", description = "Forbidden", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(responseCode = "404", description = "Not found", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
})
@RestController
@RequestMapping("/api/v1/orgs")
public class OrgController {

    private final OrgService orgService;

    public OrgController(OrgService orgService) {
        this.orgService = orgService;
    }

    @Operation(summary = "Create an organization (caller becomes OWNER)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrgResponse createOrg(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateOrgRequest request) {
        return orgService.createOrg(UUID.fromString(jwt.getSubject()), request);
    }

    @Operation(summary = "List organizations the caller belongs to")
    @GetMapping
    public List<OrgResponse> listMyOrgs(@AuthenticationPrincipal Jwt jwt) {
        return orgService.listMyOrgs(UUID.fromString(jwt.getSubject()));
    }

    @Operation(summary = "Get organization details")
    @GetMapping("/{orgId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'VIEWER')")
    public OrgResponse getOrg(@PathVariable UUID orgId, @AuthenticationPrincipal Jwt jwt) {
        return orgService.getOrg(orgId, UUID.fromString(jwt.getSubject()));
    }

    @Operation(summary = "Rename an organization (OWNER only)")
    @PatchMapping("/{orgId}")
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'OWNER')")
    public OrgResponse updateOrg(@PathVariable UUID orgId, @Valid @RequestBody UpdateOrgRequest request) {
        return orgService.updateOrg(orgId, request);
    }

    @Operation(summary = "Delete an organization (OWNER only)")
    @DeleteMapping("/{orgId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@orgAccess.hasRole(#orgId, 'OWNER')")
    public void deleteOrg(@PathVariable UUID orgId) {
        orgService.deleteOrg(orgId);
    }
}
