package com.sanvimasale.store.health;

import com.sanvimasale.store.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);

    private final JdbcTemplate jdbcTemplate;
    private final AppProperties appProperties;

    public HealthService(JdbcTemplate jdbcTemplate, AppProperties appProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.appProperties = appProperties;
    }

    public HealthResponse check() {
        DatabaseHealth database = checkDatabase();
        FlywayHealth flyway = checkFlyway();
        String status = "UP".equals(database.status()) ? "UP" : "DOWN";

        return new HealthResponse(
                status,
                appProperties.name(),
                appProperties.version(),
                appProperties.environment(),
                Instant.now(),
                database,
                flyway);
    }

    private DatabaseHealth checkDatabase() {
        long start = System.nanoTime();
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            long latencyMs = (System.nanoTime() - start) / 1_000_000L;
            if (result == null || result != 1) {
                throw new IllegalStateException("Unexpected database probe result");
            }
            return new DatabaseHealth("UP", latencyMs, "Connected");
        } catch (RuntimeException exception) {
            long latencyMs = (System.nanoTime() - start) / 1_000_000L;
            log.warn("Database health check failed", exception);
            return new DatabaseHealth("DOWN", latencyMs, "Database unreachable");
        }
    }

    private FlywayHealth checkFlyway() {
        try {
            Integer applied = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM flyway_schema_history WHERE success = TRUE",
                    Integer.class);
            String current = jdbcTemplate.queryForObject(
                    "SELECT version FROM flyway_schema_history WHERE success = TRUE ORDER BY installed_rank DESC LIMIT 1",
                    String.class);
            return new FlywayHealth("UP", applied == null ? 0 : applied, current);
        } catch (RuntimeException exception) {
            log.warn("Flyway health check failed", exception);
            return new FlywayHealth("UNKNOWN", 0, null);
        }
    }
}
