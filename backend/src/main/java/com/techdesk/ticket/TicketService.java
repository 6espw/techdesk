package com.techdesk.ticket;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import jakarta.persistence.criteria.Predicate;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.techdesk.asset.Asset;
import com.techdesk.asset.AssetRepository;
import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.PageResponse;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.common.SortValidator;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

/**
 * Ticket business rules.
 *
 * <p><b>Ownership:</b> regular users ({@code USER}) can only see and comment on tickets they
 * requested. Technicians and administrators see all tickets. Role checks for individual
 * endpoints are declared in {@link TicketController}.
 */
@Service
public class TicketService {

    private static final Set<String> SORTABLE_PROPERTIES =
            Set.of("id", "title", "status", "priority", "createdAt", "updatedAt");

    private final TicketRepository ticketRepository;
    private final TicketCategoryRepository categoryRepository;
    private final TicketActivityRepository activityRepository;
    private final UserRepository userRepository;
    private final AssetRepository assetRepository;
    private final TicketActivityService activityService;
    private final ApplicationEventPublisher eventPublisher;

    public TicketService(TicketRepository ticketRepository, TicketCategoryRepository categoryRepository,
                         TicketActivityRepository activityRepository, UserRepository userRepository,
                         AssetRepository assetRepository, TicketActivityService activityService,
                         ApplicationEventPublisher eventPublisher) {
        this.ticketRepository = ticketRepository;
        this.categoryRepository = categoryRepository;
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
        this.assetRepository = assetRepository;
        this.activityService = activityService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketResponse> findTickets(TicketFilter filter, Pageable pageable,
                                                    AuthenticatedUser currentUser) {
        SortValidator.requireAllowed(pageable, SORTABLE_PROPERTIES);
        // Regular users only ever see their own tickets, whatever filter they send.
        Long requesterId = currentUser.isStaff() ? null : currentUser.getId();
        Page<TicketResponse> page = ticketRepository.findAll(matching(filter, requesterId), pageable)
                .map(TicketResponse::from);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public TicketResponse getTicket(Long id, AuthenticatedUser currentUser) {
        return TicketResponse.from(findAccessibleTicket(id, currentUser));
    }

    @Transactional(readOnly = true)
    public List<TicketActivityResponse> findActivities(Long ticketId, AuthenticatedUser currentUser) {
        findAccessibleTicket(ticketId, currentUser);
        return activityRepository.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId).stream()
                .map(TicketActivityResponse::from)
                .toList();
    }

    @Transactional
    public TicketResponse createTicket(CreateTicketRequest request, AuthenticatedUser currentUser) {
        Ticket ticket = new Ticket(
                request.title().trim(),
                request.description().trim(),
                request.priority(),
                findActiveCategory(request.categoryId()),
                userRepository.getReferenceById(currentUser.getId()));
        ticket.setAsset(findLinkableAsset(request.assetId(), currentUser));

        Ticket saved = ticketRepository.save(ticket);
        activityService.record(saved, currentUser, ActivityType.CREATED, null, saved.getStatus().name());
        eventPublisher.publishEvent(new TicketEvents.TicketCreated(saved.getId(), currentUser.getId()));
        return TicketResponse.from(saved);
    }

    /** Staff only. Records every change of priority, category and asset in the history. */
    @Transactional
    public TicketResponse updateTicket(Long id, UpdateTicketRequest request, AuthenticatedUser currentUser) {
        Ticket ticket = findTicket(id);
        requireNotClosed(ticket);

        ticket.setTitle(request.title().trim());
        ticket.setDescription(request.description().trim());

        if (ticket.getPriority() != request.priority()) {
            activityService.record(ticket, currentUser, ActivityType.PRIORITY_CHANGED,
                    ticket.getPriority().name(), request.priority().name());
            if (request.priority() == TicketPriority.CRITICAL) {
                eventPublisher.publishEvent(new TicketEvents.TicketBecameCritical(ticket.getId(), currentUser.getId()));
            }
            ticket.setPriority(request.priority());
        }

        if (!ticket.getCategory().getId().equals(request.categoryId())) {
            TicketCategory newCategory = findActiveCategory(request.categoryId());
            activityService.record(ticket, currentUser, ActivityType.CATEGORY_CHANGED,
                    ticket.getCategory().getName(), newCategory.getName());
            ticket.setCategory(newCategory);
        }

        Long currentAssetId = ticket.getAsset() == null ? null : ticket.getAsset().getId();
        if (!Objects.equals(currentAssetId, request.assetId())) {
            Asset newAsset = findLinkableAsset(request.assetId(), currentUser);
            activityService.record(ticket, currentUser, ActivityType.ASSET_LINKED,
                    assetTagOf(ticket.getAsset()), assetTagOf(newAsset));
            ticket.setAsset(newAsset);
        }

        return TicketResponse.from(ticketRepository.saveAndFlush(ticket));
    }

    /** Staff only. Enforces the workflow defined in {@link TicketStatus#canChangeTo}. */
    @Transactional
    public TicketResponse changeStatus(Long id, TicketStatus newStatus, AuthenticatedUser currentUser) {
        Ticket ticket = findTicket(id);
        TicketStatus oldStatus = ticket.getStatus();
        if (oldStatus == newStatus) {
            return TicketResponse.from(ticket);
        }
        if (!oldStatus.canChangeTo(newStatus)) {
            throw new BusinessRuleException("A ticket cannot move from " + oldStatus + " to " + newStatus);
        }

        Instant now = Instant.now();
        if (newStatus == TicketStatus.RESOLVED) {
            ticket.setResolvedAt(now);
        } else if (newStatus == TicketStatus.CLOSED) {
            if (ticket.getResolvedAt() == null) {
                ticket.setResolvedAt(now);
            }
            ticket.setClosedAt(now);
        } else {
            // Back to OPEN, IN_PROGRESS or ON_HOLD: the ticket is (again) unresolved.
            ticket.setResolvedAt(null);
        }
        ticket.setStatus(newStatus);

        activityService.record(ticket, currentUser, ActivityType.STATUS_CHANGED, oldStatus.name(), newStatus.name());
        Ticket saved = ticketRepository.saveAndFlush(ticket);
        eventPublisher.publishEvent(new TicketEvents.TicketStatusChanged(
                saved.getId(), oldStatus, newStatus, currentUser.getId(), saved.getVersion()));
        return TicketResponse.from(saved);
    }

    /** Staff only. Tickets can be assigned to active technicians and administrators. */
    @Transactional
    public TicketResponse assignTicket(Long id, Long assigneeId, AuthenticatedUser currentUser) {
        Ticket ticket = findTicket(id);
        requireNotClosed(ticket);
        User oldAssignee = ticket.getAssignee();

        if (assigneeId == null) {
            if (oldAssignee != null) {
                activityService.record(ticket, currentUser, ActivityType.UNASSIGNED, oldAssignee.getFullName(), null);
                ticket.setAssignee(null);
            }
        } else if (oldAssignee == null || !oldAssignee.getId().equals(assigneeId)) {
            User newAssignee = userRepository.findById(assigneeId)
                    .orElseThrow(() -> new ResourceNotFoundException("User", assigneeId));
            if (!newAssignee.isActive() || !newAssignee.getRole().isStaff()) {
                throw new BusinessRuleException(
                        "Tickets can only be assigned to active technicians or administrators");
            }
            activityService.record(ticket, currentUser, ActivityType.ASSIGNED,
                    oldAssignee == null ? null : oldAssignee.getFullName(), newAssignee.getFullName());
            ticket.setAssignee(newAssignee);
        }

        Ticket saved = ticketRepository.saveAndFlush(ticket);
        Long oldAssigneeId = oldAssignee == null ? null : oldAssignee.getId();
        Long newAssigneeId = saved.getAssignee() == null ? null : saved.getAssignee().getId();
        if (!Objects.equals(oldAssigneeId, newAssigneeId)) {
            eventPublisher.publishEvent(new TicketEvents.TicketAssigned(
                    saved.getId(), oldAssigneeId, newAssigneeId, currentUser.getId(), saved.getVersion()));
        }
        return TicketResponse.from(saved);
    }

    /** Administrators only. Comments and history are deleted with the ticket (ON DELETE CASCADE). */
    @Transactional
    public void deleteTicket(Long id) {
        ticketRepository.delete(findTicket(id));
    }

    /**
     * Loads a ticket the current user is allowed to see. Also used by {@link TicketCommentService}.
     * For a ticket that belongs to someone else, a regular user gets 404 (not 403), so they
     * cannot find out which ticket numbers exist.
     *
     * <p>Public (not package-private) because Spring calls it through a transactional proxy.
     */
    public Ticket findAccessibleTicket(Long id, AuthenticatedUser currentUser) {
        Ticket ticket = findTicket(id);
        boolean isRequester = ticket.getRequester().getId().equals(currentUser.getId());
        if (!currentUser.isStaff() && !isRequester) {
            throw new ResourceNotFoundException("Ticket", id);
        }
        return ticket;
    }

    static void requireNotClosed(Ticket ticket) {
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new BusinessRuleException("Closed tickets cannot be changed");
        }
    }

