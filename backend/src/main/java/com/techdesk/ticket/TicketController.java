package com.techdesk.ticket;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.PageResponse;

/**
 * Tickets, their comments and their activity history.
 *
 * <p>Every logged-in user may list, read, create and comment on tickets (regular users only
 * their own, enforced in {@link TicketService}). Changing tickets is reserved for staff.
 */
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final TicketCommentService commentService;

    public TicketController(TicketService ticketService, TicketCommentService commentService) {
        this.ticketService = ticketService;
        this.commentService = commentService;
    }

    @GetMapping
    public PageResponse<TicketResponse> findTickets(
            TicketFilter filter,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ticketService.findTickets(filter, pageable, currentUser);
    }

    @GetMapping("/{id}")
    public TicketResponse getTicket(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ticketService.getTicket(id, currentUser);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse createTicket(@Valid @RequestBody CreateTicketRequest request,
                                       @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ticketService.createTicket(request, currentUser);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public TicketResponse updateTicket(@PathVariable Long id, @Valid @RequestBody UpdateTicketRequest request,
                                       @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ticketService.updateTicket(id, request, currentUser);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public TicketResponse changeStatus(@PathVariable Long id, @Valid @RequestBody ChangeTicketStatusRequest request,
                                       @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ticketService.changeStatus(id, request.status(), currentUser);
    }

    @PutMapping("/{id}/assignee")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public TicketResponse assignTicket(@PathVariable Long id, @RequestBody AssignTicketRequest request,
                                       @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ticketService.assignTicket(id, request.assigneeId(), currentUser);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteTicket(@PathVariable Long id) {
        ticketService.deleteTicket(id);
    }

    @GetMapping("/{id}/comments")
    public List<TicketCommentResponse> findComments(@PathVariable Long id,
                                                    @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return commentService.findComments(id, currentUser);
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketCommentResponse addComment(@PathVariable Long id, @Valid @RequestBody CreateCommentRequest request,
                                            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return commentService.addComment(id, request, currentUser);
    }

    @GetMapping("/{id}/activities")
    public List<TicketActivityResponse> findActivities(@PathVariable Long id,
                                                       @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return ticketService.findActivities(id, currentUser);
    }
}
