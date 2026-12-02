package com.workpilot.ticketservice.controller;

import com.workpilot.ticketservice.service.TicketService;
import com.workpilot.ticketservice.security.AuthenticatedUser;
import com.workpilot.ticketservice.security.Roles;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.workpilot.ticketservice.dto.CreateTicketRequest;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.PageResponse;
import com.workpilot.ticketservice.entity.TicketPriority;
import com.workpilot.ticketservice.entity.TicketStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import com.workpilot.ticketservice.dto.UpdateTicketRequest;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import com.workpilot.ticketservice.dto.AssignTicketRequest;
import com.workpilot.ticketservice.dto.UpdateTicketStatusRequest;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestParam;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }
    @PostMapping
    public ResponseEntity<TicketResponse> createTicket(
            @Valid @RequestBody CreateTicketRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        UUID workspaceId = user.requireWorkspaceId();

        TicketResponse response =
                ticketService.createTicket(
                        workspaceId, request, user.userId(), user.creatorRestriction());

        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }
    @GetMapping
    public ResponseEntity<PageResponse<TicketResponse>> getAllTickets(
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) UUID assignedTo,
            @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @AuthenticationPrincipal AuthenticatedUser user) {
        UUID workspaceId = user.requireWorkspaceId();

        PageResponse<TicketResponse> tickets = ticketService.listTickets(
                workspaceId,
                user.creatorRestriction(),
                user.userId(),
                status,
                priority,
                assignedTo,
                mine,
                page,
                size,
                sort
        );
        return ResponseEntity.ok(tickets);
    }
    @GetMapping("/{id}")
    public ResponseEntity<TicketResponse> getTicketById(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser user) {
        UUID workspaceId = user.requireWorkspaceId();

        TicketResponse response =
                ticketService.getTicketById(workspaceId, id, user.creatorRestriction());

        return ResponseEntity.ok(response);
    }
    @PutMapping("/{id}")
    public ResponseEntity<TicketResponse> updateTicket(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTicketRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        user.requireAnyRole(Roles.STAFF);
        UUID workspaceId = user.requireWorkspaceId();

        TicketResponse response = ticketService.updateTicket(workspaceId, id, request);

        return ResponseEntity.ok(response);
    }
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTicket(
            @PathVariable UUID id,
            @AuthenticationPrincipal AuthenticatedUser user) {
        user.requireAnyRole(Roles.MANAGERS);
        UUID workspaceId = user.requireWorkspaceId();

        ticketService.deleteTicket(workspaceId, id);

        return ResponseEntity.noContent().build();
    }
    @PatchMapping("/{id}/assign")
    public ResponseEntity<TicketResponse> assignTicket(
            @PathVariable UUID id,
            @Valid @RequestBody AssignTicketRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        user.requireAnyRole(Roles.STAFF);
        UUID workspaceId = user.requireWorkspaceId();

        TicketResponse response =
                ticketService.assignTicket(workspaceId, id, request);

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<TicketResponse> updateTicketStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTicketStatusRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        user.requireAnyRole(Roles.STAFF);
        UUID workspaceId = user.requireWorkspaceId();

        TicketResponse response = ticketService.updateStatus(
                workspaceId, id, request.getStatus(), request.getVersion());

        return ResponseEntity.ok(response);
    }
}
