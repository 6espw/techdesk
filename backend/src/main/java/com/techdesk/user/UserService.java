package com.techdesk.user;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import jakarta.persistence.criteria.Predicate;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.ConflictException;
import com.techdesk.common.PageResponse;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.common.SortValidator;
import com.techdesk.common.TextNormalizer;

/**
 * User management for administrators.
 */
@Service
public class UserService {

    private static final Set<String> SORTABLE_PROPERTIES =
            Set.of("id", "email", "fullName", "role", "department", "createdAt");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> findUsers(String search, Role role, Boolean active, Pageable pageable) {
        SortValidator.requireAllowed(pageable, SORTABLE_PROPERTIES);
        Page<UserResponse> page = userRepository.findAll(matching(search, role, active), pageable)
                .map(UserResponse::from);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(Long id) {
        return UserResponse.from(findUser(id));
    }

    /** Active technicians and administrators, i.e. everyone a ticket can be assigned to. */
    @Transactional(readOnly = true)
    public List<UserSummary> findAssignableUsers() {
        return userRepository.findByActiveTrueAndRoleInOrderByFullNameAsc(List.of(Role.ADMIN, Role.TECHNICIAN))
                .stream()
                .map(UserSummary::from)
                .toList();
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = TextNormalizer.normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("A user with e-mail " + email + " already exists");
        }

        User user = new User(
                email,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                request.role(),
                TextNormalizer.trimToNull(request.department()));
        User saved = userRepository.save(user);
        eventPublisher.publishEvent(new UserEvents.AccountCreated(saved.getId()));
        return UserResponse.from(saved);
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request, Long currentUserId) {
        User user = findUser(id);

        // Prevents an administrator from locking themselves out by accident.
        boolean editingOwnAccount = user.getId().equals(currentUserId);
        if (editingOwnAccount && (request.role() != Role.ADMIN || !request.active())) {
            throw new BusinessRuleException(
                    "You cannot remove your own administrator role or deactivate your own account");
        }
        boolean losesAdminAccess = user.getRole() == Role.ADMIN && user.isActive()
                && (request.role() != Role.ADMIN || !request.active());
        if (losesAdminAccess) {
            requireAnotherActiveAdministrator();
        }
        boolean deactivated = user.isActive() && !request.active();
        // A role change takes effect at the next login, so existing sessions must end.
        boolean roleChanged = user.getRole() != request.role();

        user.setFullName(request.fullName().trim());
        user.setRole(request.role());
        user.setDepartment(TextNormalizer.trimToNull(request.department()));
        user.setActive(request.active());
        UserResponse response = UserResponse.from(userRepository.saveAndFlush(user));
        if (deactivated || roleChanged) {
            eventPublisher.publishEvent(new UserEvents.AccessRevoked(user.getId()));
        }
        return response;
    }

    @Transactional
    public void resetPassword(Long id, ResetPasswordRequest request) {
        User user = findUser(id);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        eventPublisher.publishEvent(new UserEvents.PasswordReset(user.getId(), Instant.now()));
        // Whoever knew the old password must not stay signed in.
        eventPublisher.publishEvent(new UserEvents.AccessRevoked(user.getId()));
    }

    /**
     * Permanently deletes a user that nothing refers to. Users with tickets, comments, history or
     * assigned assets must be deactivated instead (409 Conflict), so historical data stays complete.
     */
    @Transactional
    public void deleteUser(Long id, Long currentUserId) {
        User user = findUser(id);
        if (user.getId().equals(currentUserId)) {
            throw new BusinessRuleException("You cannot delete your own account");
        }
        if (user.getRole() == Role.ADMIN && user.isActive()) {
            requireAnotherActiveAdministrator();
        }
        if (userRepository.hasDependentRecords(id)) {
            throw new ConflictException(user.getFullName() + " is linked to tickets, comments, history or assets "
                    + "and cannot be deleted. Deactivate the account instead.");
        }
        try {
            userRepository.delete(user);
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // Safety net: a foreign key added later still prevents losing data.
            throw new ConflictException(user.getFullName() + " is still referenced and cannot be deleted. "
                    + "Deactivate the account instead.");
        }
        eventPublisher.publishEvent(new UserEvents.AccessRevoked(id));
    }

    /** At least one active administrator must always remain, or nobody could manage users. */
    private void requireAnotherActiveAdministrator() {
        if (userRepository.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new BusinessRuleException("At least one active administrator must remain");
        }
    }

    private User findUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    /** Builds the WHERE clause for the optional list filters. */
    private static Specification<User> matching(String search, Role role, Boolean active) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (StringUtils.hasText(search)) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern)));
            }
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
