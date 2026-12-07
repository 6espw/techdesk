package com.techdesk.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Plain unit tests: no Spring context and no real database. The DataSource and
 * Connection are Mockito mocks, so these tests run in milliseconds.
 */
@ExtendWith(MockitoExtension.class)
class HealthServiceTest {

    @Mock
    private DataSource dataSource;

    @Mock
    private Connection connection;

    private HealthService healthService;

    @BeforeEach
    void setUp() {
        healthService = new HealthService(dataSource, "techdesk-backend", "0.1.0-TEST");
    }

    @Test
    void reportsUpWhenDatabaseConnectionIsValid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);

        HealthResponse health = healthService.checkHealth();

        assertThat(health.status()).isEqualTo(HealthStatus.UP);
        assertThat(health.database()).isEqualTo(HealthStatus.UP);
        assertThat(health.application()).isEqualTo("techdesk-backend");
        assertThat(health.version()).isEqualTo("0.1.0-TEST");
        assertThat(health.timestamp()).isNotNull();
    }

    @Test
    void reportsDownWhenConnectionIsNotValid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(false);

        HealthResponse health = healthService.checkHealth();

        assertThat(health.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(health.database()).isEqualTo(HealthStatus.DOWN);
    }

    @Test
    void reportsDownWhenDatabaseIsUnreachable() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("Connection refused"));

        HealthResponse health = healthService.checkHealth();

        assertThat(health.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(health.database()).isEqualTo(HealthStatus.DOWN);
    }

    @Test
    void returnsConnectionToPoolAfterCheck() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);

        healthService.checkHealth();

        verify(connection).close();
    }
}
