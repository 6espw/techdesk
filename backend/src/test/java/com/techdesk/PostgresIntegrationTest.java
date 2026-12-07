package com.techdesk;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.techdesk.asset.Asset;
import com.techdesk.asset.AssetRepository;
import com.techdesk.asset.AssetStatus;
import com.techdesk.asset.AssetType;
import com.techdesk.dashboard.DashboardResponse;
import com.techdesk.dashboard.DashboardService;
import com.techdesk.notification.EmailMessage;
import com.techdesk.notification.NotificationComposer;
import com.techdesk.ticket.Ticket;
import com.techdesk.ticket.TicketCategory;
import com.techdesk.ticket.TicketCategoryRepository;
import com.techdesk.ticket.TicketFilter;
import com.techdesk.ticket.TicketPriority;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.ticket.TicketService;
import com.techdesk.ticket.TicketStatus;
import com.techdesk.user.Role;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

/**
 * Runs the PostgreSQL-specific parts (Flyway migrations, native SQL, date functions, foreign keys)
 * against a real PostgreSQL 17 in a throw-away Docker container. Skipped when Docker is unavailable.
 * Every test runs in a transaction that is rolled back, so tests do not see each other's data.
 * E-mail delivery, demo data and scheduled jobs are switched off.
 */
@SpringBootTest(properties = {
        "POSTGRES_USER=unused-replaced-by-container",
        "POSTGRES_PASSWORD=unused-replaced-by-container",
        "techdesk.mail.enabled=false",
        "techdesk.demo-data.enabled=false",
        "techdesk.local-accounts.entries=",
        "techdesk.mail.escalation.ticket-cron=-",
        "techdesk.mail.escalation.warranty-cron=-"})
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PostgresIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private TicketCategoryRepository categoryRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private NotificationComposer composer;

    private User requester;
    private TicketCategory category;

    @BeforeEach
    void setUp() {
        requester = userRepository.saveAndFlush(new User("requester@example.com", "hash", "Requester", Role.USER, null));
        category = categoryRepository.findAll().getFirst();
    }

    private Ticket ticket(String title, String createdAgo) {
        Ticket ticket = ticketRepository.saveAndFlush(new Ticket(title, "Synthetic test ticket", TicketPriority.MEDIUM, category, requester));
        jdbc.update("UPDATE tickets SET created_at = now() - CAST(? AS interval) WHERE id = ?", createdAgo, ticket.getId());
        return ticket;
    }

    private void resolve(Ticket ticket, String status, String resolvedAgo) {
        jdbc.update("UPDATE tickets SET status = ?, resolved_at = now() - CAST(? AS interval) WHERE id = ?",
                status, resolvedAgo, ticket.getId());
    }

    @Test
    void allMigrationsAreAppliedAndEntitiesMatchTheSchema() {
        // Hibernate validates every entity against the migrated schema when the context starts.
        assertThat(jdbc.queryForObject("SELECT max(CAST(version AS int)) FROM flyway_schema_history", Integer.class)).isEqualTo(6);
    }

    @Test
    void dashboardTrendAndRangeFiguresUseDatabaseDates() {
        Ticket recent = ticket("Recent", "1 hour");
        ticket("Three days old", "3 days");
        ticket("Old", "60 days");
        resolve(recent, "RESOLVED", "10 minutes");

        DashboardResponse week = dashboardService.getDashboard(7);

        assertThat(week.trend()).hasSize(7);
        assertThat(week.trend().stream().mapToLong(DashboardResponse.TrendPoint::created).sum()).isEqualTo(2);
        assertThat(week.createdInRange()).isEqualTo(2);
        assertThat(week.resolvedInRange()).isEqualTo(1);
        assertThat(week.averageResolutionHours()).isNotNull();
        assertThat(week.rangeStart()).isEqualTo(LocalDate.now(ZoneId.systemDefault()).minusDays(6));

        DashboardResponse allTime = dashboardService.getDashboard(null);
        assertThat(allTime.trendUnit()).isEqualTo("WEEK");
        assertThat(allTime.trend().stream().mapToLong(DashboardResponse.TrendPoint::created).sum()).isEqualTo(3);
        assertThat(allTime.openTickets()).isEqualTo(2);
    }

    @Test
    void resolvedTicketListMatchesTheDashboardFigure() {
        resolve(ticket("Closed recently", "5 days"), "CLOSED", "2 days");
        resolve(ticket("Resolved long ago", "90 days"), "RESOLVED", "40 days");
        ticket("Still open", "1 day");
        LocalDate rangeStart = dashboardService.getDashboard(30).rangeStart();

        var list = ticketService.findTickets(new TicketFilter(null, null, null, null, null, null, null, null, null, rangeStart),
                PageRequest.of(0, 20), TestUsers.principal(1L, Role.ADMIN));

        assertThat(list.totalElements()).isEqualTo(dashboardService.getDashboard(30).resolvedInRange()).isEqualTo(1);
        assertThat(list.content().getFirst().title()).isEqualTo("Closed recently");
    }

    @Test
    void unresolvedFilterKeepsOpenInProgressAndOnHold() {
        resolve(ticket("Done", "2 days"), "RESOLVED", "1 day");
        ticket("Open", "1 day");

        var list = ticketService.findTickets(new TicketFilter(null, null, null, null, null, null, null, true, null, null),
                PageRequest.of(0, 20), TestUsers.principal(1L, Role.ADMIN));

        assertThat(list.content()).extracting(t -> t.status()).containsOnly(TicketStatus.OPEN);
    }

    @Test
    void dependentRecordsBlockUserDeletion() {
        User unused = userRepository.saveAndFlush(new User("unused@example.com", "hash", "Unused", Role.USER, null));
        User deviceOwner = userRepository.saveAndFlush(new User("owner@example.com", "hash", "Owner", Role.USER, null));
        Asset laptop = new Asset("TD-LAP-9001", "Test laptop", AssetType.LAPTOP, AssetStatus.IN_USE);
        laptop.setAssignedUser(deviceOwner);
        assetRepository.saveAndFlush(laptop);
        ticket("Belongs to requester", "1 hour");

        assertThat(userRepository.hasDependentRecords(requester.getId())).isTrue();
        assertThat(userRepository.hasDependentRecords(deviceOwner.getId())).isTrue();
        assertThat(userRepository.hasDependentRecords(unused.getId())).isFalse();
    }

    @Test
    void escalationsOnlyConsiderRecentThresholdCrossings() {
        userRepository.saveAndFlush(new User("admin@example.com", "hash", "Admin", Role.ADMIN, null));
        Ticket justUnassigned = ticket("Unassigned for 5 hours", "5 hours");
        Ticket longUnassigned = ticket("Unassigned for 50 hours", "50 hours");
        Ticket justOverdue = ticket("Open for 73 hours", "73 hours");

        List<String> keys = composer.ticketEscalations(java.time.Instant.now()).stream().map(EmailMessage::dedupKey).toList();

        assertThat(keys).contains("escalation-unassigned:" + justUnassigned.getId(), "escalation-overdue:" + justOverdue.getId());
        assertThat(keys).doesNotContain("escalation-unassigned:" + longUnassigned.getId(),
                "escalation-overdue:" + longUnassigned.getId());
    }
}
