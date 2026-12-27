package com.ferreteriavm.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.mock.env.MockEnvironment;

class NeonDatabaseUrlEnvironmentPostProcessorTest {

    private final NeonDatabaseUrlEnvironmentPostProcessor processor =
            new NeonDatabaseUrlEnvironmentPostProcessor();

    @Test
    void mapsPooledDatasourceAndDirectFlywayFromNeonEnvVars() {
        MockEnvironment env = new MockEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("neon", Map.of(
                "DATABASE_URL",
                "postgresql://neondb_owner:s3cr%40t@ep-test-pooler.us-east-2.aws.neon.tech/neondb?channel_binding=require&sslmode=require",
                "DATABASE_URL_UNPOOLED",
                "postgresql://neondb_owner:s3cr%40t@ep-test.us-east-2.aws.neon.tech/neondb?channel_binding=require&sslmode=require")));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://ep-test-pooler.us-east-2.aws.neon.tech/neondb?channelBinding=require&sslmode=require");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("neondb_owner");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("s3cr@t");

        assertThat(env.getProperty("spring.flyway.url"))
                .isEqualTo("jdbc:postgresql://ep-test.us-east-2.aws.neon.tech/neondb?channelBinding=require&sslmode=require");
        assertThat(env.getProperty("spring.flyway.user")).isEqualTo("neondb_owner");
        assertThat(env.getProperty("spring.flyway.password")).isEqualTo("s3cr@t");
    }

    @Test
    void doesNothingWhenExplicitDbUrlIsPresent() {
        MockEnvironment env = new MockEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("custom", Map.of(
                "DB_URL", "jdbc:postgresql://localhost:5432/local_db",
                "DATABASE_URL", "postgresql://user:pass@ep-test-pooler.aws.neon.tech/neondb")));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url")).isNull();
        assertThat(env.getProperty("spring.flyway.url")).isNull();
    }

    @Test
    void doesNothingInTestProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        env.getPropertySources().addFirst(new MapPropertySource("neon", Map.of(
                "DATABASE_URL", "postgresql://user:pass@ep-test-pooler.aws.neon.tech/neondb")));

        processor.postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.datasource.url")).isNull();
    }
}
