package com.techdesk.health;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes a minimal health check for the frontend and for local troubleshooting.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    /**
     * Returns 200 OK when everything is up, or 503 Service Unavailable when a component
     * is down. The body is returned in both cases so clients can show what failed.
     */
    @GetMapping
    public ResponseEntity<HealthResponse> getHealth() {
        HealthResponse health = healthService.checkHealth();
        HttpStatus httpStatus = health.status() == HealthStatus.UP
                ? HttpStatus.OK
                : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(httpStatus).body(health);
    }
}
