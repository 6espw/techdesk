package com.techdesk.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import com.techdesk.TestUsers;
import com.techdesk.asset.Asset;
import com.techdesk.asset.AssetRepository;
import com.techdesk.asset.AssetStatus;
import com.techdesk.asset.AssetType;
import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.user.Role;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private TicketCategoryRepository categoryRepository;
    @Mock
    private TicketActivityRepository activityRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AssetRepository assetRepository;
    @Mock
    private TicketActivityService activityService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TicketService ticketService;

    private final User requester = TestUsers.user(10L, Role.USER);
    private final AuthenticatedUser requesterLogin = TestUsers.principal(10L, Role.USER);
    private final AuthenticatedUser otherUserLogin = TestUsers.principal(11L, Role.USER);
    private final AuthenticatedUser technicianLogin = TestUsers.principal(20L, Role.TECHNICIAN);
    private TicketCategory category;

    @BeforeEach
    void setUp() {
        category = new TicketCategory("Network", null);
        ReflectionTestUtils.setField(category, "id", 1L);
    }

    // --- Ownership -----------------------------------------------------------------------

    @Test
    void requesterCanReadOwnTicket() {
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));

        TicketResponse response = ticketService.getTicket(1L, requesterLogin);

        assertThat(response.requester().id()).isEqualTo(10L);
    }

    @Test
    void otherUserGets404ForSomeoneElsesTicket() {
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));

        assertThatThrownBy(() -> ticketService.getTicket(1L, otherUserLogin))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void otherUserCannotReadActivityHistoryOfSomeoneElsesTicket() {
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));

        assertThatThrownBy(() -> ticketService.findActivities(1L, otherUserLogin))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(activityRepository, never()).findByTicketIdOrderByCreatedAtAscIdAsc(any());
    }

    @Test
    void technicianCanReadAnyTicket() {
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));

        assertThat(ticketService.getTicket(1L, technicianLogin).id()).isEqualTo(1L);
    }

    @Test
    void createdTicketBelongsToCurrentUserAndIsRecordedInHistory() {
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(userRepository.getReferenceById(10L)).thenReturn(requester);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketResponse response = ticketService.createTicket(
                new CreateTicketRequest(" No Wi-Fi ", "Cannot connect", TicketPriority.HIGH, 1L, null), requesterLogin);

        assertThat(response.requester().id()).isEqualTo(10L);
        assertThat(response.title()).isEqualTo("No Wi-Fi");
        assertThat(response.status()).isEqualTo(TicketStatus.OPEN);
        verify(activityService).record(any(Ticket.class), eq(requesterLogin), eq(ActivityType.CREATED), isNull(), eq("OPEN"));
    }

    @Test
    void regularUserCannotLinkAssetAssignedToSomeoneElse() {
        Asset foreignAsset = new Asset("TD-LAP-0002", "Laptop", AssetType.LAPTOP, AssetStatus.IN_USE);
        foreignAsset.setAssignedUser(TestUsers.user(11L, Role.USER));
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(userRepository.getReferenceById(10L)).thenReturn(requester);
        when(assetRepository.findById(2L)).thenReturn(Optional.of(foreignAsset));

        assertThatThrownBy(() -> ticketService.createTicket(
                new CreateTicketRequest("Broken", "Screen broken", TicketPriority.LOW, 1L, 2L), requesterLogin))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(ticketRepository, never()).save(any());
    }

    @Test
    void unknownSortFieldIsRejected() {
        PageRequest sortedBySecret = PageRequest.of(0, 20, Sort.by("requester.passwordHash"));
        TicketFilter noFilter = TicketFilter.search(null);

        assertThatThrownBy(() -> ticketService.findTickets(noFilter, sortedBySecret, technicianLogin))
                .isInstanceOf(BusinessRuleException.class);
    }

    // --- Status workflow -----------------------------------------------------------------

    @Test
    void resolvingTicketSetsResolvedAtAndRecordsHistory() {
        Ticket ticket = ticket(TicketStatus.IN_PROGRESS);
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(ticketRepository.saveAndFlush(ticket)).thenReturn(ticket);

        TicketResponse response = ticketService.changeStatus(1L, TicketStatus.RESOLVED, technicianLogin);

        assertThat(response.status()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(response.resolvedAt()).isNotNull();
        verify(activityService).record(ticket, technicianLogin, ActivityType.STATUS_CHANGED, "IN_PROGRESS", "RESOLVED");
    }

    @Test
    void reopeningResolvedTicketClearsResolvedAt() {
        Ticket ticket = ticket(TicketStatus.RESOLVED);
        ticket.setResolvedAt(java.time.Instant.now());
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(ticketRepository.saveAndFlush(ticket)).thenReturn(ticket);

        ticketService.changeStatus(1L, TicketStatus.IN_PROGRESS, technicianLogin);

        assertThat(ticket.getResolvedAt()).isNull();
    }

    @Test
    void closedTicketCannotBeReopened() {
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket(TicketStatus.CLOSED)));

        assertThatThrownBy(() -> ticketService.changeStatus(1L, TicketStatus.OPEN, technicianLogin))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("CLOSED");
    }

    // --- Assignment ----------------------------------------------------------------------

    @Test
    void ticketCanBeAssignedToTechnician() {
        Ticket ticket = ticket(TicketStatus.OPEN);
        User technician = TestUsers.user(20L, Role.TECHNICIAN);
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));
        when(userRepository.findById(20L)).thenReturn(Optional.of(technician));
        when(ticketRepository.saveAndFlush(ticket)).thenReturn(ticket);

        TicketResponse response = ticketService.assignTicket(1L, 20L, technicianLogin);

        assertThat(response.assignee().id()).isEqualTo(20L);
        verify(activityService).record(ticket, technicianLogin, ActivityType.ASSIGNED, null, "User 20");
    }

    @Test
    void ticketCannotBeAssignedToRegularUser() {
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN)));
        when(userRepository.findById(10L)).thenReturn(Optional.of(requester));

        assertThatThrownBy(() -> ticketService.assignTicket(1L, 10L, technicianLogin))
                .isInstanceOf(BusinessRuleException.class);
    }

    private Ticket ticket(TicketStatus status) {
        Ticket ticket = new Ticket("No Wi-Fi", "Cannot connect", TicketPriority.HIGH, category, requester);
        ReflectionTestUtils.setField(ticket, "id", 1L);
        ticket.setStatus(status);
        return ticket;
    }
}
