package com.techdesk.ticket;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketActivityRepository extends JpaRepository<TicketActivity, Long> {

    List<TicketActivity> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);
}
