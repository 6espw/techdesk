package com.techdesk.dashboard;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.techdesk.asset.AssetStatus;
import com.techdesk.ticket.TicketPriority;
import com.techdesk.ticket.TicketStatus;

/**
 * Helpdesk and inventory statistics for {@code GET /api/dashboard?days=7|30|90}.
 * Snapshot values describe the current state; "in range" values cover the selected period
 * (all time when {@code rangeDays} is {@code null}).
 *
 * @param ticketsByStatus             number of tickets per status (current snapshot)
 * @param unresolvedTicketsByPriority open, in-progress and on-hold tickets per priority
 * @param unassignedUnresolvedTickets unresolved tickets nobody is working on yet
 * @param averageResolutionHours      average creation-to-resolution time of tickets resolved in range
 * @param technicianWorkload          unresolved tickets per assignee, busiest first
 * @param assetsByStatus              number of assets per status
 * @param warrantiesExpiringSoon      up to 10 non-retired assets whose warranty ends in the next 30 days
 * @param rangeDays                   selected period in days, {@code null} for all time
 * @param openTickets                 unresolved tickets (open, in progress, on hold)
 * @param createdInRange              tickets created in the period
 * @param resolvedInRange             tickets resolved in the period
 * @param trendUnit                   {@code DAY} or {@code WEEK}: size of one trend point
 * @param trend                       created and resolved tickets per day or week, without gaps
 * @param rangeStart                  first day of the selected range, {@code null} for all time
 */
public record DashboardResponse(
        Map<TicketStatus, Long> ticketsByStatus,
        Map<TicketPriority, Long> unresolvedTicketsByPriority,
        long unassignedUnresolvedTickets,
        Double averageResolutionHours,
        List<TechnicianWorkload> technicianWorkload,
        Map<AssetStatus, Long> assetsByStatus,
        List<WarrantyExpiry> warrantiesExpiringSoon,
        Integer rangeDays,
        long openTickets,
        long createdInRange,
        long resolvedInRange,
        String trendUnit,
        List<TrendPoint> trend,
        LocalDate rangeStart) {

    public record TechnicianWorkload(Long userId, String fullName, long unresolvedTickets) {
    }

    public record WarrantyExpiry(Long assetId, String assetTag, String name, LocalDate warrantyExpiresOn) {
    }

    /** {@code date} is the first day of the day or week. */
    public record TrendPoint(LocalDate date, long created, long resolved) {
    }
}
