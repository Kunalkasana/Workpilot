package com.workpilot.authservice.service;

import com.workpilot.authservice.dto.LoginRequest;
import com.workpilot.authservice.dto.RegisterRequest;
import com.workpilot.authservice.entity.User;
import com.workpilot.authservice.exception.EmailAlreadyExistsException;
import com.workpilot.authservice.exception.InvalidCredentialsException;
import com.workpilot.authservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private WorkspaceService workspaceService;

    @InjectMocks
    private AuthServiceImpl authService;

    // ---------- helpers ----------

    private RegisterRequest registerRequest() {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Kunal Kasana");
        request.setEmail("kunal@example.com");
        request.setPassword("password123");
        return request;
    }

    private LoginRequest loginRequest(String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail("kunal@example.com");
        request.setPassword(password);
        return request;
    }

    // ---------- register ----------

    @Test
    void register_newEmail_savesHashedUserAndCreatesDefaultWorkspace() {
        when(userRepository.existsByEmail("kunal@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("hashed-password");
        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        User result = authService.register(registerRequest());

        assertThat(result.getFullName()).isEqualTo("Kunal Kasana");
        assertThat(result.getEmail()).isEqualTo("kunal@example.com");
        assertThat(result.getPasswordHash()).isEqualTo("hashed-password");
        assertThat(result.getPasswordHash()).isNotEqualTo("password123");
        assertThat(result.getEnabled()).isTrue();

        verify(workspaceService).createWorkspace("Kunal Kasana's Workspace", result);
    }

    @Test
    void register_existingEmail_throwsAndCreatesNothing() {
        when(userRepository.existsByEmail("kunal@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(registerRequest()))
                .isInstanceOf(EmailAlreadyExistsException.class)
                .hasMessage("Email is already registered");

        verify(userRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder, workspaceService);
    }

    // ---------- login ----------

    @Test
    void login_correctCredentials_returnsUser() {
        User user = new User("Kunal Kasana", "kunal@example.com", "stored-hash", true);
        when(userRepository.findByEmail("kunal@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "stored-hash")).thenReturn(true);

        User result = authService.login(loginRequest("password123"));

        assertThat(result).isSameAs(user);
    }

    @Test
    void login_unknownEmail_throwsInvalidCredentials() {
        when(userRepository.findByEmail("kunal@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(loginRequest("password123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");

        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void login_disabledAccount_throwsInvalidCredentials() {
        User disabled = new User("Kunal Kasana", "kunal@example.com", "stored-hash", false);
        when(userRepository.findByEmail("kunal@example.com")).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> authService.login(loginRequest("password123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");

        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void login_wrongPassword_throwsInvalidCredentials() {
        User user = new User("Kunal Kasana", "kunal@example.com", "stored-hash", true);
        when(userRepository.findByEmail("kunal@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(loginRequest("wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
    }
}