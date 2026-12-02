package dev.teamboard.support;

import java.util.Objects;
import org.springframework.core.env.Environment;

public final class DatabaseSafetyGuard {

    private DatabaseSafetyGuard() {
    }

    public static void assertSeparateTestDatabase(Environment env) {
        String testUrl = env.getProperty("TEST_DATASOURCE_URL");
        String mainUrl = env.getProperty("SPRING_DATASOURCE_URL");
        if (testUrl == null || testUrl.isBlank()) {
            throw new IllegalStateException("TEST_DATASOURCE_URL must be set for tests");
        }
        if (Objects.equals(testUrl.trim(), mainUrl == null ? null : mainUrl.trim())) {
            throw new IllegalStateException(
                    "Refusing to run tests: TEST_DATASOURCE_URL must not equal SPRING_DATASOURCE_URL");
        }
    }
}
