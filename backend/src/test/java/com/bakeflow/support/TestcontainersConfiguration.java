package com.bakeflow.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A real MySQL for integration tests, the same image and settings as docker-compose.yml. Spring Boot wires the
 * datasource from the container ({@code @ServiceConnection}); the Spring test-context cache reuses one container
 * for all tests that share the same configuration.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** Keep in sync with the mysql image in docker-compose.yml (Dependabot only updates that file, TD-06). */
    public static final String MYSQL_IMAGE = "mysql:8.4.11";

    @Bean
    @ServiceConnection
    MySQLContainer mysqlContainer() {
        return new MySQLContainer(DockerImageName.parse(MYSQL_IMAGE))
                .withCommand(
                        "--character-set-server=utf8mb4",
                        "--collation-server=utf8mb4_0900_ai_ci",
                        "--default-time-zone=+00:00");
    }
}
