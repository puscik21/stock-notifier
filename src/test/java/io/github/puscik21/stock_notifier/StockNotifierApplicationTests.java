package io.github.puscik21.stock_notifier;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest
@ActiveProfiles("test")
class StockNotifierApplicationTests {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void createsNotificationSchema() {
        // when & then
        assertThat(jdbcClient.sql("SELECT current_database()").query(String.class).single())
                .isEqualTo(postgres.getDatabaseName());

        assertThat(
                jdbcClient
                        .sql(
                                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'")
                        .query(String.class)
                        .list())
                .contains("news_event", "delivery", "delivery_attempt", "flyway_schema_history");
    }
}
