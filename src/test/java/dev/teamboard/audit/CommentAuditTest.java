package dev.teamboard.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.teamboard.org.Organization;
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
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CommentAuditTest {

    private static final String SUFFIX = "-" + UUID.randomUUID().toString().substring(0, 8) + "@audit.test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Environment environment;

    @Autowired
    private TestData testData;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        DatabaseSafetyGuard.assertSeparateTestDatabase(environment);
        testData.cleanupByEmailSuffix(SUFFIX);
    }

    @AfterEach
    void tearDown() {
        testData.cleanupByEmailSuffix(SUFFIX);
    }

    @Test
    void commentsOrderedAscViewerReadOnlyAndDeletedTaskComments404() throws Exception {
        User member = testData.createUser("cm-member" + SUFFIX, "Member");
        User viewer = testData.createUser("cm-viewer" + SUFFIX, "Viewer");
        Organization org = testData.createOrg("Comment Org", member);
        testData.addMember(org, viewer, Role.VIEWER);
        Project project = projectRepository.saveAndFlush(new Project(org.getId(), "Board", null));
        Task task = taskRepository.saveAndFlush(new Task(
                org.getId(), project, "Discuss", null, TaskStatus.TODO, TaskPriority.MEDIUM, null, null, member.getId()));

        String memberToken = testData.tokenFor(member);
        String viewerToken = testData.tokenFor(viewer);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/orgs/{orgId}/tasks/{taskId}/comments", org.getId(), task.getId()))
                .andExpect(status().isUnauthorized());

        // VIEWER cannot post -> 403
        mockMvc.perform(post("/api/v1/orgs/{orgId}/tasks/{taskId}/comments", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Blocked\"}"))
                .andExpect(status().isForbidden());

        // Validation: blank body -> 400
        mockMvc.perform(post("/api/v1/orgs/{orgId}/tasks/{taskId}/comments", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // MEMBER posts two comments
        String secretBody = "First secret comment text";
        mockMvc.perform(post("/api/v1/orgs/{orgId}/tasks/{taskId}/comments", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("body", secretBody))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value(secretBody));

        mockMvc.perform(post("/api/v1/orgs/{orgId}/tasks/{taskId}/comments", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Second comment\"}"))
                .andExpect(status().isCreated());

        // VIEWER reads in createdAt asc order
        mockMvc.perform(get("/api/v1/orgs/{orgId}/tasks/{taskId}/comments", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[0].body").value(secretBody))
                .andExpect(jsonPath("$.items[1].body").value("Second comment"));

        // Comment audit stores length, never full comment text
        String changesJson = jdbcTemplate.queryForObject(
                "SELECT changes::text FROM audit_log WHERE org_id = ? AND action = 'COMMENT_ADDED' ORDER BY id ASC LIMIT 1",
                String.class,
                org.getId());
        assertThat(changesJson).contains("bodyLength").doesNotContain(secretBody);

        // Soft-delete task -> comments return 404
        mockMvc.perform(delete("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/orgs/{orgId}/tasks/{taskId}/comments", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void taskStatusUpdateWritesExactDiffFailedUpdateWritesNoneAndAuditRbac() throws Exception {
        User admin = testData.createUser("aud-admin" + SUFFIX, "Admin");
        User member = testData.createUser("aud-member" + SUFFIX, "Member");
        User outsider = testData.createUser("aud-outsider" + SUFFIX, "Outsider");

        Organization org = testData.createOrg("Audit Org", admin);
        testData.addMember(org, member, Role.MEMBER);
        testData.createOrg("Other Org", outsider);

        Project project = projectRepository.saveAndFlush(new Project(org.getId(), "Audit Proj", null));
        Task task = taskRepository.saveAndFlush(new Task(
                org.getId(), project, "Fix bug", null, TaskStatus.TODO, TaskPriority.MEDIUM, null, null, member.getId()));

        String adminToken = testData.tokenFor(admin);
        String memberToken = testData.tokenFor(member);
        String outsiderToken = testData.tokenFor(outsider);

        // Update status TODO -> DONE (writes 1 audit row)
        mockMvc.perform(patch("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":\"DONE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));

        // Failed update (stale version 0 -> 409) writes NO audit row
        mockMvc.perform(patch("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":\"TODO\"}"))
                .andExpect(status().isConflict());

        // Failed update (validation error -> 400) writes NO audit row
        mockMvc.perform(patch("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), task.getId())
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"title\":\"   \"}"))
                .andExpect(status().isBadRequest());

        // MEMBER -> 403 on audit endpoint
        mockMvc.perform(get("/api/v1/orgs/{orgId}/audit", org.getId())
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // Outsider -> 404 on audit endpoint
        mockMvc.perform(get("/api/v1/orgs/{orgId}/audit", org.getId())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());

        // ADMIN -> 200 and sees exactly 1 TASK_UPDATED row with {"status":{"from":"TODO","to":"DONE"}}
        MvcResult auditResult = mockMvc.perform(get("/api/v1/orgs/{orgId}/audit", org.getId())
                        .param("entityType", "TASK")
                        .param("entityId", task.getId().toString())
                        .param("actorId", member.getId().toString())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andReturn();

        JsonNode item = objectMapper.readTree(auditResult.getResponse().getContentAsString())
                .get("items").get(0);
        assertThat(item.get("action").asText()).isEqualTo("TASK_UPDATED");
        assertThat(item.get("changes").get("status").get("from").asText()).isEqualTo("TODO");
        assertThat(item.get("changes").get("status").get("to").asText()).isEqualTo("DONE");
    }
}
