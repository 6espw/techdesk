package com.techdesk.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.techdesk.TestUsers;
import com.techdesk.asset.AssetRepository;
import com.techdesk.ticket.Ticket;
import com.techdesk.ticket.TicketCategory;
import com.techdesk.ticket.TicketComment;
import com.techdesk.ticket.TicketCommentRepository;
import com.techdesk.ticket.TicketEvents;
import com.techdesk.ticket.TicketPriority;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.user.Role;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationComposerTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private TicketCommentRepository commentRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AssetRepository assetRepository;

    private NotificationComposer composer;

    private final User requester = TestUsers.user(1L, Role.USER);
    private final User technician = TestUsers.user(2L, Role.TECHNICIAN);
    private final User otherTechnician = TestUsers.user(3L, Role.TECHNICIAN);
    private final User admin = TestUsers.user(4L, Role.ADMIN);
    private Ticket ticket;

    @BeforeEach
    void setUp() {
        NotificationProperties properties = new NotificationProperties(true, "sender@example.edu", "TechDesk",
                List.of(), "http://localhost:5173", 3, Duration.ZERO, null);
        composer = new NotificationComposer(ticketRepository, commentRepository, userRepository, assetRepository, properties);

        ticket = new Ticket("No Wi-Fi", "Cannot connect", TicketPriority.HIGH, new TicketCategory("Network", null), requester);
        ReflectionTestUtils.setField(ticket, "id", 10L);
        ticket.setAssignee(technician);
        when(ticketRepository.findById(10L)).thenReturn(Optional.of(ticket));
        when(userRepository.findByActiveTrueAndRoleInOrderByFullNameAsc(any())).thenReturn(List.of(admin));
        when(userRepository.findById(2L)).thenReturn(Optional.of(technician));
        when(userRepository.findById(3L)).thenReturn(Optional.of(otherTechnician));
    }

    private TicketComment comment(User author, String body, boolean internal) {
        TicketComment comment = new TicketComment(ticket, author, body, internal);
        ReflectionTestUtils.setField(comment, "id", 50L);
        when(commentRepository.findById(50L)).thenReturn(Optional.of(comment));
        return comment;
    }

    private static List<String> recipients(List<EmailMessage> messages) {
        return messages.stream().map(EmailMessage::recipientEmail).toList();
    }

    @Test
    void newTicketNotifiesRequesterAndAdministrators() {
        List<EmailMessage> messages = composer.ticketCreated(new TicketEvents.TicketCreated(10L, 1L));

        assertThat(recipients(messages)).containsExactly(requester.getEmail(), admin.getEmail());
        assertThat(messages).allMatch(m -> m.type() == NotificationType.TICKET_CREATED);
        assertThat(messages.getFirst().content().subject()).startsWith("[TechDesk Test]");
    }

    @Test
    void criticalNewTicketSendsImmediateAdministratorAlert() {
        ticket.setPriority(TicketPriority.CRITICAL);

        List<EmailMessage> messages = composer.ticketCreated(new TicketEvents.TicketCreated(10L, 1L));

        assertThat(messages).anyMatch(m -> m.type() == NotificationType.CRITICAL_TICKET
                && m.recipientEmail().equals(admin.getEmail()));
    }

    @Test
    void reassignmentNotifiesRequesterAndBothTechniciansButNotTheActor() {
        List<EmailMessage> messages = composer.ticketAssigned(new TicketEvents.TicketAssigned(10L, 3L, 2L, 4L, 7L));

        assertThat(recipients(messages)).containsExactlyInAnyOrder(
                requester.getEmail(), technician.getEmail(), otherTechnician.getEmail());
        assertThat(messages).allMatch(m -> m.dedupKey().equals("ticket-assigned:10:v7"));
    }

    @Test
    void publicCommentGoesToParticipantsExceptAuthorAndIsEscaped() {
        comment(technician, "Please restart <b>the router</b>", false);

        List<EmailMessage> messages = composer.commentAdded(new TicketEvents.CommentAdded(10L, 50L, false, 2L));

        assertThat(recipients(messages)).containsExactly(requester.getEmail());
        assertThat(messages.getFirst().content().html()).contains("&lt;b&gt;the router&lt;/b&gt;");
    }

    @Test
    void internalNoteGoesToStaffOnlyWithoutItsText() {
        comment(technician, "Confidential: password policy exception", true);

        List<EmailMessage> messages = composer.commentAdded(new TicketEvents.CommentAdded(10L, 50L, true, 2L));

        assertThat(recipients(messages)).containsExactly(admin.getEmail());
        assertThat(messages.getFirst().type()).isEqualTo(NotificationType.INTERNAL_NOTE);
        assertThat(messages.getFirst().content().html()).doesNotContain("Confidential");
        assertThat(messages.getFirst().content().text()).doesNotContain("Confidential");
    }

    @Test
    void inactiveUsersAreNotNotified() {
        requester.setActive(false);

        List<EmailMessage> messages = composer.statusChanged(new TicketEvents.TicketStatusChanged(
                10L, com.techdesk.ticket.TicketStatus.OPEN, com.techdesk.ticket.TicketStatus.RESOLVED, 4L, 3L));

        assertThat(recipients(messages)).containsExactly(technician.getEmail());
        assertThat(messages.getFirst().type()).isEqualTo(NotificationType.TICKET_RESOLVED);
    }
}
