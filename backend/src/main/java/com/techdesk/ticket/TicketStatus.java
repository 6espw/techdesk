package com.techdesk.ticket;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ticket workflow:
 * <pre>
 * OPEN -------> IN_PROGRESS <------> ON_HOLD
 *   |               |                   |
 *   +-------------> RESOLVED <----------+
 *   |               |    (reopen: back to IN_PROGRESS)
 *   +-------------> CLOSED (final)
 * </pre>
 */
public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    ON_HOLD,
    RESOLVED,
    CLOSED;

    /** Statuses that still need work from the IT team. */
    public static final Set<TicketStatus> UNRESOLVED = EnumSet.of(OPEN, IN_PROGRESS, ON_HOLD);

    public boolean canChangeTo(TicketStatus target) {
        return switch (this) {
            case OPEN -> target == IN_PROGRESS || target == ON_HOLD || target == RESOLVED || target == CLOSED;
            case IN_PROGRESS -> target == OPEN || target == ON_HOLD || target == RESOLVED;
            case ON_HOLD -> target == OPEN || target == IN_PROGRESS || target == RESOLVED;
            case RESOLVED -> target == IN_PROGRESS || target == CLOSED;
            case CLOSED -> false;
        };
    }
}
