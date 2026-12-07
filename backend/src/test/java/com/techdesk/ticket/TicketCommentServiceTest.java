package com.techdesk.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import com.techdesk.TestUsers;
import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.user.Role;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class TicketCommentServiceTest {

    @Mock
    private TicketCommentRepository commentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TicketService ticketService;
    @Mock
    private TicketActivityService activityService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private TicketCommentService commentService;

    private final User requester = TestUsers.user(10L, Role.USER);
    private final AuthenticatedUser requesterLogin = TestUsers.principal(10L, Role.USER);
    private final AuthenticatedUser technicianLogin = TestUsers.principal(20L, Role.TECHNICIAN);
    private final Ticket ticket =
            new Ticket("No Wi-Fi", "Cannot connect", TicketPriority.HIGH, new TicketCategory("Network", null), requester);

    @Test
    void requesterSeesOnlyPublicComments() {
        when(ticketService.findAccessibleTicket(1L, requesterLogin)).thenReturn(ticket);
        when(commentRepository.findByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(1L)).thenReturn(List.of());

        commentService.findComments(1L, requesterLogin);

        verify(commentRepository, never()).findByTicketIdOrderByCreatedAtAscIdAsc(any());
    }

    @Test
    void staffSeesInternalNotesToo() {
        when(ticketService.findAccessibleTicket(1L, technicianLogin)).thenReturn(ticket);
        when(commentRepository.findByTicketIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(List.of());

        commentService.findComments(1L, technicianLogin);

        verify(commentRepository, never()).findByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(any());
    }

    @Test
    void regularUserCannotWriteInternalNote() {
        when(ticketService.findAccessibleTicket(1L, requesterLogin)).thenReturn(ticket);

        assertThatThrownBy(() -> commentService.addComment(1L, new CreateCommentRequest("Secret", true), requesterLogin))
                .isInstanceOf(AccessDeniedException.class);
        verify(commentRepository, never()).save(any());
    }

    @Test
    void userCannotCommentOnSomeoneElsesTicket() {
        AuthenticatedUser otherUser = TestUsers.principal(11L, Role.USER);
        when(ticketService.findAccessibleTicket(1L, otherUser)).thenThrow(new ResourceNotFoundException("Ticket", 1L));

        assertThatThrownBy(() -> commentService.addComment(1L, new CreateCommentRequest("Hi", false), otherUser))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(commentRepository, never()).save(any());
    }

    @Test
    void publicCommentIsSavedAndRecordedInHistory() {
        when(ticketService.findAccessibleTicket(1L, requesterLogin)).thenReturn(ticket);
        when(userRepository.getReferenceById(10L)).thenReturn(requester);
        when(commentRepository.save(any(TicketComment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketCommentResponse response =
                commentService.addComment(1L, new CreateCommentRequest(" Still broken ", false), requesterLogin);

        assertThat(response.body()).isEqualTo("Still broken");
        verify(activityService).record(ticket, requesterLogin, ActivityType.COMMENT_ADDED, null, null);
    }

    @Test
    void internalNoteIsNotRecordedInHistory() {
        when(ticketService.findAccessibleTicket(1L, technicianLogin)).thenReturn(ticket);
        when(userRepository.getReferenceById(20L)).thenReturn(TestUsers.user(20L, Role.TECHNICIAN));
        when(commentRepository.save(any(TicketComment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TicketCommentResponse response =
                commentService.addComment(1L, new CreateCommentRequest("Driver issue", true), technicianLogin);

        assertThat(response.internal()).isTrue();
        verify(activityService, never()).record(any(), any(), any(), any(), any());
    }
}
