package com.techdesk.health;

import java.time.Instant;

/**
 * Response body returned by {@code GET /api/health}.
 *
 * <p>This is a DTO (data transfer object): it describes exactly what the API exposes,
 * independent of any internal class. It deliberately contains no error details,
 * connection strings or stack traces.
 *
 * @param status      overall status; {@code UP} only when every component is up
 * @param application application name from {@code spring.application.name}
 * @param version     application version from the Maven project version
 * @param database    status of the PostgreSQL connection
 * @param timestamp   moment the check was performed (UTC, ISO-8601 in JSON)
 */
public record HealthResponse(
        HealthStatus status,
        String application,
        String version,
        HealthStatus database,
        Instant timestamp) {
}
