package dev.teamboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.teamboard.comment.Comment;
import dev.teamboard.comment.CommentRepository;
import dev.teamboard.org.MembershipRepository;
import dev.teamboard.org.Organization;
import dev.teamboard.org.OrganizationRepository;
import dev.teamboard.org.Role;
import dev.teamboard.project.Project;
import dev.teamboard.project.ProjectRepository;
import dev.teamboard.support.DatabaseSafetyGuard;
import dev.teamboard.support.TestData;
import dev.teamboard.task.Task;
import dev.teamboard.task.TaskPriority;
import dev.teamboard.task.TaskRepository;
import dev.teamboard.task.TaskStatus;
import dev.teamboard.user.User;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
class TenantIsolationTest {

    private static final String SUFFIX = "-" + UUID.randomUUID().toString().substring(0, 8) + "@iso.test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Environment environment;

    @Autowired
    private TestData testData;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private CommentRepository commentRepository;

    @BeforeEach
    void setUp() {
        DatabaseSafetyGuard.assertSeparateTestDatabase(environment);
        testData.cleanupByEmailSuffix(SUFFIX);
    }

    @AfterEach
    void tearDown() {
        testData.cleanupByEmailSuffix(SUFFIX);
    }

    enum PathScope {
        ORG_A_PATH,
        ORG_B_PATH_WITH_ORG_A_IDS
    }

