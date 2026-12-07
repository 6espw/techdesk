package com.techdesk.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.techdesk.TestUsers;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.ConflictException;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private UserService userService;

    @Test
    void createUserStoresHashedPasswordAndLowercaseEmail() {
        when(userRepository.existsByEmail("new.user@example.com")).thenReturn(false);
        when(passwordEncoder.encode("a-long-password")).thenReturn("bcrypt-hash");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = userService.createUser(new CreateUserRequest(
                " New.User@Example.com ", "New User", Role.USER, "", "a-long-password"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(response.email()).isEqualTo("new.user@example.com");
        assertThat(response.department()).isNull();
    }

    @Test
    void duplicateEmailIsRejected() {
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(
                new CreateUserRequest("taken@example.com", "Someone", Role.USER, null, "a-long-password")))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void administratorCannotDeactivateOwnAccount() {
        when(userRepository.findById(30L)).thenReturn(Optional.of(TestUsers.user(30L, Role.ADMIN)));

        assertThatThrownBy(() -> userService.updateUser(
                30L, new UpdateUserRequest("Admin", Role.ADMIN, null, false), 30L))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void administratorCanChangeAnotherUsersRole() {
        User user = TestUsers.user(5L, Role.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        UserResponse response = userService.updateUser(
                5L, new UpdateUserRequest("Promoted", Role.TECHNICIAN, "IT", true), 30L);

        assertThat(response.role()).isEqualTo(Role.TECHNICIAN);
        assertThat(response.fullName()).isEqualTo("Promoted");
    }

    @Test
    void userWithoutDependentRecordsIsDeletedAndSessionsAreRevoked() {
        User user = TestUsers.user(5L, Role.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(userRepository.hasDependentRecords(5L)).thenReturn(false);

        userService.deleteUser(5L, 30L);

        verify(userRepository).delete(user);
        verify(eventPublisher).publishEvent(new UserEvents.AccessRevoked(5L));
    }

    @Test
    void userWithTicketsOrHistoryIsNotDeleted() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(TestUsers.user(5L, Role.USER)));
        when(userRepository.hasDependentRecords(5L)).thenReturn(true);

        assertThatThrownBy(() -> userService.deleteUser(5L, 30L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Deactivate the account instead");
        verify(userRepository, never()).delete(any(User.class));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void administratorCannotDeleteOwnAccount() {
        when(userRepository.findById(30L)).thenReturn(Optional.of(TestUsers.user(30L, Role.ADMIN)));

        assertThatThrownBy(() -> userService.deleteUser(30L, 30L)).isInstanceOf(BusinessRuleException.class);
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void lastActiveAdministratorCannotBeDeleted() {
        when(userRepository.findById(31L)).thenReturn(Optional.of(TestUsers.user(31L, Role.ADMIN)));
        when(userRepository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> userService.deleteUser(31L, 30L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("active administrator");
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void lastActiveAdministratorCannotBeDeactivatedOrDemoted() {
        when(userRepository.findById(31L)).thenReturn(Optional.of(TestUsers.user(31L, Role.ADMIN)));
        when(userRepository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> userService.updateUser(31L, new UpdateUserRequest("Admin", Role.ADMIN, null, false), 30L))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> userService.updateUser(31L, new UpdateUserRequest("Admin", Role.USER, null, true), 30L))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deactivationRevokesSessionsAndReactivationDoesNot() {
        User user = TestUsers.user(5L, Role.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        userService.updateUser(5L, new UpdateUserRequest("User 5", Role.USER, null, false), 30L);
        verify(eventPublisher).publishEvent(new UserEvents.AccessRevoked(5L));

        userService.updateUser(5L, new UpdateUserRequest("User 5", Role.USER, null, true), 30L);
        assertThat(user.isActive()).isTrue();
        verify(eventPublisher).publishEvent(any(UserEvents.AccessRevoked.class));
    }

    @Test
    void roleChangeRevokesExistingSessions() {
        User user = TestUsers.user(5L, Role.TECHNICIAN);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        userService.updateUser(5L, new UpdateUserRequest("User 5", Role.USER, null, true), 30L);

        verify(eventPublisher).publishEvent(new UserEvents.AccessRevoked(5L));
    }

    @Test
    void unchangedRoleAndStatusKeepSessions() {
        User user = TestUsers.user(5L, Role.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(userRepository.saveAndFlush(user)).thenReturn(user);

        userService.updateUser(5L, new UpdateUserRequest("Renamed", Role.USER, "IT", true), 30L);

        verify(eventPublisher, never()).publishEvent(any(UserEvents.AccessRevoked.class));
    }

    @Test
    void administratorPasswordResetRevokesExistingSessions() {
        User user = TestUsers.user(5L, Role.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("a-new-password")).thenReturn("new-hash");

        userService.resetPassword(5L, new ResetPasswordRequest("a-new-password"));

        verify(eventPublisher).publishEvent(new UserEvents.AccessRevoked(5L));
    }
}
