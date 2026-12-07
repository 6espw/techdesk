package com.techdesk.notification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.techdesk.asset.Asset;
import com.techdesk.asset.AssetRepository;
import com.techdesk.asset.AssetStatus;
import com.techdesk.ticket.Ticket;
import com.techdesk.ticket.TicketComment;
import com.techdesk.ticket.TicketCommentRepository;
import com.techdesk.ticket.TicketEvents;
import com.techdesk.ticket.TicketPriority;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.ticket.TicketStatus;
import com.techdesk.user.Role;
import com.techdesk.user.User;
import com.techdesk.user.UserEvents;
import com.techdesk.user.UserRepository;

/**
 * Decides WHO is notified about an event and WHAT the e-mail says. It only reads data and
 * returns messages; {@link EmailDeliveryService} sends them.
 *
 * <p>General rules: inactive users are never notified, and the person who caused an event
 * does not get an e-mail about their own action (except the confirmation of their own new ticket).
 * Internal notes go to staff only, and their text is never included in an e-mail.
 */
@Service
@Transactional(readOnly = true)
public class NotificationComposer {

    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final TicketRepository ticketRepository;
    private final TicketCommentRepository commentRepository;
    private final UserRepository userRepository;
    private final AssetRepository assetRepository;
    private final NotificationProperties properties;

    public NotificationComposer(TicketRepository ticketRepository, TicketCommentRepository commentRepository,
                                UserRepository userRepository, AssetRepository assetRepository,
                                NotificationProperties properties) {
        this.ticketRepository = ticketRepository;
        this.commentRepository = commentRepository;
        this.userRepository = userRepository;
        this.assetRepository = assetRepository;
        this.properties = properties;
    }

    // Accounts

    public List<EmailMessage> accountCreated(UserEvents.AccountCreated event) {
        return userRepository.findById(event.userId()).filter(User::isActive).map(user -> List.of(message(
                user, NotificationType.ACCOUNT_CREATED, "account-created:" + user.getId(), null, null,
                EmailTemplate.of("Account created", "Your TechDesk account is ready")
                        .paragraph("Hello " + user.getFullName() + ", an administrator created a TechDesk account for you.")
                        .detail("Sign-in e-mail", user.getEmail())
                        .detail("Role", label(user.getRole()))
                        .paragraph("Your administrator will give you your initial password through a separate, secure "
                                + "channel. TechDesk never sends passwords by e-mail.")
                        .action("Open TechDesk", properties.appUrl() + "/login")
                        .render("Your TechDesk account is ready"))))
                .orElse(List.of());
    }

    public List<EmailMessage> passwordReset(UserEvents.PasswordReset event) {
        return userRepository.findById(event.userId()).filter(User::isActive).map(user -> List.of(message(
                user, NotificationType.PASSWORD_RESET, "password-reset:" + user.getId() + ":" + event.resetAt().toEpochMilli(),
                null, null,
                EmailTemplate.of("Security notice", "Your password was reset")
                        .paragraph("An administrator set a new password for your TechDesk account on "
                                + DATE_TIME.format(event.resetAt()) + ".")
                        .paragraph("Ask your administrator for the new password through a secure channel. "
                                + "If you did not expect this change, contact your IT administrator.")
                        .action("Open TechDesk", properties.appUrl() + "/login")
                        .render("Your TechDesk password was reset"))))
                .orElse(List.of());
    }

    // Tickets

    public List<EmailMessage> ticketCreated(TicketEvents.TicketCreated event) {
        Ticket ticket = ticketRepository.findById(event.ticketId()).orElse(null);
        if (ticket == null) {
            return List.of();
        }
        List<EmailMessage> messages = new ArrayList<>();
        User requester = ticket.getRequester();
        if (requester.isActive()) {
            messages.add(message(requester, NotificationType.TICKET_CREATED, "ticket-created:" + ticket.getId(), ticket, null,
                    ticketTemplate(ticket, "Ticket received", "We received your ticket")
                            .paragraph("Your request was logged. A technician will pick it up and keep you informed.")
                            .render("Ticket #" + ticket.getId() + " received: " + ticket.getTitle())));
        }
        if (ticket.getPriority() == TicketPriority.CRITICAL) {
            messages.addAll(criticalAlert(ticket, event.actorId()));
        } else {
            for (User admin : recipients(event.actorId(), admins())) {
                if (!admin.getId().equals(requester.getId())) {
                    messages.add(message(admin, NotificationType.TICKET_CREATED, "ticket-created:" + ticket.getId(), ticket, null,
                            ticketTemplate(ticket, "New ticket", "New ticket from " + requester.getFullName())
                                    .render("New ticket #" + ticket.getId() + ": " + ticket.getTitle())));
                }
            }
        }
        return messages;
    }