    private Ticket findTicket(Long id) {
        return ticketRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Ticket", id));
    }

    private TicketCategory findActiveCategory(Long categoryId) {
        TicketCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", categoryId));
        if (!category.isActive()) {
            throw new BusinessRuleException("Category " + category.getName() + " is no longer in use");
        }
        return category;
    }

    /** Staff may link any asset; regular users only assets assigned to them. */
    private Asset findLinkableAsset(Long assetId, AuthenticatedUser currentUser) {
        if (assetId == null) {
            return null;
        }
        Asset asset = assetRepository.findById(assetId)
                .orElseThrow(() -> new ResourceNotFoundException("Asset", assetId));
        boolean assignedToCurrentUser = asset.getAssignedUser() != null
                && asset.getAssignedUser().getId().equals(currentUser.getId());
        if (!currentUser.isStaff() && !assignedToCurrentUser) {
            throw new ResourceNotFoundException("Asset", assetId);
        }
        return asset;
    }

    private static String assetTagOf(Asset asset) {
        return asset == null ? null : asset.getAssetTag();
    }

    /** Builds the WHERE clause for the optional list filters. */
    private static Specification<Ticket> matching(TicketFilter filter, Long requesterId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (requesterId != null) {
                predicates.add(cb.equal(root.get("requester").get("id"), requesterId));
            }
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (Boolean.TRUE.equals(filter.resolved()) || filter.resolvedSince() != null) {
                predicates.add(cb.isNotNull(root.get("resolvedAt")));
            }
            if (filter.resolvedSince() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("resolvedAt"),
                        filter.resolvedSince().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
            }
            if (Boolean.TRUE.equals(filter.unresolved())) {
                predicates.add(root.get("status").in(TicketStatus.UNRESOLVED));
            }
            if (filter.priority() != null) {
                predicates.add(cb.equal(root.get("priority"), filter.priority()));
            }
            if (filter.categoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), filter.categoryId()));
            }
            if (filter.assigneeId() != null) {
                predicates.add(cb.equal(root.get("assignee").get("id"), filter.assigneeId()));
            }
            if (Boolean.TRUE.equals(filter.unassigned())) {
                predicates.add(cb.isNull(root.get("assignee")));
            }
            if (filter.assetId() != null) {
                predicates.add(cb.equal(root.get("asset").get("id"), filter.assetId()));
            }
            if (StringUtils.hasText(filter.search())) {
                String pattern = "%" + filter.search().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
