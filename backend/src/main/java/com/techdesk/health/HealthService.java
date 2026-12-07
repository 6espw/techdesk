package com.techdesk.health;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Checks whether the application and its database are working.
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);

    /** Maximum time, in seconds, the driver may spend validating a connection. */
    private static final int DATABASE_VALIDATION_TIMEOUT_SECONDS = 2;

    private final DataSource dataSource;
    private final String applicationName;
    private final String applicationVersion;

    public HealthService(
            DataSource dataSource,
            @Value("${spring.application.name}") String applicationName,
            @Value("${techdesk.version}") String applicationVersion) {
        this.dataSource = dataSource;
        this.applicationName = applicationName;
        this.applicationVersion = applicationVersion;
    }

    public HealthResponse checkHealth() {
        HealthStatus databaseStatus = checkDatabase();
        // The database is currently the only component, so it decides the overall status.
        return new HealthResponse(
                databaseStatus,
                applicationName,
                applicationVersion,
                databaseStatus,
                Instant.now());
    }

    private HealthStatus checkDatabase() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(DATABASE_VALIDATION_TIMEOUT_SECONDS) ? HealthStatus.UP : HealthStatus.DOWN;
        } catch (SQLException exception) {
            // Log details on the server only; the API response never exposes them.
            log.warn("Database health check failed: {}", exception.getMessage());
            return HealthStatus.DOWN;
        }
    }
}
