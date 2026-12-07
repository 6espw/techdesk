package com.techdesk.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.techdesk.asset.AssetRepository;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.asset.AssetStatus;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.ticket.TicketStatus;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private AssetRepository assetRepository;

    @InjectMocks
    private DashboardService dashboardService;

    @Test
    void collectsCountsForEveryStatus() {
        // Default 0 for every status, then specific values for the ones checked below.
        when(ticketRepository.countByStatus(any())).thenReturn(0L);
        when(ticketRepository.countByStatus(TicketStatus.OPEN)).thenReturn(3L);
        when(assetRepository.countByStatus(any())).thenReturn(0L);
        when(assetRepository.countByStatus(AssetStatus.IN_USE)).thenReturn(7L);
        when(ticketRepository.findAverageResolutionHours()).thenReturn(5.5);

        DashboardResponse dashboard = dashboardService.getDashboard(null);

        assertThat(dashboard.ticketsByStatus()).hasSize(TicketStatus.values().length);
        assertThat(dashboard.ticketsByStatus().get(TicketStatus.OPEN)).isEqualTo(3L);
        assertThat(dashboard.ticketsByStatus().get(TicketStatus.CLOSED)).isZero();
        assertThat(dashboard.assetsByStatus().get(AssetStatus.IN_USE)).isEqualTo(7L);
        assertThat(dashboard.averageResolutionHours()).isEqualTo(5.5);
        assertThat(dashboard.technicianWorkload()).isEmpty();
    }

    @Test
    void rejectsUnsupportedDateRange() {
        assertThatThrownBy(() -> dashboardService.getDashboard(12)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void sevenDayTrendHasOnePointPerDayIncludingDaysWithoutTickets() {
        List<Object[]> created = new ArrayList<>();
        created.add(new Object[] {java.sql.Date.valueOf(LocalDate.now()), 2L});
        when(ticketRepository.countCreatedPerPeriod(eq("day"), any())).thenReturn(created);
        when(ticketRepository.countByCreatedAtGreaterThanEqual(any())).thenReturn(2L);

        DashboardResponse dashboard = dashboardService.getDashboard(7);

        assertThat(dashboard.rangeDays()).isEqualTo(7);
        assertThat(dashboard.trendUnit()).isEqualTo("DAY");
        assertThat(dashboard.trend()).hasSize(7);
        assertThat(dashboard.trend().getLast().created()).isEqualTo(2);
        assertThat(dashboard.trend().getFirst().created()).isZero();
        assertThat(dashboard.createdInRange()).isEqualTo(2);
    }
}
