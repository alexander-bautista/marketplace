package com.marketplace.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** What each database user can do (ADR 0006). The service's own connection is the one under test. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DatabaseUsersTest {

    private static final String INSUFFICIENT_PRIVILEGE = "42501";

    private static final String INSERT_ORDER = """
            INSERT INTO orders (id, buyer_id, idempotency_key, request_fingerprint, seller_id, seller_country, market,
                currency, status, buyer_total_amount, buyer_total_currency, seller_total_amount, seller_total_currency,
                version, created_at, updated_at)
            VALUES (gen_random_uuid(), 'users-test', 'K-1', 'f', 'S-1', 'CO', 'CO',
                'COP', 'CREATED', 1, 'COP', 1, 'USD', 0, now(), now())
            """;

    @Autowired
    JdbcTemplate service;

    @Autowired
    OrderPostgresContainer postgres;

    @Test
    void theServiceConnectsAsItsOwnUserAndTheMigrationUserOwnsTheTables() {
        assertThat(service.queryForObject("SELECT current_user", String.class)).isEqualTo("order_app");
        assertThat(service.queryForList(
                        "SELECT DISTINCT tableowner FROM pg_tables WHERE schemaname = 'public'", String.class))
                .containsExactly("order_migrator");
    }

    @Test
    void theServiceUserReadsAndWritesRows() {
        assertThat(service.update(INSERT_ORDER)).isEqualTo(1);
        assertThat(service.update("UPDATE orders SET status = 'X' WHERE buyer_id = 'users-test'")).isEqualTo(1);
        assertThat(service.queryForObject(
                        "SELECT status FROM orders WHERE buyer_id = 'users-test'", String.class)).isEqualTo("X");
        assertThat(service.update("DELETE FROM orders WHERE buyer_id = 'users-test'")).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "CREATE TABLE intruder (id INTEGER)",
        "ALTER TABLE orders ADD COLUMN intruder INTEGER",
        "DROP TABLE order_lines"
    })
    void theServiceUserCannotChangeTheSchema(String statement) {
        assertThatThrownBy(() -> service.execute(statement))
                .hasRootCauseInstanceOf(SQLException.class)
                .rootCause()
                .extracting(cause -> ((SQLException) cause).getSQLState())
                .isEqualTo(INSUFFICIENT_PRIVILEGE);
    }

    @Test
    void theReaderRoleOnlyReads() throws Exception {
        try (Connection connection = migrationConnection(); Statement statement = connection.createStatement()) {
            statement.execute("SET ROLE order_reader");

            assertThat(statement.executeQuery("SELECT count(*) FROM orders").next()).isTrue();
            assertThatThrownBy(() -> statement.execute("UPDATE orders SET status = 'X'"))
                    .isInstanceOfSatisfying(SQLException.class,
                            refused -> assertThat(refused.getSQLState()).isEqualTo(INSUFFICIENT_PRIVILEGE));
        }
    }

    @Test
    void theRolesFileCanRunAgain() throws Exception {
        String roles = Files.readString(Path.of("db/roles.sql"));
        try (Connection connection = migrationConnection(); Statement statement = connection.createStatement()) {
            statement.execute(roles);
            statement.execute(roles);
        }
        assertThat(service.queryForObject("SELECT count(*) FROM orders", Long.class)).isNotNull();
    }

    private Connection migrationConnection() throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }
}
