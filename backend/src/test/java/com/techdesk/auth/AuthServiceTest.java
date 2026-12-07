package com.techdesk.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.techdesk.TestUsers;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.user.Role;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthService authService;

    @Test
    void emailIsNormalisedBeforeAuthentication() {
        authService.authenticate(new LoginRequest(" Admin@Example.COM ", "secret-password"));

        ArgumentCaptor<UsernamePasswordAuthenticationToken> token =
                ArgumentCaptor.forClass(UsernamePasswordAuthenticationToken.class);
        verify(authenticationManager).authenticate(token.capture());
        assertThat(token.getValue().getName()).isEqualTo("admin@example.com");
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        User user = TestUsers.user(5L, Role.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.changePassword(5L, new ChangePasswordRequest("wrong", "new-password-1")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(user.getPasswordHash()).isEqualTo("hash");
    }

    @Test
    void changePasswordStoresNewHash() {
        User user = TestUsers.user(5L, Role.USER);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("current", "hash")).thenReturn(true);
        when(passwordEncoder.encode(any())).thenReturn("new-hash");

        authService.changePassword(5L, new ChangePasswordRequest("current", "new-password-1"));

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
    }
}
