package com.techdesk.ticket;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.user.UserRepository;

/**
 * Comments and internal notes. Regular users see and write public comments on their own
 * tickets only; internal notes are reserved for staff.
 */
@Service
public class TicketCommentService {

    private final TicketCommentRepository commentRepository;
    private final UserRepository userRepository;
    private final TicketService ticketService;
    private final TicketActivityService activityService;
    private final ApplicationEventPublisher eventPublisher;

    public TicketCommentService(TicketCommentRepository commentRepository, UserRepository userRepository,
                                TicketService ticketService, TicketActivityService activityService,
                                ApplicationEventPublisher eventPublisher) {
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.ticketService = ticketService;
        this.activityService = activityService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<TicketCommentResponse> findComments(Long ticketId, AuthenticatedUser currentUser) {
        ticketService.findAccessibleTicket(ticketId, currentUser);
        List<TicketComment> comments = currentUser.isStaff()
                ? commentRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId)
                : commentRepository.findByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(ticketId);
        return comments.stream().map(TicketCommentResponse::from).toList();
    }

    @Transactional
    public TicketCommentResponse addComment(Long ticketId, CreateCommentRequest request,
                                            AuthenticatedUser currentUser) {
        Ticket ticket = ticketService.findAccessibleTicket(ticketId, currentUser);
        boolean internal = request.isInternalNote();
        if (internal && !currentUser.isStaff()) {
            throw new AccessDeniedException("Only technicians and administrators can write internal notes");
        }
        TicketService.requireNotClosed(ticket);

        TicketComment comment = commentRepository.save(new TicketComment(
                ticket, userRepository.getReferenceById(currentUser.getId()), request.body().trim(), internal));

        // Internal notes are not added to the history, which the requester can also read.
        if (!internal) {
            activityService.record(ticket, currentUser, ActivityType.COMMENT_ADDED, null, null);
        }
        eventPublisher.publishEvent(new TicketEvents.CommentAdded(ticketId, comment.getId(), internal, currentUser.getId()));
        return TicketCommentResponse.from(comment);
    }
}
