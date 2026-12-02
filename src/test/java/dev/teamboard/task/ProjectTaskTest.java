package dev.teamboard.task;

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
import dev.teamboard.user.User;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProjectTaskTest {

    private static final String SUFFIX = "-" + java.util.UUID.randomUUID().toString().substring(0, 8) + "@task.test";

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
    private EntityManagerFactory entityManagerFactory;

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
    void projectCrudRolesDuplicateNameAndArchive() throws Exception {
        User admin = testData.createUser("proj-admin" + SUFFIX, "Admin");
        User member = testData.createUser("proj-member" + SUFFIX, "Member");
        Organization org = testData.createOrg("Proj Org", admin);
        testData.addMember(org, member, Role.MEMBER);

        String adminToken = testData.tokenFor(admin);
        String memberToken = testData.tokenFor(member);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects", org.getId()))
                .andExpect(status().isUnauthorized());

        // MEMBER cannot create project -> 403
        mockMvc.perform(post("/api/v1/orgs/{orgId}/projects", org.getId())
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alpha\"}"))
                .andExpect(status().isForbidden());

        // ADMIN creates project -> 201
        MvcResult created = mockMvc.perform(post("/api/v1/orgs/{orgId}/projects", org.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alpha\",\"description\":\"First\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Alpha"))
                .andExpect(jsonPath("$.archived").value(false))
                .andReturn();
        String projectId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        // Duplicate name in same org -> 409 NAME_TAKEN
        mockMvc.perform(post("/api/v1/orgs/{orgId}/projects", org.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alpha\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NAME_TAKEN"));

        // MEMBER can list/get -> 200
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}", org.getId(), projectId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alpha"));

        // ADMIN archives project -> 204
        mockMvc.perform(delete("/api/v1/orgs/{orgId}/projects/{projectId}", org.getId(), projectId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects?archived=true", org.getId())
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].archived").value(true));
    }

    @Test
    void crossOrgProjectAndTaskIdsReturn404AndAssigneeMustBeOrgMember() throws Exception {
        User alice = testData.createUser("alice" + SUFFIX, "Alice");
        User bob = testData.createUser("bob" + SUFFIX, "Bob");

        Organization orgA = testData.createOrg("Org A", alice);
        Organization orgB = testData.createOrg("Org B", bob);
        Project projA = projectRepository.saveAndFlush(new Project(orgA.getId(), "Secret Proj", null));
        Task taskA = taskRepository.saveAndFlush(
                new Task(orgA.getId(), projA, "Secret Task", null, null, null, alice, null, alice.getId()));

        String bobToken = testData.tokenFor(bob);
        String aliceToken = testData.tokenFor(alice);

        // Bob is OWNER of Org B, uses Org A's projectId/taskId under Org B path -> 404
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}", orgB.getId(), projA.getId())
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/orgs/{orgId}/tasks/{taskId}", orgB.getId(), taskA.getId())
                        .header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNotFound());

        // Assigning Bob (not in Org A) to a task in Org A -> 422 ASSIGNEE_NOT_MEMBER
        mockMvc.perform(post("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", orgA.getId(), projA.getId())
                        .header("Authorization", "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Bad assignee",
                                "assigneeId", bob.getId().toString()))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ASSIGNEE_NOT_MEMBER"));
    }

    @Test
    void optimisticLockingSoftDeleteAndViewerReadOnly() throws Exception {
        User member = testData.createUser("task-member" + SUFFIX, "Member");
        User viewer = testData.createUser("task-viewer" + SUFFIX, "Viewer");
        Organization org = testData.createOrg("Task Org", member);
        testData.addMember(org, viewer, Role.VIEWER);
        Project project = projectRepository.saveAndFlush(new Project(org.getId(), "Board", null));

        String memberToken = testData.tokenFor(member);
        String viewerToken = testData.tokenFor(viewer);

        // VIEWER cannot create task -> 403
        mockMvc.perform(post("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Blocked\"}"))
                .andExpect(status().isForbidden());

        // Create task -> version 0
        MvcResult created = mockMvc.perform(
                        post("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                                .header("Authorization", "Bearer " + memberToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"title\":\"Initial\",\"priority\":\"HIGH\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(0))
                .andReturn();
        JsonNode taskJson = objectMapper.readTree(created.getResponse().getContentAsString());
        String taskId = taskJson.get("id").asText();

        // Missing version in PATCH -> 400 VALIDATION_ERROR
        mockMvc.perform(patch("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), taskId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"No version\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // First PATCH with version 0 -> 200 (version becomes 1)
        mockMvc.perform(patch("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), taskId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.version").value(1));

        // Second PATCH with stale version 0 -> 409 VERSION_CONFLICT
        mockMvc.perform(patch("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), taskId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"title\":\"Stale\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        // Soft delete -> 204, then GET/PATCH return 404 and list is empty
        mockMvc.perform(delete("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), taskId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), taskId)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/orgs/{orgId}/tasks/{taskId}", org.getId(), taskId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"title\":\"After delete\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void filtersPaginationSortWhitelistAndBoundedSqlQueriesFor20Tasks() throws Exception {
        User owner = testData.createUser("perf-owner" + SUFFIX, "Owner");
        User dev = testData.createUser("perf-dev" + SUFFIX, "Dev");
        Organization org = testData.createOrg("Perf Org", owner);
        testData.addMember(org, dev, Role.MEMBER);
        Project project = projectRepository.saveAndFlush(new Project(org.getId(), "Perf Project", null));

        for (int i = 0; i < 18; i++) {
            taskRepository.save(new Task(
                    org.getId(),
                    project,
                    "Regular task " + i,
                    "Normal desc",
                    TaskStatus.TODO,
                    TaskPriority.MEDIUM,
                    dev,
                    LocalDate.of(2026, 12, 10),
                    owner.getId()));
        }
        taskRepository.save(new Task(
                org.getId(),
                project,
                "100% _special_ match",
                "Important",
                TaskStatus.IN_PROGRESS,
                TaskPriority.HIGH,
                owner,
                LocalDate.of(2026, 12, 5),
                owner.getId()));
        taskRepository.save(new Task(
                org.getId(),
                project,
                "Finished item",
                "Done",
                TaskStatus.DONE,
                TaskPriority.LOW,
                owner,
                LocalDate.of(2026, 12, 1),
                owner.getId()));
        taskRepository.flush();

        String token = testData.tokenFor(owner);

        // Search q with % and _ literal characters
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .param("q", "100% _special_")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].title").value("100% _special_ match"));

        // includeDone=false excludes DONE task (19 instead of 20)
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .param("includeDone", "false")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(19));

        // Oversize page capped at 100
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .param("size", "100000")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));

        // Bad sort property -> 400 VALIDATION_ERROR
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .param("sort", "password,asc")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Bad enum filter -> 400 VALIDATION_ERROR (not 500)
        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .param("status", "INVALID_STATUS")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("status"));

        // N+1 check: 20 tasks with assignees must run in bounded constant SQL statements
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        mockMvc.perform(get("/api/v1/orgs/{orgId}/projects/{projectId}/tasks", org.getId(), project.getId())
                        .param("size", "20")
                        .param("sort", "dueDate,asc")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(20));

        long statements = stats.getPrepareStatementCount();
        assertThat(statements).isLessThanOrEqualTo(5L);
    }
}
