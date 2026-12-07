package com.techdesk.notification;

import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.PageResponse;

/** The current user's in-app notifications. Every user only ever sees their own. */
@RestController
@RequestMapping("/api/inbox")
public class InboxController {

    private final InAppNotificationService service;

    public InboxController(InAppNotificationService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<InAppNotificationResponse> findMine(
            @RequestParam(defaultValue = "false") boolean unread,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return service.findMine(currentUser.getId(), unread, pageable);
    }

    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Long> countUnread(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return Map.of("unread", service.countUnread(currentUser.getId()));
    }

    @PutMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public InAppNotificationResponse markRead(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return service.markRead(id, currentUser.getId());
    }

    @PutMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        return Map.of("updated", service.markAllRead(currentUser.getId()));
    }
}