    public List<EmailMessage> ticketBecameCritical(TicketEvents.TicketBecameCritical event) {
        return ticketRepository.findById(event.ticketId())
                .map(ticket -> criticalAlert(ticket, event.actorId()))
                .orElse(List.of());
    }

    public List<EmailMessage> ticketAssigned(TicketEvents.TicketAssigned event) {
        Ticket ticket = ticketRepository.findById(event.ticketId()).orElse(null);
        if (ticket == null) {
            return List.of();
        }
        String key = "ticket-assigned:" + ticket.getId() + ":v" + event.version();
        User newAssignee = event.newAssigneeId() == null ? null : userRepository.findById(event.newAssigneeId()).orElse(null);
        User oldAssignee = event.previousAssigneeId() == null ? null : userRepository.findById(event.previousAssigneeId()).orElse(null);
        String assigneeName = newAssignee == null ? "nobody (unassigned)" : newAssignee.getFullName();

        List<EmailMessage> messages = new ArrayList<>();
        for (User user : recipients(event.actorId(), List.of(ticket.getRequester()))) {
            messages.add(message(user, NotificationType.TICKET_ASSIGNED, key, ticket, null,
                    ticketTemplate(ticket, "Ticket update", newAssignee == null
                            ? "Your ticket is waiting for a technician"
                            : newAssignee.getFullName() + " is handling your ticket")
                            .render("Ticket #" + ticket.getId() + " assigned: " + ticket.getTitle())));
        }
        for (User user : recipients(event.actorId(), listOf(newAssignee))) {
            messages.add(message(user, NotificationType.TICKET_ASSIGNED, key, ticket, null,
                    ticketTemplate(ticket, "Ticket assigned", "A ticket was assigned to you")
                            .render("Ticket #" + ticket.getId() + " assigned to you: " + ticket.getTitle())));
        }
        for (User user : recipients(event.actorId(), listOf(oldAssignee))) {
            messages.add(message(user, NotificationType.TICKET_ASSIGNED, key, ticket, null,
                    ticketTemplate(ticket, "Ticket reassigned", "A ticket is no longer assigned to you")
                            .paragraph("It is now assigned to " + assigneeName + ".")
                            .render("Ticket #" + ticket.getId() + " reassigned: " + ticket.getTitle())));
        }
        return messages;
    }

    public List<EmailMessage> statusChanged(TicketEvents.TicketStatusChanged event) {
        Ticket ticket = ticketRepository.findById(event.ticketId()).orElse(null);
        if (ticket == null) {
            return List.of();
        }
        NotificationType type = switch (event.newStatus()) {
            case RESOLVED -> NotificationType.TICKET_RESOLVED;
            case CLOSED -> NotificationType.TICKET_CLOSED;
            default -> NotificationType.TICKET_STATUS_CHANGED;
        };
        String heading = switch (event.newStatus()) {
            case RESOLVED -> "Ticket resolved";
            case CLOSED -> "Ticket closed";
            default -> "Status changed to " + label(event.newStatus());
        };
        String key = "ticket-status:" + ticket.getId() + ":v" + event.version();
        return recipients(event.actorId(), listOf(ticket.getRequester(), ticket.getAssignee())).stream()
                .map(user -> message(user, type, key, ticket, null,
                        ticketTemplate(ticket, "Status update", heading)
                                .paragraph("The status changed from " + label(event.oldStatus()) + " to "
                                        + label(event.newStatus()) + ".")
                                .render("Ticket #" + ticket.getId() + " " + label(event.newStatus()).toLowerCase(Locale.ROOT)
                                        + ": " + ticket.getTitle())))
                .toList();
    }

