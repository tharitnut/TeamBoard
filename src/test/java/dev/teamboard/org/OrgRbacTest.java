package dev.teamboard.org;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.org.dto.UpdateMemberRoleRequest;
import dev.teamboard.support.DatabaseSafetyGuard;
import dev.teamboard.support.TestData;
import dev.teamboard.user.User;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrgRbacTest {

    private static final String SUFFIX = "-" + UUID.randomUUID().toString().substring(0, 8) + "@rbac.test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Environment environment;

    @Autowired
    private TestData testData;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private MemberService memberService;

    @BeforeEach
    void setUp() {
        DatabaseSafetyGuard.assertSeparateTestDatabase(environment);
        testData.cleanupByEmailSuffix(SUFFIX);
    }

    @AfterEach
    void tearDown() {
        testData.cleanupByEmailSuffix(SUFFIX);
    }

    enum ActorKind {
        OWNER, ADMIN, MEMBER, VIEWER, OUTSIDER
    }

    static Stream<Arguments> rbacMatrix() {
        return Stream.of(
                // GET /orgs/{orgId}
                Arguments.of("GET_ORG", ActorKind.OWNER, 200),
                Arguments.of("GET_ORG", ActorKind.ADMIN, 200),
                Arguments.of("GET_ORG", ActorKind.MEMBER, 200),
                Arguments.of("GET_ORG", ActorKind.VIEWER, 200),
                Arguments.of("GET_ORG", ActorKind.OUTSIDER, 404),
                // PATCH /orgs/{orgId}
                Arguments.of("PATCH_ORG", ActorKind.OWNER, 200),
                Arguments.of("PATCH_ORG", ActorKind.ADMIN, 403),
                Arguments.of("PATCH_ORG", ActorKind.MEMBER, 403),
                Arguments.of("PATCH_ORG", ActorKind.VIEWER, 403),
                Arguments.of("PATCH_ORG", ActorKind.OUTSIDER, 404),
                // DELETE /orgs/{orgId}
                Arguments.of("DELETE_ORG", ActorKind.OWNER, 204),
                Arguments.of("DELETE_ORG", ActorKind.ADMIN, 403),
                Arguments.of("DELETE_ORG", ActorKind.MEMBER, 403),
                Arguments.of("DELETE_ORG", ActorKind.VIEWER, 403),
                Arguments.of("DELETE_ORG", ActorKind.OUTSIDER, 404),
                // GET /orgs/{orgId}/members
                Arguments.of("LIST_MEMBERS", ActorKind.OWNER, 200),
                Arguments.of("LIST_MEMBERS", ActorKind.ADMIN, 200),
                Arguments.of("LIST_MEMBERS", ActorKind.MEMBER, 200),
                Arguments.of("LIST_MEMBERS", ActorKind.VIEWER, 200),
                Arguments.of("LIST_MEMBERS", ActorKind.OUTSIDER, 404),
                // POST /orgs/{orgId}/members (MEMBER role)
                Arguments.of("ADD_MEMBER", ActorKind.OWNER, 201),
                Arguments.of("ADD_MEMBER", ActorKind.ADMIN, 201),
                Arguments.of("ADD_MEMBER", ActorKind.MEMBER, 403),
                Arguments.of("ADD_MEMBER", ActorKind.VIEWER, 403),
                Arguments.of("ADD_MEMBER", ActorKind.OUTSIDER, 404),
                // POST /orgs/{orgId}/members (OWNER role)
                Arguments.of("ADD_OWNER", ActorKind.OWNER, 201),
                Arguments.of("ADD_OWNER", ActorKind.ADMIN, 403),
                Arguments.of("ADD_OWNER", ActorKind.MEMBER, 403),
                Arguments.of("ADD_OWNER", ActorKind.VIEWER, 403),
                Arguments.of("ADD_OWNER", ActorKind.OUTSIDER, 404),
                // PATCH /orgs/{orgId}/members/{userId}
                Arguments.of("PATCH_MEMBER", ActorKind.OWNER, 200),
                Arguments.of("PATCH_MEMBER", ActorKind.ADMIN, 403),
                Arguments.of("PATCH_MEMBER", ActorKind.MEMBER, 403),
                Arguments.of("PATCH_MEMBER", ActorKind.VIEWER, 403),
                Arguments.of("PATCH_MEMBER", ActorKind.OUTSIDER, 404),
                // DELETE /orgs/{orgId}/members/{viewerId}
                Arguments.of("DELETE_VIEWER", ActorKind.OWNER, 204),
                Arguments.of("DELETE_VIEWER", ActorKind.ADMIN, 204),
                Arguments.of("DELETE_VIEWER", ActorKind.MEMBER, 403),
                Arguments.of("DELETE_VIEWER", ActorKind.VIEWER, 403),
                Arguments.of("DELETE_VIEWER", ActorKind.OUTSIDER, 404),
                // DELETE /orgs/{orgId}/members/{owner2Id}
                Arguments.of("DELETE_OWNER", ActorKind.OWNER, 204),
                Arguments.of("DELETE_OWNER", ActorKind.ADMIN, 403));
    }

    @ParameterizedTest(name = "{0} as {1} -> {2}")
    @MethodSource("rbacMatrix")
    void roleEndpointMatrix(String action, ActorKind actorKind, int expectedStatus) throws Exception {
        User owner = testData.createUser("owner" + SUFFIX, "Owner");
        User owner2 = testData.createUser("owner2" + SUFFIX, "Owner 2");
        User admin = testData.createUser("admin" + SUFFIX, "Admin");
        User member = testData.createUser("member" + SUFFIX, "Member");
        User viewer = testData.createUser("viewer" + SUFFIX, "Viewer");
        User outsider = testData.createUser("outsider" + SUFFIX, "Outsider");
        User candidate = testData.createUser("candidate" + SUFFIX, "Candidate");

        Organization org = testData.createOrg("Acme Org", owner);
        testData.addMember(org, owner2, Role.OWNER);
        testData.addMember(org, admin, Role.ADMIN);
        testData.addMember(org, member, Role.MEMBER);
        testData.addMember(org, viewer, Role.VIEWER);
        testData.createOrg("Other Org", outsider);

        User actor = switch (actorKind) {
            case OWNER -> owner;
            case ADMIN -> admin;
            case MEMBER -> member;
            case VIEWER -> viewer;
            case OUTSIDER -> outsider;
        };
        String token = testData.tokenFor(actor);

        MockHttpServletRequestBuilder req = switch (action) {
            case "GET_ORG" -> get("/api/v1/orgs/{orgId}", org.getId());
            case "PATCH_ORG" -> patch("/api/v1/orgs/{orgId}", org.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("name", "Renamed Org")));
            case "DELETE_ORG" -> delete("/api/v1/orgs/{orgId}", org.getId());
            case "LIST_MEMBERS" -> get("/api/v1/orgs/{orgId}/members", org.getId());
            case "ADD_MEMBER" -> post("/api/v1/orgs/{orgId}/members", org.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", candidate.getEmail(), "role", "MEMBER")));
            case "ADD_OWNER" -> post("/api/v1/orgs/{orgId}/members", org.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("email", candidate.getEmail(), "role", "OWNER")));
            case "PATCH_MEMBER" -> patch("/api/v1/orgs/{orgId}/members/{userId}", org.getId(), member.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("role", "ADMIN")));
            case "DELETE_VIEWER" -> delete("/api/v1/orgs/{orgId}/members/{userId}", org.getId(), viewer.getId());
            case "DELETE_OWNER" -> delete("/api/v1/orgs/{orgId}/members/{userId}", org.getId(), owner2.getId());
            default -> throw new IllegalArgumentException("Unknown action: " + action);
        };

        mockMvc.perform(req.header("Authorization", "Bearer " + token))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void createAndListOrgsAndUnauthenticatedValidationChecks() throws Exception {
        User alice = testData.createUser("alice" + SUFFIX, "Alice");
        String token = testData.tokenFor(alice);

        mockMvc.perform(post("/api/v1/orgs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Team A\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(post("/api/v1/orgs")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/orgs")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Team A\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Team A"))
                .andExpect(jsonPath("$.role").value("OWNER"));

        mockMvc.perform(get("/api/v1/orgs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Team A"))
                .andExpect(jsonPath("$[0].role").value("OWNER"));
    }

    @Test
    void nonMemberAndRandomOrgIdReturnSame404AndDbRoleChangeAppliesImmediately() throws Exception {
        User owner = testData.createUser("owner-imm" + SUFFIX, "Owner");
        User bob = testData.createUser("bob-imm" + SUFFIX, "Bob");
        Organization org = testData.createOrg("Imm Org", owner);
        testData.addMember(org, bob, Role.VIEWER);

        String bobToken = testData.tokenFor(bob);

        // VIEWER cannot add members -> 403
        mockMvc.perform(post("/api/v1/orgs/{orgId}/members", org.getId())
                        .header("Authorization", "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody" + SUFFIX + "\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // Promote Bob to ADMIN directly in DB and reuse the EXACT SAME token -> 404 for unknown user email (proves ADMIN passed!)
        Membership bobMembership = membershipRepository.findByIdOrgIdAndIdUserId(org.getId(), bob.getId()).orElseThrow();
        bobMembership.changeRole(Role.ADMIN);
        membershipRepository.saveAndFlush(bobMembership);

        mockMvc.perform(post("/api/v1/orgs/{orgId}/members", org.getId())
                        .header("Authorization", "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody" + SUFFIX + "\",\"role\":\"MEMBER\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // Random non-existent orgId also returns 404 NOT_FOUND
        mockMvc.perform(get("/api/v1/orgs/{orgId}/members", UUID.randomUUID())
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void addingExistingMemberReturns409AlreadyMember() throws Exception {
        User owner = testData.createUser("dup-owner" + SUFFIX, "Owner");
        User member = testData.createUser("dup-member" + SUFFIX, "Member");
        Organization org = testData.createOrg("Dup Org", owner);
        testData.addMember(org, member, Role.MEMBER);

        mockMvc.perform(post("/api/v1/orgs/{orgId}/members", org.getId())
                        .header("Authorization", "Bearer " + testData.tokenFor(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", member.getEmail(), "role", "ADMIN"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_MEMBER"));
    }

    @Test
    void lastOwnerCannotBeDemotedOrRemoved() throws Exception {
        User owner = testData.createUser("last-owner" + SUFFIX, "Last Owner");
        Organization org = testData.createOrg("Solo Org", owner);
        String token = testData.tokenFor(owner);

        mockMvc.perform(patch("/api/v1/orgs/{orgId}/members/{userId}", org.getId(), owner.getId())
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER"));

        mockMvc.perform(delete("/api/v1/orgs/{orgId}/members/{userId}", org.getId(), owner.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_OWNER"));
    }

    @Test
    void concurrentDemotionOfTwoOwnersLeavesAtLeastOneOwner() throws Exception {
        User owner1 = testData.createUser("conc-owner1" + SUFFIX, "Owner 1");
        User owner2 = testData.createUser("conc-owner2" + SUFFIX, "Owner 2");
        Organization org = testData.createOrg("Concurrent Org", owner1);
        testData.addMember(org, owner2, Role.OWNER);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (UUID targetId : List.of(owner1.getId(), owner2.getId())) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        memberService.updateRole(org.getId(), owner1.getId(), targetId, new UpdateMemberRoleRequest(Role.ADMIN));
                        return "OK";
                    } catch (ApiException ex) {
                        return ex.getErrorCode().name();
                    }
                }));
            }

            ready.await();
            start.countDown();

            List<String> results = new ArrayList<>();
            for (Future<String> f : futures) {
                results.add(f.get());
            }

            assertThat(results).containsExactlyInAnyOrder("OK", ErrorCode.LAST_OWNER.name());
            long remainingOwners = membershipRepository.findAllMembersForOrg(org.getId()).stream()
                    .filter(m -> m.role() == Role.OWNER)
                    .count();
            assertThat(remainingOwners).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
