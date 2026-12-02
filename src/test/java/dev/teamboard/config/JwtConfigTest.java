package dev.teamboard.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class JwtConfigTest {

    private final JwtConfig jwtConfig = new JwtConfig();

    @Test
    void prodProfileRejectsMissingOrShortSecret() {
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");

        AppProperties missing = new AppProperties(new AppProperties.Jwt("", 60), new AppProperties.Cors(List.of()));
        assertThatThrownBy(() -> jwtConfig.jwtSecretKey(missing, prodEnv))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");

        AppProperties shortSecret = new AppProperties(
                new AppProperties.Jwt("too-short-secret", 60), new AppProperties.Cors(List.of()));
        assertThatThrownBy(() -> jwtConfig.jwtSecretKey(shortSecret, prodEnv))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void accepts32ByteSecret() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        AppProperties valid = new AppProperties(
                new AppProperties.Jwt("0123456789abcdef0123456789abcdef", 60),
                new AppProperties.Cors(List.of()));
        assertThat(jwtConfig.jwtSecretKey(valid, prodEnv).getEncoded()).hasSize(32);
    }
}