    public List<EmailMessage> commentAdded(TicketEvents.CommentAdded event) {
        TicketComment comment = commentRepository.findById(event.commentId()).orElse(null);
        if (comment == null) {
            return List.of();
        }
        Ticket ticket = comment.getTicket();
        String key = "comment:" + comment.getId();
        String author = comment.getAuthor().getFullName();

        if (comment.isInternal()) {
            // Staff only, and the note itself stays inside TechDesk.
            List<User> staff = new ArrayList<>(admins());
            staff.addAll(listOf(ticket.getAssignee()));
            return recipients(event.actorId(), staff).stream()
                    .filter(user -> user.getRole().isStaff())
                    .map(user -> message(user, NotificationType.INTERNAL_NOTE, key, ticket, null,
                            ticketTemplate(ticket, "Internal note · staff only", author + " added an internal note")
                                    .paragraph("Internal notes are confidential and are not included in e-mails. "
                                            + "Sign in to TechDesk to read it.")
                                    .render("Internal note on ticket #" + ticket.getId() + ": " + ticket.getTitle())))
                    .toList();
        }
        return recipients(event.actorId(), listOf(ticket.getRequester(), ticket.getAssignee())).stream()
                .map(user -> message(user, NotificationType.PUBLIC_COMMENT, key, ticket, null,
                        ticketTemplate(ticket, "New comment", author + " commented on a ticket")
                                .quote("Comment", comment.getBody())
                                .render("New comment on ticket #" + ticket.getId() + ": " + ticket.getTitle())))
                .toList();
    }

    // Scheduled checks

    /**
     * Unresolved tickets that stayed unassigned or open for longer than the configured thresholds.
     * Only tickets that crossed a threshold within the look-back period are considered, so enabling
     * notifications on an existing database does not produce a flood of alerts for old tickets.
     */
    public List<EmailMessage> ticketEscalations(Instant now) {
        NotificationProperties.Escalation escalation = properties.escalation();
        List<EmailMessage> messages = new ArrayList<>();
        List<User> admins = admins();

        Instant unassignedBefore = now.minus(escalation.unassignedAfter());
        for (Ticket ticket : ticketRepository.findByAssigneeIsNullAndStatusInAndCreatedAtBetween(
                TicketStatus.UNRESOLVED, unassignedBefore.minus(escalation.lookback()), unassignedBefore)) {
            for (User admin : recipients(null, admins)) {
                messages.add(message(admin, NotificationType.UNASSIGNED_ESCALATION, "escalation-unassigned:" + ticket.getId(),
                        ticket, null,
                        ticketTemplate(ticket, "Escalation", "Ticket still unassigned")
                                .paragraph("This ticket has had no assignee for more than "
                                        + hours(escalation.unassignedAfter()) + ". Please assign a technician.")
                                .critical()
                                .render("Unassigned ticket #" + ticket.getId() + ": " + ticket.getTitle())));
            }
        }

        Instant overdueBefore = now.minus(escalation.overdueAfter());
        for (Ticket ticket : ticketRepository.findByStatusInAndCreatedAtBetween(
                TicketStatus.UNRESOLVED, overdueBefore.minus(escalation.lookback()), overdueBefore)) {
            List<User> people = new ArrayList<>(admins);
            people.addAll(listOf(ticket.getAssignee()));
            for (User user : recipients(null, people)) {
                messages.add(message(user, NotificationType.OVERDUE_ESCALATION, "escalation-overdue:" + ticket.getId(),
                        ticket, null,
                        ticketTemplate(ticket, "Escalation", "Ticket is overdue")
                                .paragraph("This ticket has been unresolved for more than "
                                        + hours(escalation.overdueAfter()) + ".")
                                .critical()
                                .render("Overdue ticket #" + ticket.getId() + ": " + ticket.getTitle())));
            }
        }
        return messages;
    }

