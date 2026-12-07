package com.techdesk.dashboard;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.asset.AssetRepository;
import com.techdesk.asset.AssetStatus;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.dashboard.DashboardResponse.TechnicianWorkload;
import com.techdesk.dashboard.DashboardResponse.TrendPoint;
import com.techdesk.dashboard.DashboardResponse.WarrantyExpiry;
import com.techdesk.ticket.TicketPriority;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.ticket.TicketStatus;

/**
 * Collects the dashboard statistics. Each number is a small COUNT query; with a handful of
 * statuses and priorities this stays fast and easy to read.
 */
@Service
public class DashboardService {

    private static final int WARRANTY_WARNING_DAYS = 30;
    private static final Set<Integer> ALLOWED_RANGES = Set.of(7, 30, 90);

    private final TicketRepository ticketRepository;
    private final AssetRepository assetRepository;

    public DashboardService(TicketRepository ticketRepository, AssetRepository assetRepository) {
        this.ticketRepository = ticketRepository;
        this.assetRepository = assetRepository;
    }

    /** @param rangeDays 7, 30 or 90; {@code null} means all time */
    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(Integer rangeDays) {
        if (rangeDays != null && !ALLOWED_RANGES.contains(rangeDays)) {
            throw new BusinessRuleException("The date range must be 7, 30 or 90 days, or empty for all time");
        }
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        LocalDate firstDay = rangeDays == null ? null : today.minusDays(rangeDays - 1L);
        Instant from = firstDay == null ? Instant.EPOCH : firstDay.atStartOfDay(zone).toInstant();

        Map<TicketStatus, Long> ticketsByStatus = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            ticketsByStatus.put(status, ticketRepository.countByStatus(status));
        }

        Map<TicketPriority, Long> unresolvedByPriority = new EnumMap<>(TicketPriority.class);
        for (TicketPriority priority : TicketPriority.values()) {
            unresolvedByPriority.put(priority,
                    ticketRepository.countByPriorityAndStatusIn(priority, TicketStatus.UNRESOLVED));
        }

        List<TechnicianWorkload> workload = ticketRepository.countTicketsPerAssignee(TicketStatus.UNRESOLVED)
                .stream()
                .map(row -> new TechnicianWorkload(row.getUserId(), row.getFullName(), row.getTicketCount()))
                .toList();

        Map<AssetStatus, Long> assetsByStatus = new EnumMap<>(AssetStatus.class);
        for (AssetStatus status : AssetStatus.values()) {
            assetsByStatus.put(status, assetRepository.countByStatus(status));
        }

        List<WarrantyExpiry> expiringWarranties = assetRepository
                .findTop10ByWarrantyExpiresOnBetweenAndStatusNotOrderByWarrantyExpiresOnAsc(
                        today, today.plusDays(WARRANTY_WARNING_DAYS), AssetStatus.RETIRED)
                .stream()
                .map(asset -> new WarrantyExpiry(asset.getId(), asset.getAssetTag(), asset.getName(),
                        asset.getWarrantyExpiresOn()))
                .toList();

        return new DashboardResponse(
                ticketsByStatus,
                unresolvedByPriority,
                ticketRepository.countByAssigneeIsNullAndStatusIn(TicketStatus.UNRESOLVED),
                rangeDays == null
                        ? ticketRepository.findAverageResolutionHours()
                        : ticketRepository.findAverageResolutionHoursSince(from),
                workload,
                assetsByStatus,
                expiringWarranties,
                rangeDays,
                ticketRepository.countByStatusIn(TicketStatus.UNRESOLVED),
                ticketRepository.countByCreatedAtGreaterThanEqual(from),
                ticketRepository.countByResolvedAtGreaterThanEqual(from),
                rangeDays == null ? "WEEK" : "DAY",
                trend(rangeDays == null, firstDay, today, from),
                firstDay);
    }

    /**
     * Created and resolved tickets per day (selected range) or per week (all time). Periods without
     * tickets are included with zero, so a chart shows a continuous time axis.
     */
    private List<TrendPoint> trend(boolean weekly, LocalDate firstDay, LocalDate today, Instant from) {
        String unit = weekly ? "week" : "day";
        Map<LocalDate, Long> created = toMap(ticketRepository.countCreatedPerPeriod(unit, from));
        Map<LocalDate, Long> resolved = toMap(ticketRepository.countResolvedPerPeriod(unit, from));

        LocalDate start = firstDay;
        LocalDate end = today;
        if (weekly) {
            // PostgreSQL weeks start on Monday.
            start = created.keySet().stream().min(LocalDate::compareTo).orElse(null);
            LocalDate firstResolved = resolved.keySet().stream().min(LocalDate::compareTo).orElse(null);
            if (start == null || (firstResolved != null && firstResolved.isBefore(start))) {
                start = firstResolved;
            }
            if (start == null) {
                return List.of();
            }
            end = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        }

        List<TrendPoint> points = new ArrayList<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(weekly ? 7 : 1)) {
            points.add(new TrendPoint(date, created.getOrDefault(date, 0L), resolved.getOrDefault(date, 0L)));
        }
        return points;
    }

    private static Map<LocalDate, Long> toMap(List<Object[]> rows) {
        Map<LocalDate, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            LocalDate date = row[0] instanceof java.sql.Date sqlDate ? sqlDate.toLocalDate() : (LocalDate) row[0];
            counts.put(date, ((Number) row[1]).longValue());
        }
        return counts;
    }
}
