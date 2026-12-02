package com.workpilot.ticketservice.web;

import com.workpilot.ticketservice.config.SecurityConfig;
import com.workpilot.ticketservice.controller.MessageController;
import com.workpilot.ticketservice.controller.TicketController;
import com.workpilot.ticketservice.dto.PageResponse;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.MessageResponse;
import com.workpilot.ticketservice.exception.InvalidAssigneeException;
import com.workpilot.ticketservice.exception.InsufficientRoleException;
import com.workpilot.ticketservice.exception.InvalidQueryParameterException;
import com.workpilot.ticketservice.exception.InvalidStatusTransitionException;
import com.workpilot.ticketservice.exception.MembershipCheckUnavailableException;
import com.workpilot.ticketservice.exception.StaleTicketVersionException;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.entity.TicketStatus;
import com.workpilot.ticketservice.entity.TicketPriority;
import com.workpilot.ticketservice.logging.RequestIdFilter;
import com.workpilot.ticketservice.security.JsonAccessDeniedHandler;
import com.workpilot.ticketservice.security.JsonAuthenticationEntryPoint;
import com.workpilot.ticketservice.security.JwtAuthenticationFilter;
import com.workpilot.ticketservice.security.JwtTokenParser;
import com.workpilot.ticketservice.security.Roles;
import com.workpilot.ticketservice.service.ConversationService;
import com.workpilot.ticketservice.service.TicketService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.assertj.core.api.Assertions.assertThat;

@WebMvcTest(controllers = {TicketController.class, MessageController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtTokenParser.class,
        JsonAuthenticationEntryPoint.class,
        JsonAccessDeniedHandler.class,
        RequestIdFilter.class
})
@TestPropertySource(properties = "jwt.secret=d29ya3BpbG90LXVuaXQtdGVzdC1zZWNyZXQta2V5LTAwMDEtcGFkZGVk")
class TicketApiHttpTest {

    private static final String SECRET =
            "d29ya3BpbG90LXVuaXQtdGVzdC1zZWNyZXQta2V5LTAwMDEtcGFkZGVk";
    private static final String OTHER_SECRET =
            "YW5vdGhlci1jb21wbGV0ZWx5LWRpZmZlcmVudC1rZXktMDAwMi1wYWRkZWQ=";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketService ticketService;

    @MockitoBean
    private ConversationService conversationService;

    @Test
    void getTicketsWithoutAuthorizationReturnsJsonUnauthorized() throws Exception {
        assertError(mockMvc.perform(get("/api/tickets")), 401, "Unauthorized",
                "Authentication is required", "/api/tickets");
    }