    /** Assets (not retired) whose warranty ends within the configured number of days. */
    public List<EmailMessage> warrantyAlerts(LocalDate today) {
        List<EmailMessage> messages = new ArrayList<>();
        List<User> admins = recipients(null, admins());
        for (Asset asset : assetRepository.findByWarrantyExpiresOnBetweenAndStatusNotOrderByWarrantyExpiresOnAsc(
                today, today.plusDays(properties.escalation().warrantyDays()), AssetStatus.RETIRED)) {
            for (User admin : admins) {
                messages.add(message(admin, NotificationType.WARRANTY_EXPIRING,
                        "warranty:" + asset.getId() + ":" + asset.getWarrantyExpiresOn(), null, asset.getId(),
                        EmailTemplate.of("Asset warranty", "Warranty expires soon")
                                .detail("Asset", asset.getAssetTag() + " · " + asset.getName())
                                .detail("Status", label(asset.getStatus()))
                                .detail("Warranty until", DATE.format(asset.getWarrantyExpiresOn()))
                                .detail("Assigned to", asset.getAssignedUser() == null ? "Nobody" : asset.getAssignedUser().getFullName())
                                .paragraph("Plan a renewal or replacement before the warranty ends.")
                                .action("Open asset", properties.appUrl() + "/assets/" + asset.getId())
                                .render("Warranty of " + asset.getAssetTag() + " expires on "
                                        + DATE.format(asset.getWarrantyExpiresOn()))));
            }
        }
        return messages;
    }

    // Helpers

    private List<EmailMessage> criticalAlert(Ticket ticket, Long actorId) {
        return recipients(actorId, admins()).stream()
                .map(admin -> message(admin, NotificationType.CRITICAL_TICKET, "ticket-critical:" + ticket.getId(), ticket, null,
                        ticketTemplate(ticket, "Critical ticket", "Critical ticket needs immediate attention")
                                .critical()
                                .render("CRITICAL ticket #" + ticket.getId() + ": " + ticket.getTitle())))
                .toList();
    }

    private EmailTemplate ticketTemplate(Ticket ticket, String eyebrow, String heading) {
        EmailTemplate template = EmailTemplate.of(eyebrow, heading)
                .detail("Ticket", "#" + ticket.getId() + " · " + ticket.getTitle())
                .detail("Status", label(ticket.getStatus()))
                .detail("Priority", label(ticket.getPriority()))
                .detail("Category", ticket.getCategory().getName())
                .detail("Requester", ticket.getRequester().getFullName())
                .detail("Assigned to", ticket.getAssignee() == null ? "Unassigned" : ticket.getAssignee().getFullName())
                .action("Open ticket", properties.appUrl() + "/tickets/" + ticket.getId());
        if (ticket.getPriority() == TicketPriority.CRITICAL) {
            template.critical();
        }
        return template;
    }

    private EmailMessage message(User recipient, NotificationType type, String dedupKey, Ticket ticket, Long assetId,
                                 EmailContent content) {
        return new EmailMessage(type, dedupKey, recipient.getEmail(), recipient.getId(),
                ticket == null ? null : ticket.getId(), assetId, content);
    }

    private List<User> admins() {
        return userRepository.findByActiveTrueAndRoleInOrderByFullNameAsc(List.of(Role.ADMIN));
    }

    /** Active users without duplicates, minus the person who caused the event. */
    static List<User> recipients(Long actorId, List<User> candidates) {
        Map<Long, User> unique = new LinkedHashMap<>();
        candidates.stream()
                .filter(Objects::nonNull)
                .filter(User::isActive)
                .filter(user -> !user.getId().equals(actorId))
                .forEach(user -> unique.putIfAbsent(user.getId(), user));
        return new ArrayList<>(unique.values());
    }

    private static List<User> listOf(User... users) {
        List<User> list = new ArrayList<>();
        for (User user : users) {
            if (user != null) {
                list.add(user);
            }
        }
        return list;
    }

    /** {@code IN_PROGRESS} → "In progress". */
    static String label(Enum<?> value) {
        String text = value.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String hours(java.time.Duration duration) {
        long hours = duration.toHours();
        return hours == 1 ? "1 hour" : hours + " hours";
    }
}
