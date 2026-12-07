package com.techdesk.ticket;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.user.UserRepository;

/**
 * Writes entries to a ticket's activity history. Called by the other ticket services in the
 * same transaction as the change itself, so a change is never saved without its history entry.
 */
@Service
public class TicketActivityService {

    private final TicketActivityRepository activityRepository;
    private final UserRepository userRepository;

    public TicketActivityService(TicketActivityRepository activityRepository, UserRepository userRepository) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void record(Ticket ticket, AuthenticatedUser actor, ActivityType type, String oldValue, String newValue) {
        // getReferenceById avoids a SELECT: only the user's id is needed for the foreign key.
        activityRepository.save(new TicketActivity(
                ticket, userRepository.getReferenceById(actor.getId()), type, oldValue, newValue));
    }
}
