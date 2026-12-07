package com.techdesk.notification;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.PageResponse;

/** E-mail notification administration. Every endpoint is restricted to administrators. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationAdminService adminService;

    public NotificationController(NotificationAdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<EmailNotificationResponse> findHistory(
            @RequestParam(required = false) EmailStatus status,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminService.findHistory(status, pageable);
    }

    @GetMapping("/settings")
    @PreAuthorize("hasRole('ADMIN')")
    public NotificationSettingsResponse getSettings() {
        return adminService.getSettings();
    }

    @PostMapping("/test")
    @PreAuthorize("hasRole('ADMIN')")
    public EmailNotificationResponse sendTestEmail(@Valid @RequestBody TestEmailRequest request,
                                                   @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return adminService.sendTestEmail(request.recipient(), currentUser);
    }
}