    @Test
    void unauthorizedAndSuccessfulResponsesContainRequestIdHeader() throws Exception {
        mockMvc.perform(get("/api/tickets"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-Id"));

        mockMvc.perform(get("/api/tickets").header("Authorization", validAuthorization()))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"));
    }

    @Test
    void echoesValidIncomingRequestIdOnResponse() throws Exception {
        mockMvc.perform(get("/api/tickets")
                        .header("X-Request-Id", "ticket_request-19"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Request-Id", "ticket_request-19"));
    }

    @Test
    void getTicketsWithExpiredTokenReturnsJsonUnauthorized() throws Exception {
        String token = token(SECRET, UUID.randomUUID(), UUID.randomUUID(), Roles.AGENT,
                System.currentTimeMillis() - 60_000L, true);

        assertError(mockMvc.perform(get("/api/tickets").header("Authorization", bearer(token))),
                401, "Unauthorized", "Authentication is required", "/api/tickets");
    }

    @Test
    void getTicketsWithWrongSignatureReturnsJsonUnauthorized() throws Exception {
        String token = token(OTHER_SECRET, UUID.randomUUID(), UUID.randomUUID(), Roles.AGENT,
                System.currentTimeMillis() + 60_000L, true);

        assertError(mockMvc.perform(get("/api/tickets").header("Authorization", bearer(token))),
                401, "Unauthorized", "Authentication is required", "/api/tickets");
    }

    @Test
    void getTicketsWithTokenWithoutExpirationReturnsJsonUnauthorized() throws Exception {
        String token = token(SECRET, UUID.randomUUID(), UUID.randomUUID(), Roles.AGENT, null, false);

        assertError(mockMvc.perform(get("/api/tickets").header("Authorization", bearer(token))),
                401, "Unauthorized", "Authentication is required", "/api/tickets");
    }

    @Test
    void getTicketsWithInvalidStatusReturnsJsonBadRequest() throws Exception {
        assertError(mockMvc.perform(get("/api/tickets")
                        .queryParam("status", "BOGUS")
                        .header("Authorization", validAuthorization())),
                400, "Bad Request", "Invalid value for parameter 'status'", "/api/tickets");
    }

    @Test
    void getTicketsWithInvalidAssigneeIdReturnsJsonBadRequest() throws Exception {
        assertError(mockMvc.perform(get("/api/tickets")
                        .queryParam("assignedTo", "not-a-uuid")
                        .header("Authorization", validAuthorization())),
                400, "Bad Request", "Invalid value for parameter 'assignedTo'", "/api/tickets");
    }

    @Test
    void getTicketsWithoutWorkspaceClaimReturnsJsonForbidden() throws Exception {
        String token = token(SECRET, UUID.randomUUID(), null, Roles.AGENT,
                System.currentTimeMillis() + 60_000L, true);

        assertError(mockMvc.perform(get("/api/tickets").header("Authorization", bearer(token))),
                403, "Forbidden",
                "No active workspace. Log in again or switch to a workspace.", "/api/tickets");
    }

    @Test
    void getTicketWithNonUuidIdReturnsJsonBadRequest() throws Exception {
        String path = "/api/tickets/abc";

        ResultActions result = mockMvc.perform(get(path).header("Authorization", validAuthorization()));

        assertError(result, 400, "Bad Request", "Invalid value for parameter 'id'", path);
        String body = result.andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("MethodArgumentTypeMismatchException", "java.lang");
    }

    @Test
    void createTicketWithMalformedJsonReturnsJsonBadRequest() throws Exception {
        String path = "/api/tickets";

        assertError(mockMvc.perform(post(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":")),
                400, "Bad Request", "Malformed or unreadable request body", path);
    }

    @Test
    void createTicketWithInvalidPriorityDoesNotEchoInvalidValue() throws Exception {
        String path = "/api/tickets";

        ResultActions result = mockMvc.perform(post(path)
                .header("Authorization", validAuthorization())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Example\",\"priority\":\"SECRET_PRIORITY\"}"));

        assertError(result, 400, "Bad Request", "Malformed or unreadable request body", path);
        assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("SECRET_PRIORITY");
    }

    @Test
    void createTicketWithMissingFieldsReturnsFieldErrors() throws Exception {
        String path = "/api/tickets";

        mockMvc.perform(post(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.priority").exists());
    }

    @Test
    void deleteCollectionPathReturnsMethodNotAllowedJsonContract() throws Exception {
        String path = "/api/tickets";

        assertError(mockMvc.perform(delete(path).header("Authorization", validAuthorization())),
                405, "Method Not Allowed", "HTTP method is not supported", path);
    }

    @Test
    void missingTicketReturnsJsonNotFound() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId;
        when(ticketService.getTicketById(workspaceId, ticketId, userId))
                .thenThrow(new TicketNotFoundException("Ticket not found"));

        assertError(mockMvc.perform(get(path)
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.CUSTOMER, System.currentTimeMillis() + 60_000L, true)))),
                404, "Not Found", "Ticket not found", path);
        verify(ticketService).getTicketById(workspaceId, ticketId, userId);
    }

    @Test
    void assigningInvalidAssigneeReturnsJsonBadRequest() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId + "/assign";
        when(ticketService.assignTicket(any(UUID.class), eq(ticketId), any()))
                .thenThrow(new InvalidAssigneeException("internal assignee detail"));

        assertError(mockMvc.perform(patch(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedTo\":\"" + UUID.randomUUID() + "\"}")),
                400, "Bad Request", "The assignee is not a member of this workspace", path);
    }

    @Test
    void updateStatusAsAgentWithValidTransitionReturnsOk() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        TicketResponse response = new TicketResponse();
        response.setStatus(TicketStatus.IN_PROGRESS);
        when(ticketService.updateStatus(workspaceId, ticketId, TicketStatus.IN_PROGRESS, 4L))
                .thenReturn(response);
        String path = "/api/tickets/" + ticketId + "/status";
        String authorization = bearer(token(SECRET, UUID.randomUUID(), workspaceId, Roles.AGENT,
                System.currentTimeMillis() + 60_000L, true));

