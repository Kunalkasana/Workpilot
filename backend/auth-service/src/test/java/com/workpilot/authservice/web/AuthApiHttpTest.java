package com.workpilot.authservice.web;

import com.workpilot.authservice.config.SecurityConfig;
import com.workpilot.authservice.controller.AuthController;
import com.workpilot.authservice.controller.WorkspaceController;
import com.workpilot.authservice.entity.User;
import com.workpilot.authservice.exception.EmailAlreadyExistsException;
import com.workpilot.authservice.exception.InsufficientPermissionException;
import com.workpilot.authservice.exception.InvalidCredentialsException;
import com.workpilot.authservice.exception.WorkspaceNotFoundException;
import com.workpilot.authservice.repository.UserRepository;
import com.workpilot.authservice.security.JsonAccessDeniedHandler;
import com.workpilot.authservice.security.JsonAuthenticationEntryPoint;
import com.workpilot.authservice.security.JwtAuthenticationFilter;
import com.workpilot.authservice.service.AuthService;
import com.workpilot.authservice.service.JwtService;
import com.workpilot.authservice.service.WorkspaceService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, WorkspaceController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtService.class,
        JsonAuthenticationEntryPoint.class,
        JsonAccessDeniedHandler.class
})
@TestPropertySource(properties = {
        "jwt.secret=d29ya3BpbG90LXVuaXQtdGVzdC1zZWNyZXQta2V5LTAwMDEtcGFkZGVk",
        "jwt.expiration-ms=3600000"
})
class AuthApiHttpTest {

    private static final String SECRET =
            "d29ya3BpbG90LXVuaXQtdGVzdC1zZWNyZXQta2V5LTAwMDEtcGFkZGVk";
    private final UUID userId = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private WorkspaceService workspaceService;

    @MockitoBean
    private UserRepository userRepository;

    private User authenticatedUser;

    @BeforeEach
    void setUp() {
        authenticatedUser = new User("HTTP Test User", "http-test@example.com", "hashed", true);
        when(userRepository.findById(userId)).thenReturn(Optional.of(authenticatedUser));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registerWithEmptyBodyReturnsValidationFieldErrors() throws Exception {
        String path = "/api/auth/register";

        mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void registerWithDuplicateEmailReturnsJsonConflict() throws Exception {
        String path = "/api/auth/register";
        when(authService.register(any()))
                .thenThrow(new EmailAlreadyExistsException("Email already exists"));

        assertError(mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Test User\",\"email\":\"used@example.com\","
                                + "\"password\":\"password123\"}")),
                409, "Conflict", "Email already exists", path);
    }

    @Test
    void registerDataIntegrityViolationReturnsGenericConflictWithoutConstraintDetails() throws Exception {
        String path = "/api/auth/register";
        when(authService.register(any()))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint secret_idx"));

        ResultActions result = mockMvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Test User\",\"email\":\"used@example.com\","
                        + "\"password\":\"password123\"}"));

        assertError(result, 409, "Conflict",
                "The request conflicts with existing data", path);
        org.assertj.core.api.Assertions.assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("secret_idx");
    }

    @Test
    void loginWithWrongCredentialsReturnsJsonUnauthorized() throws Exception {
        String path = "/api/auth/login";
        when(authService.login(any()))
                .thenThrow(new InvalidCredentialsException("Invalid email or password"));

        assertError(mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"password\":\"wrong-password\"}")),
                401, "Unauthorized", "Invalid email or password", path);
    }

    @Test
    void getWorkspacesWithoutTokenReturnsJsonUnauthorized() throws Exception {
        String path = "/api/workspaces";

        assertError(mockMvc.perform(get(path)), 401, "Unauthorized",
                "Authentication is required", path);
    }

    @Test
    void listMembersWithNonUuidWorkspaceIdReturnsJsonBadRequest() throws Exception {
        String path = "/api/workspaces/not-a-uuid/members";

        assertError(mockMvc.perform(get(path).header("Authorization", validAuthorization())),
                400, "Bad Request", "Invalid value for parameter 'workspaceId'", path);
    }

    @Test
    void changeRoleWithoutPermissionReturnsJsonForbidden() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        String path = "/api/workspaces/" + workspaceId + "/members/" + targetUserId;
        when(workspaceService.changeMemberRole(any(), any(), any(), any()))
                .thenThrow(new InsufficientPermissionException("Insufficient permission"));

        assertError(mockMvc.perform(patch(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"AGENT\"}")),
                403, "Forbidden", "Insufficient permission", path);
    }

    @Test
    void missingWorkspaceReturnsJsonNotFound() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        String path = "/api/workspaces/" + workspaceId + "/members";
        when(workspaceService.listMembers(any(), any()))
                .thenThrow(new WorkspaceNotFoundException("Workspace not found"));

        assertError(mockMvc.perform(get(path).header("Authorization", validAuthorization())),
                404, "Not Found", "Workspace not found", path);
    }

    @Test
    void listingMembersWithoutStaffPermissionReturnsJsonForbidden() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        String path = "/api/workspaces/" + workspaceId + "/members";
        when(workspaceService.listMembers(any(), any()))
                .thenThrow(new InsufficientPermissionException(
                        "Only staff can list workspace members"));

        assertError(mockMvc.perform(get(path).header("Authorization", validAuthorization())),
                403, "Forbidden", "Only staff can list workspace members", path);
    }

    @Test
    void workspaceServiceAccessDeniedReturnsJsonForbidden() throws Exception {
        String path = "/api/workspaces";
        when(workspaceService.getMyWorkspaces(any()))
                .thenThrow(new AccessDeniedException("private access detail"));

        assertError(mockMvc.perform(get(path)
                        .header("Authorization", validAuthorization())),
                403, "Forbidden", "Access denied", path);
    }

    @Test
    void unexpectedServiceFailureReturnsGenericJsonWithoutLeakingDetails() throws Exception {
        String path = "/api/workspaces";
        when(workspaceService.getMyWorkspaces(any()))
                .thenThrow(new RuntimeException("private auth failure detail"));

        ResultActions result = mockMvc.perform(get(path)
                .header("Authorization", validAuthorization()));

        assertError(result, 500, "Internal Server Error",
                "An unexpected error occurred", path);
        org.assertj.core.api.Assertions.assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("private auth failure detail");
    }

    private void assertError(
            ResultActions result,
            int statusCode,
            String error,
            String message,
            String path) throws Exception {
        result.andExpect(status().is(statusCode))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(statusCode))
                .andExpect(jsonPath("$.error").value(error))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.path").value(path));
    }

    private String validAuthorization() {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET));
        String token = Jwts.builder()
                .subject(userId.toString())
                .claim("email", authenticatedUser.getEmail())
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(key)
                .compact();
        return "Bearer " + token;
    }
}
