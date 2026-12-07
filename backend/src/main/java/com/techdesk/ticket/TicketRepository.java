package com.techdesk.ticket;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    boolean existsByAssetId(Long assetId);

    long countByStatus(TicketStatus status);

    long countByPriorityAndStatusIn(TicketPriority priority, Collection<TicketStatus> statuses);

    long countByAssigneeIsNullAndStatusIn(Collection<TicketStatus> statuses);

    /** Escalation check: unresolved tickets without assignee created in the given period. */
    List<Ticket> findByAssigneeIsNullAndStatusInAndCreatedAtBetween(Collection<TicketStatus> statuses,
                                                                   Instant createdFrom, Instant createdTo);

    /** Escalation check: unresolved tickets created in the given period. */
    List<Ticket> findByStatusInAndCreatedAtBetween(Collection<TicketStatus> statuses, Instant createdFrom, Instant createdTo);

    /** Number of tickets per assignee, for the technician workload chart. */
    @Query("""
            SELECT a.id AS userId, a.fullName AS fullName, COUNT(t) AS ticketCount
            FROM Ticket t JOIN t.assignee a
            WHERE t.status IN :statuses
            GROUP BY a.id, a.fullName
            ORDER BY COUNT(t) DESC
            """)
    List<AssigneeTicketCount> countTicketsPerAssignee(Collection<TicketStatus> statuses);

    /** Average hours from creation to resolution, or {@code null} if nothing was resolved yet. */
    @Query(value = """
            SELECT CAST(AVG(EXTRACT(EPOCH FROM (resolved_at - created_at))) / 3600 AS DOUBLE PRECISION)
            FROM tickets
            WHERE resolved_at IS NOT NULL
            """, nativeQuery = true)
    Double findAverageResolutionHours();

    long countByStatusIn(Collection<TicketStatus> statuses);

    long countByCreatedAtGreaterThanEqual(Instant from);

    long countByResolvedAtGreaterThanEqual(Instant from);

    /** Average resolution hours of tickets resolved since {@code from}; {@code null} if none. */
    @Query(value = """
            SELECT CAST(AVG(EXTRACT(EPOCH FROM (resolved_at - created_at))) / 3600 AS DOUBLE PRECISION)
            FROM tickets
            WHERE resolved_at >= :from
            """, nativeQuery = true)
    Double findAverageResolutionHoursSince(@Param("from") Instant from);

    /** Rows of [first day of period, count]; {@code unit} is 'day' or 'week'. */
    @Query(value = """
            SELECT CAST(date_trunc(:unit, created_at) AS date) AS period, COUNT(*) AS total
            FROM tickets
            WHERE created_at >= :from
            GROUP BY 1
            ORDER BY 1
            """, nativeQuery = true)
    List<Object[]> countCreatedPerPeriod(@Param("unit") String unit, @Param("from") Instant from);

    /** Rows of [first day of period, count]; {@code unit} is 'day' or 'week'. */
    @Query(value = """
            SELECT CAST(date_trunc(:unit, resolved_at) AS date) AS period, COUNT(*) AS total
            FROM tickets
            WHERE resolved_at >= :from
            GROUP BY 1
            ORDER BY 1
            """, nativeQuery = true)
    List<Object[]> countResolvedPerPeriod(@Param("unit") String unit, @Param("from") Instant from);

    /** Result row of {@link #countTicketsPerAssignee}; Spring Data fills it from the query aliases. */
    interface AssigneeTicketCount {
        Long getUserId();

        String getFullName();

        long getTicketCount();
    }
}
