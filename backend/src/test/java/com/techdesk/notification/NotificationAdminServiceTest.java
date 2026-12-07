package com.techdesk.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.techdesk.TestUsers;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.user.Role;
import com.techdesk.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class NotificationAdminServiceTest {

    @Mock
    private EmailNotificationRepository repository;

    @Mock
    private EmailDeliveryService deliveryService;

    @Mock
    private UserRepository userRepository;

    private NotificationAdminService service(boolean enabled) {
        NotificationProperties properties = new NotificationProperties(enabled, "sender@example.edu", "TechDesk",
                List.of("tester@example.edu"), "http://localhost:5173", 3, Duration.ZERO, null);
        return new NotificationAdminService(repository, deliveryService, properties, userRepository, "smtp.example.edu", 587);
    }

    @Test
    void testEmailIsRejectedWhileDeliveryIsDisabled() {
        assertThatThrownBy(() -> service(false).sendTestEmail("tester@example.edu", TestUsers.principal(1L, Role.ADMIN)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("disabled");
        verifyNoInteractions(deliveryService);
    }

    @Test
    void testEmailOnlyGoesToAllowlistedRecipients() {
        when(deliveryService.isAllowlisted("stranger@example.edu")).thenReturn(false);

        assertThatThrownBy(() -> service(true).sendTestEmail("stranger@example.edu", TestUsers.principal(1L, Role.ADMIN)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("allowlisted");
    }

    @Test
    void testEmailIsDeliveredToAllowlistedRecipient() {
        when(deliveryService.isAllowlisted("tester@example.edu")).thenReturn(true);
        when(userRepository.findByEmail("tester@example.edu")).thenReturn(Optional.empty());
        when(deliveryService.deliver(any())).thenAnswer(invocation -> {
            EmailNotification notification = new EmailNotification(invocation.getArgument(0));
            notification.markAccepted(java.time.Instant.now());
            return notification;
        });

        EmailNotificationResponse response = service(true).sendTestEmail(" Tester@Example.edu ", TestUsers.principal(1L, Role.ADMIN));

        assertThat(response.status()).isEqualTo(EmailStatus.ACCEPTED);
        assertThat(response.type()).isEqualTo(NotificationType.TEST);
        assertThat(response.subject()).startsWith("[TechDesk Test]");
    }

    @Test
    void settingsNeverContainCredentials() {
        NotificationSettingsResponse settings = service(false).getSettings();

        assertThat(settings.deliveryEnabled()).isFalse();
        assertThat(settings.toString()).doesNotContainIgnoringCase("password");
    }
}