    static Stream<Arguments> isolationCases() {
        return Stream.of(
                // Using Org A's orgId directly (non-member -> 404)
                Arguments.of("GET", "/api/v1/orgs/{orgId}", null, PathScope.ORG_A_PATH),
                Arguments.of("PATCH", "/api/v1/orgs/{orgId}", "{\"name\":\"Hijacked\"}", PathScope.ORG_A_PATH),
                Arguments.of("DELETE", "/api/v1/orgs/{orgId}", null, PathScope.ORG_A_PATH),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/members", null, PathScope.ORG_A_PATH),
                Arguments.of("POST", "/api/v1/orgs/{orgId}/members", "{\"email\":\"x@iso.test\",\"role\":\"MEMBER\"}", PathScope.ORG_A_PATH),
                Arguments.of("PATCH", "/api/v1/orgs/{orgId}/members/{memberId}", "{\"role\":\"ADMIN\"}", PathScope.ORG_A_PATH),
                Arguments.of("DELETE", "/api/v1/orgs/{orgId}/members/{memberId}", null, PathScope.ORG_A_PATH),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/projects", null, PathScope.ORG_A_PATH),
                Arguments.of("POST", "/api/v1/orgs/{orgId}/projects", "{\"name\":\"Hijacked\"}", PathScope.ORG_A_PATH),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/projects/{projectId}", null, PathScope.ORG_A_PATH),
                Arguments.of("PATCH", "/api/v1/orgs/{orgId}/projects/{projectId}", "{\"name\":\"Hijacked\"}", PathScope.ORG_A_PATH),
                Arguments.of("DELETE", "/api/v1/orgs/{orgId}/projects/{projectId}", null, PathScope.ORG_A_PATH),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/projects/{projectId}/tasks", null, PathScope.ORG_A_PATH),
                Arguments.of("POST", "/api/v1/orgs/{orgId}/projects/{projectId}/tasks", "{\"title\":\"Hijacked\"}", PathScope.ORG_A_PATH),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/tasks/{taskId}", null, PathScope.ORG_A_PATH),
                Arguments.of("PATCH", "/api/v1/orgs/{orgId}/tasks/{taskId}", "{\"version\":0,\"title\":\"Hijacked\"}", PathScope.ORG_A_PATH),
                Arguments.of("DELETE", "/api/v1/orgs/{orgId}/tasks/{taskId}", null, PathScope.ORG_A_PATH),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/tasks/{taskId}/comments", null, PathScope.ORG_A_PATH),
                Arguments.of("POST", "/api/v1/orgs/{orgId}/tasks/{taskId}/comments", "{\"body\":\"Hijacked\"}", PathScope.ORG_A_PATH),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/audit", null, PathScope.ORG_A_PATH),
                // Using Org B's orgId (user B IS OWNER) with Org A's resource IDs -> 404
                Arguments.of("PATCH", "/api/v1/orgs/{orgId}/members/{memberId}", "{\"role\":\"ADMIN\"}", PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("DELETE", "/api/v1/orgs/{orgId}/members/{memberId}", null, PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/projects/{projectId}", null, PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("PATCH", "/api/v1/orgs/{orgId}/projects/{projectId}", "{\"name\":\"Hijacked\"}", PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("DELETE", "/api/v1/orgs/{orgId}/projects/{projectId}", null, PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/projects/{projectId}/tasks", null, PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("POST", "/api/v1/orgs/{orgId}/projects/{projectId}/tasks", "{\"title\":\"Hijacked\"}", PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/tasks/{taskId}", null, PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("PATCH", "/api/v1/orgs/{orgId}/tasks/{taskId}", "{\"version\":0,\"title\":\"Hijacked\"}", PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("DELETE", "/api/v1/orgs/{orgId}/tasks/{taskId}", null, PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("GET", "/api/v1/orgs/{orgId}/tasks/{taskId}/comments", null, PathScope.ORG_B_PATH_WITH_ORG_A_IDS),
                Arguments.of("POST", "/api/v1/orgs/{orgId}/tasks/{taskId}/comments", "{\"body\":\"Hijacked\"}", PathScope.ORG_B_PATH_WITH_ORG_A_IDS));
    }

    @ParameterizedTest(name = "{0} {1} ({3}) -> 404")
    @MethodSource("isolationCases")
    void userBCannotAccessOrMutateOrgAResources(
            String method,
            String pathTemplate,
            String body,
            PathScope scope) throws Exception {
        User userA = testData.createUser("usera" + SUFFIX, "User A");
        User memberA = testData.createUser("membera" + SUFFIX, "Member A");
        User userB = testData.createUser("userb" + SUFFIX, "User B");

        Organization orgA = testData.createOrg("Org A", userA);
        testData.addMember(orgA, memberA, Role.MEMBER);
        Organization orgB = testData.createOrg("Org B", userB);

        Project projA = projectRepository.saveAndFlush(new Project(orgA.getId(), "Proj A", null));
        Task taskA = taskRepository.saveAndFlush(new Task(
                orgA.getId(), projA, "Task A", null, TaskStatus.TODO, TaskPriority.MEDIUM, memberA, null, userA.getId()));
        commentRepository.saveAndFlush(new Comment(orgA.getId(), taskA.getId(), userA, "Org A comment"));

        UUID pathOrgId = scope == PathScope.ORG_A_PATH ? orgA.getId() : orgB.getId();
        String url = pathTemplate
                .replace("{orgId}", pathOrgId.toString())
                .replace("{memberId}", memberA.getId().toString())
                .replace("{projectId}", projA.getId().toString())
                .replace("{taskId}", taskA.getId().toString());

        MockHttpServletRequestBuilder req = switch (method) {
            case "GET" -> get(url);
            case "POST" -> post(url);
            case "PATCH" -> patch(url);
            case "DELETE" -> delete(url);
            default -> throw new IllegalArgumentException("Unsupported method: " + method);
        };
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        mockMvc.perform(req.header("Authorization", "Bearer " + testData.tokenFor(userB)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // Verify Org A state is untouched
        assertThat(organizationRepository.findById(orgA.getId())).get()
                .extracting(Organization::getName).isEqualTo("Org A");
        assertThat(membershipRepository.findByIdOrgIdAndIdUserId(orgA.getId(), memberA.getId())).get()
                .extracting(m -> m.getRole()).isEqualTo(Role.MEMBER);
        assertThat(projectRepository.findByIdAndOrgId(projA.getId(), orgA.getId())).get()
                .satisfies(p -> {
                    assertThat(p.getName()).isEqualTo("Proj A");
                    assertThat(p.isArchived()).isFalse();
                });
        assertThat(taskRepository.findByIdAndOrgId(taskA.getId(), orgA.getId())).get()
                .satisfies(t -> {
                    assertThat(t.getTitle()).isEqualTo("Task A");
                    assertThat(t.getVersion()).isZero();
                });
    }
}
