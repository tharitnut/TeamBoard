package dev.teamboard.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.teamboard.support.DatabaseSafetyGuard;
import dev.teamboard.user.User;
import dev.teamboard.user.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTest {

    private static final String SUFFIX = "-" + UUID.randomUUID().toString().substring(0, 8) + "@teamboard.test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtEncoder jwtEncoder;

    @BeforeEach
    void setUp() {
        DatabaseSafetyGuard.assertSeparateTestDatabase(environment);
        cleanTestUsers();
    }

    @AfterEach
    void tearDown() {
        cleanTestUsers();
    }

    private void cleanTestUsers() {
        jdbcTemplate.update("DELETE FROM users WHERE email LIKE ?", "%" + SUFFIX);
    }

    @Test
    void registerSuccessNormalizesEmailHashesPasswordAndOmitsPasswordInResponse() throws Exception {
        String expectedEmail = "alice" + SUFFIX;
        String body = objectMapper.writeValueAsString(Map.of(
                "email", "  Alice" + SUFFIX.toUpperCase() + "  ",
                "password", "StrongPass123!",
                "displayName", "Alice"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.email").value(expectedEmail))
                .andExpect(jsonPath("$.displayName").value("Alice"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        User saved = userRepository.findByEmail(expectedEmail).orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2");
    }

    @Test
    void registerDuplicateEmailReturns409EmailTaken() throws Exception {
        registerUser("bob" + SUFFIX, "StrongPass123!", "Bob");

        String duplicate = objectMapper.writeValueAsString(Map.of(
                "email", "BOB" + SUFFIX,
                "password", "AnotherPass123!",
                "displayName", "Bob 2"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicate))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void registerShortPasswordReturns400ValidationError() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "email", "short" + SUFFIX,
                "password", "123456789",
                "displayName", "Short"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("password"));
    }

    @Test
    void loginSuccessAndBadCredentialsReturnIdentical401Message() throws Exception {
        String carolEmail = "carol" + SUFFIX;
        registerUser(carolEmail, "StrongPass123!", "Carol");

        String validLogin = objectMapper.writeValueAsString(Map.of(
                "email", "CAROL" + SUFFIX,
                "password", "StrongPass123!"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validLogin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").isNumber());

        MvcResult wrongPassword = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", carolEmail,
                                "password", "WrongPass123!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andReturn();

        MvcResult unknownEmail = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "nobody" + SUFFIX,
                                "password", "WrongPass123!"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andReturn();

        JsonNode wrongPwJson = objectMapper.readTree(wrongPassword.getResponse().getContentAsString());
        JsonNode unknownJson = objectMapper.readTree(unknownEmail.getResponse().getContentAsString());
        assertThat(wrongPwJson.get("detail").asText()).isEqualTo(unknownJson.get("detail").asText());
    }

    @Test
    void meEndpointRequiresValidNonExpiredUntamperedJwt() throws Exception {
        String daveEmail = "dave" + SUFFIX;
        registerUser(daveEmail, "StrongPass123!", "Dave");
        String token = loginAndGetToken(daveEmail, "StrongPass123!");

        // Valid token -> 200
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(daveEmail))
                .andExpect(jsonPath("$.displayName").value("Dave"));

        // No token -> 401 ProblemDetail JSON
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // Tampered token -> 401 ProblemDetail JSON
        String tampered = token.substring(0, token.length() - 1) + (token.endsWith("a") ? "b" : "a");
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        // Expired token -> 401 ProblemDetail JSON
        Instant past = Instant.now().minus(10, ChronoUnit.MINUTES);
        String expired = jwtEncoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(),
                        JwtClaimsSet.builder()
                                .subject(UUID.randomUUID().toString())
                                .issuedAt(past.minus(5, ChronoUnit.MINUTES))
                                .expiresAt(past)
                                .build()))
                .getTokenValue();
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private void registerUser(String email, String password, String displayName) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password,
                                "displayName", displayName))))
                .andExpect(status().isCreated());
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