        mockMvc.perform(patch(path)
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\",\"version\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        verify(ticketService).updateStatus(workspaceId, ticketId, TicketStatus.IN_PROGRESS, 4L);
    }

    @Test
    void updateStatusWithInvalidTransitionReturnsJsonBadRequest() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId + "/status";
        when(ticketService.updateStatus(
                any(UUID.class), eq(ticketId), eq(TicketStatus.RESOLVED), nullable(Long.class)))
                .thenThrow(new InvalidStatusTransitionException(TicketStatus.OPEN, TicketStatus.RESOLVED));

        assertError(mockMvc.perform(patch(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}")),
                400, "Bad Request",
                "Cannot change status from OPEN to RESOLVED. Allowed: IN_PROGRESS, CLOSED", path);
    }

    @Test
    void updateStatusAsCustomerReturnsForbiddenWithoutCallingService() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId + "/status";
        String authorization = bearer(token(SECRET, UUID.randomUUID(), UUID.randomUUID(), Roles.CUSTOMER,
                System.currentTimeMillis() + 60_000L, true));

        assertError(mockMvc.perform(patch(path)
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}")),
                403, "Forbidden", "Your role is not allowed to perform this action", path);

        verifyNoInteractions(ticketService);
    }

    @Test
    void updateTicketAsCustomerReturnsForbiddenWithoutCallingService() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId;

        assertError(mockMvc.perform(put(path)
                        .header("Authorization", authorizationForRole(Roles.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated\",\"priority\":\"HIGH\"}")),
                403, "Forbidden", "Your role is not allowed to perform this action", path);

        verifyNoInteractions(ticketService);
    }

    @Test
    void assignTicketAsCustomerReturnsForbiddenWithoutCallingService() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId + "/assign";

        assertError(mockMvc.perform(patch(path)
                        .header("Authorization", authorizationForRole(Roles.CUSTOMER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedTo\":\"" + UUID.randomUUID() + "\"}")),
                403, "Forbidden", "Your role is not allowed to perform this action", path);

        verifyNoInteractions(ticketService);
    }

    @Test
    void deleteTicketAsAgentReturnsForbiddenWithoutCallingService() throws Exception {
        assertDeleteForbiddenForRole(Roles.AGENT);
    }

    @Test
    void deleteTicketAsCustomerReturnsForbiddenWithoutCallingService() throws Exception {
        assertDeleteForbiddenForRole(Roles.CUSTOMER);
    }

    @Test
    void deleteTicketAsAdminReturnsNoContent() throws Exception {
        assertDeleteAllowedForRole(Roles.ADMIN);
    }

    @Test
    void deleteTicketAsOwnerReturnsNoContent() throws Exception {
        assertDeleteAllowedForRole(Roles.OWNER);
    }

    @Test
    void customerCanReadTicketListAndTicketDetailsIncludingVersion() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        TicketResponse ticket = new TicketResponse();
        ticket.setId(ticketId);
        ticket.setVersion(7L);
        when(ticketService.listTickets(
                workspaceId, userId, userId, null, null, null, false, 0, 20, "createdAt,desc"))
                .thenReturn(new PageResponse<>(List.of(ticket), 0, 20, 1, 1));
        when(ticketService.getTicketById(workspaceId, ticketId, userId)).thenReturn(ticket);
        String authorization = bearer(token(SECRET, userId, workspaceId, Roles.CUSTOMER,
                System.currentTimeMillis() + 60_000L, true));

        mockMvc.perform(get("/api/tickets").header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].version").value(7));
        mockMvc.perform(get("/api/tickets/" + ticketId).header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(7));

        verify(ticketService).listTickets(
                workspaceId, userId, userId, null, null, null, false, 0, 20, "createdAt,desc");
        verify(ticketService).getTicketById(workspaceId, ticketId, userId);
    }

    @Test
    void getTicketByIdAsAgentPassesNoCreatorRestriction() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        when(ticketService.getTicketById(workspaceId, ticketId, null))
                .thenReturn(new TicketResponse());

        mockMvc.perform(get("/api/tickets/" + ticketId)
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.AGENT, System.currentTimeMillis() + 60_000L, true))))
                .andExpect(status().isOk());

        verify(ticketService).getTicketById(workspaceId, ticketId, null);
    }

    @Test
    void customerCanCreateTicket() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(ticketService.createTicket(eq(workspaceId), any(), eq(userId), eq(userId)))
                .thenReturn(new TicketResponse());

        mockMvc.perform(post("/api/tickets")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.CUSTOMER, System.currentTimeMillis() + 60_000L, true)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Customer ticket\",\"priority\":\"MEDIUM\"}"))
                .andExpect(status().isCreated());

        verify(ticketService).createTicket(eq(workspaceId), any(), eq(userId), eq(userId));
    }

    @Test
    void customerCannotCreateTicketWithAssignee() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String path = "/api/tickets";
        when(ticketService.createTicket(eq(workspaceId), any(), eq(userId), eq(userId)))
                .thenThrow(new InsufficientRoleException());

        assertError(mockMvc.perform(post(path)
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.CUSTOMER, System.currentTimeMillis() + 60_000L, true)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Customer ticket\",\"priority\":\"MEDIUM\","
                                + "\"assignedTo\":\"" + UUID.randomUUID() + "\"}")),
                403, "Forbidden", "Your role is not allowed to perform this action", path);
    }

    @Test
    void tokenWithoutRoleClaimPassesCreatorRestriction() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(ticketService.getTicketById(eq(workspaceId), any(UUID.class), eq(userId)))
                .thenReturn(new TicketResponse());
        String authorization = bearer(token(
                SECRET, userId, workspaceId, null, System.currentTimeMillis() + 60_000L, true));

        mockMvc.perform(get("/api/tickets/" + UUID.randomUUID())
                        .header("Authorization", authorization))
                .andExpect(status().isOk());

        verify(ticketService).getTicketById(eq(workspaceId), any(UUID.class), eq(userId));
    }

    @Test
    void customerCanReadMessages() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(conversationService.getMessages(eq(workspaceId), eq(ticketId), eq(userId)))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/tickets/" + ticketId + "/messages")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.CUSTOMER, System.currentTimeMillis() + 60_000L, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        verify(conversationService).getMessages(workspaceId, ticketId, userId);
    }

    @Test
    void customerCanAddMessages() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        when(conversationService.addMessage(
                eq(workspaceId), eq(ticketId), any(), eq(userId), eq(userId)))
                .thenReturn(new MessageResponse());

        mockMvc.perform(post("/api/tickets/" + ticketId + "/messages")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.CUSTOMER, System.currentTimeMillis() + 60_000L, true)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"A customer message\"}"))
                .andExpect(status().isCreated());

        verify(conversationService).addMessage(
                eq(workspaceId), eq(ticketId), any(), eq(userId), eq(userId));
    }

    @Test
    void updateStatusWithoutStatusReturnsFieldError() throws Exception {
        String path = "/api/tickets/" + UUID.randomUUID() + "/status";

        mockMvc.perform(patch(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.fieldErrors.status").value("Status is required"));
    }

    @Test
    void updateStatusServiceAccessDeniedReturnsJsonForbidden() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId + "/status";
        when(ticketService.updateStatus(
                any(UUID.class), eq(ticketId), eq(TicketStatus.IN_PROGRESS), nullable(Long.class)))
                .thenThrow(new AccessDeniedException("internal security detail"));

        assertError(mockMvc.perform(patch(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}")),
                403, "Forbidden", "Your role is not allowed to perform this action", path);
    }

    @Test
    void updateTicketWithoutStatusStillReturnsOk() throws Exception {
        UUID ticketId = UUID.randomUUID();
        TicketResponse response = new TicketResponse();
        response.setStatus(TicketStatus.OPEN);
        when(ticketService.updateTicket(any(UUID.class), eq(ticketId), any()))
                .thenReturn(response);
        String path = "/api/tickets/" + ticketId;

        mockMvc.perform(put(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated title\",\"description\":\"Updated description\","
                                + "\"priority\":\"HIGH\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));

        verify(ticketService).updateTicket(any(UUID.class), eq(ticketId), any());
    }

    @Test
    void membershipCheckFailureReturnsGenericJsonServiceUnavailable() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId + "/assign";
        when(ticketService.assignTicket(any(UUID.class), eq(ticketId), any()))
                .thenThrow(new MembershipCheckUnavailableException(
                        "membership unavailable", new IllegalStateException("cause secret")));

        ResultActions result = mockMvc.perform(patch(path)
                .header("Authorization", validAuthorization())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"assignedTo\":\"" + UUID.randomUUID() + "\"}"));

        assertError(result, 503, "Service Unavailable",
                "Unable to verify the assignee right now. Please try again later.", path);
        assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("cause secret");
    }

    @Test
    void unexpectedServiceFailureReturnsGenericJsonWithoutLeakingDetails() throws Exception {
        when(ticketService.listTickets(
                any(UUID.class),
                nullable(UUID.class),
                any(UUID.class),
                nullable(TicketStatus.class),
                nullable(TicketPriority.class),
                nullable(UUID.class),
                anyBoolean(),
                anyInt(),
                anyInt(),
                anyString()))
                .thenThrow(new RuntimeException("secret internal detail"));

        ResultActions result = mockMvc.perform(get("/api/tickets")
                .header("Authorization", validAuthorization()));

        assertError(result, 500, "Internal Server Error",
                "An unexpected error occurred", "/api/tickets");
        assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("secret internal detail");
    }

    @Test
    void dataIntegrityViolationReturnsGenericConflictWithoutConstraintDetails() throws Exception {
        when(ticketService.listTickets(
                any(UUID.class),
                nullable(UUID.class),
                any(UUID.class),
                nullable(TicketStatus.class),
                nullable(TicketPriority.class),
                nullable(UUID.class),
                anyBoolean(),
                anyInt(),
                anyInt(),
                anyString()))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint secret_idx"));

        ResultActions result = mockMvc.perform(get("/api/tickets")
                .header("Authorization", validAuthorization()));

        assertError(result, 409, "Conflict",
                "The request conflicts with existing data", "/api/tickets");
        assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("secret_idx");
    }

    @Test
    void staleTicketVersionReturnsJsonConflict() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId;
        when(ticketService.updateTicket(any(UUID.class), eq(ticketId), any()))
                .thenThrow(new StaleTicketVersionException());

        assertError(mockMvc.perform(put(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Updated\",\"priority\":\"HIGH\",\"version\":2}")),
                409, "Conflict",
                "The ticket was modified by someone else. Reload it and try again.", path);
    }

    @Test
    void optimisticLockFailureReturnsJsonConflict() throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId + "/status";
        when(ticketService.updateStatus(
                any(UUID.class), eq(ticketId), eq(TicketStatus.IN_PROGRESS), nullable(Long.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException("Ticket", ticketId));

        assertError(mockMvc.perform(patch(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}")),
                409, "Conflict",
                "The ticket was modified by someone else. Reload it and try again.", path);
    }

    @Test
    void getTicketsWithoutFiltersUsesTokenScopeAndDefaultPageResponse() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID workspaceId = UUID.randomUUID();
        PageResponse<TicketResponse> response = new PageResponse<>(List.of(), 0, 20, 0, 0);
        when(ticketService.listTickets(
                workspaceId, null, userId, null, null, null, false, 0, 20, "createdAt,desc"))
                .thenReturn(response);

        mockMvc.perform(get("/api/tickets")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.AGENT, System.currentTimeMillis() + 60_000L, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));

        verify(ticketService).listTickets(
                workspaceId, null, userId, null, null, null, false, 0, 20, "createdAt,desc");
    }

    @Test
    void getTicketsWithStatusAndPriorityPassesEnumFilters() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(ticketService.listTickets(
                workspaceId, null, userId, TicketStatus.OPEN, TicketPriority.HIGH,
                null, false, 0, 20, "createdAt,desc"))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/tickets")
                        .queryParam("status", "OPEN")
                        .queryParam("priority", "HIGH")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.AGENT, System.currentTimeMillis() + 60_000L, true))))
                .andExpect(status().isOk());

        verify(ticketService).listTickets(
                workspaceId, null, userId, TicketStatus.OPEN, TicketPriority.HIGH,
                null, false, 0, 20, "createdAt,desc");
    }

    @Test
    void getTicketsWithMinePassesCallerFromToken() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(ticketService.listTickets(
                workspaceId, null, userId, null, null, null, true, 0, 20, "createdAt,desc"))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/tickets")
                        .queryParam("mine", "true")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.AGENT, System.currentTimeMillis() + 60_000L, true))))
                .andExpect(status().isOk());

        verify(ticketService).listTickets(
                workspaceId, null, userId, null, null, null, true, 0, 20, "createdAt,desc");
    }

    @Test
    void getTicketsWithAssignedToPassesAssigneeFilter() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID assigneeId = UUID.randomUUID();
        when(ticketService.listTickets(
                workspaceId, null, userId, null, null, assigneeId, false, 0, 20, "createdAt,desc"))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/tickets")
                        .queryParam("assignedTo", assigneeId.toString())
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.AGENT, System.currentTimeMillis() + 60_000L, true))))
                .andExpect(status().isOk());

        verify(ticketService).listTickets(
                workspaceId, null, userId, null, null, assigneeId, false, 0, 20, "createdAt,desc");
    }

    @Test
    void getTicketsWithInvalidSizeReturnsJsonBadRequest() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(ticketService.listTickets(
                workspaceId, null, userId, null, null, null, false, 0, 500, "createdAt,desc"))
                .thenThrow(new InvalidQueryParameterException("Size must be between 1 and 100"));

        assertError(mockMvc.perform(get("/api/tickets")
                        .queryParam("size", "500")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.AGENT, System.currentTimeMillis() + 60_000L, true)))),
                400, "Bad Request", "Size must be between 1 and 100", "/api/tickets");
    }

    @Test
    void getTicketsWithUnsupportedSortReturnsJsonBadRequest() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(ticketService.listTickets(
                workspaceId, null, userId, null, null, null, false, 0, 20, "priority,asc"))
                .thenThrow(new InvalidQueryParameterException(
                        "Unsupported sort field 'priority'. Allowed: createdAt, updatedAt, title"));

        assertError(mockMvc.perform(get("/api/tickets")
                        .queryParam("sort", "priority,asc")
                        .header("Authorization", bearer(token(SECRET, userId, workspaceId,
                                Roles.AGENT, System.currentTimeMillis() + 60_000L, true)))),
                400, "Bad Request",
                "Unsupported sort field 'priority'. Allowed: createdAt, updatedAt, title",
                "/api/tickets");
    }

    @Test
    void addMessageWithBlankContentReturnsFieldError() throws Exception {
        String path = "/api/tickets/" + UUID.randomUUID() + "/messages";

        mockMvc.perform(post(path)
                        .header("Authorization", validAuthorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.fieldErrors.content").exists());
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
        return bearer(token(SECRET, UUID.randomUUID(), UUID.randomUUID(), Roles.AGENT,
                System.currentTimeMillis() + 60_000L, true));
    }

    private String authorizationForRole(String role) {
        return bearer(token(SECRET, UUID.randomUUID(), UUID.randomUUID(), role,
                System.currentTimeMillis() + 60_000L, true));
    }

    private void assertDeleteForbiddenForRole(String role) throws Exception {
        UUID ticketId = UUID.randomUUID();
        String path = "/api/tickets/" + ticketId;

        assertError(mockMvc.perform(delete(path)
                        .header("Authorization", authorizationForRole(role))),
                403, "Forbidden", "Your role is not allowed to perform this action", path);

        verifyNoInteractions(ticketService);
    }

    private void assertDeleteAllowedForRole(String role) throws Exception {
        UUID workspaceId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        mockMvc.perform(delete("/api/tickets/" + ticketId)
                        .header("Authorization", bearer(token(SECRET, UUID.randomUUID(), workspaceId,
                                role, System.currentTimeMillis() + 60_000L, true))))
                .andExpect(status().isNoContent());

        verify(ticketService).deleteTicket(workspaceId, ticketId);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private String token(
            String secret,
            UUID userId,
            UUID workspaceId,
            String role,
            Long expirationMillis,
            boolean includeExpiration) {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        var builder = Jwts.builder()
                .subject(userId.toString())
                .claim("email", "http-test@example.com");
        if (role != null) {
            builder.claim("role", role);
        }
        if (workspaceId != null) {
            builder.claim("workspaceId", workspaceId.toString());
        }
        if (includeExpiration) {
            builder.expiration(new Date(expirationMillis));
        }
        return builder.signWith(key).compact();
    }
}
