package com.techdesk.ticket;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketCommentRepository extends JpaRepository<TicketComment, Long> {

    /** All comments including internal notes (for staff). */
    List<TicketComment> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);

    /** Public comments only (for the requester). */
    List<TicketComment> findByTicketIdAndInternalFalseOrderByCreatedAtAscIdAsc(Long ticketId);
}
