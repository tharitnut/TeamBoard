package dev.teamboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.teamboard.common.ApiException;
import dev.teamboard.common.ErrorCode;
import dev.teamboard.support.DatabaseSafetyGuard;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TeamboardApiApplicationTests.TestSupportController.class)
class TeamboardApiApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void guardDatabase() {
        DatabaseSafetyGuard.assertSeparateTestDatabase(environment);
    }

    @Test
    void contextLoadsAndFlywayMigrated() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success = true", Integer.class);
        assertThat(count).isNotNull().isGreaterThanOrEqualTo(1);
    }

    @Test
    void actuatorHealthAndOpenApiDocsArePublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth").exists());
    }

    @Test
    @WithMockUser
    void apiExceptionRenderedAsProblemDetailWithCode() throws Exception {
        mockMvc.perform(get("/test-support/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Sample not found"));
    }

    @Test
    @WithMockUser
    void validationErrorIncludesFieldErrors() throws Exception {
        mockMvc.perform(post("/test-support/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @RestController
    static class TestSupportController {

        record SampleRequest(@NotBlank String name) {
        }

        @GetMapping("/test-support/not-found")
        String notFound() {
            throw new ApiException(ErrorCode.NOT_FOUND, "Sample not found");
        }

        @PostMapping("/test-support/validate")
        String validate(@Valid @RequestBody SampleRequest req) {
            return req.name();
        }
    }
}
