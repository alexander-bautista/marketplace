package com.marketplace.order;

import java.util.Map;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** Postgres with the same users as development and production (ADR 0006), created by the same files. */
public class OrderPostgresContainer extends PostgreSQLContainer {

    /** Same Postgres major version as compose.yaml, so tests and local development agree. */
    private static final DockerImageName IMAGE = DockerImageName.parse("postgres:18");

    private static final String INIT = "/docker-entrypoint-initdb.d/";

    private static final String APP_PASSWORD = "app-test";

    public OrderPostgresContainer() {
        super(IMAGE);
        withDatabaseName("orders");
        withUsername("order_migrator");
        withPassword("migrator-test");
        withEnv("ORDER_APP_PASSWORD", APP_PASSWORD);
        withCopyFileToContainer(MountableFile.forHostPath("db/roles.sql", 0644), INIT + "01-roles.sql");
        withCopyFileToContainer(MountableFile.forHostPath("db/create-app-user.sh", 0755), INIT + "02-create-app-user.sh");
    }

    /** The migrations connect as one user and the service as the other. */
    public Map<String, String> connectionProperties() {
        return Map.of(
                "spring.datasource.url", getJdbcUrl(),
                "spring.datasource.username", "order_app",
                "spring.datasource.password", APP_PASSWORD,
                "spring.flyway.user", getUsername(),
                "spring.flyway.password", getPassword());
    }

    void register(DynamicPropertyRegistry registry) {
        connectionProperties().forEach((name, value) -> registry.add(name, () -> value));
    }
}
