package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.dto.CreateTicketRequest;
import com.workpilot.ticketservice.dto.UpdateTicketRequest;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.AssignTicketRequest;
import com.workpilot.ticketservice.dto.PageResponse;
import com.workpilot.ticketservice.entity.TicketPriority;
import com.workpilot.ticketservice.entity.TicketStatus;
import java.util.UUID;

public interface TicketService {

    TicketResponse createTicket(UUID workspaceId, CreateTicketRequest request, UUID createdBy);

    TicketResponse getTicketById(UUID workspaceId, UUID ticketId);

    PageResponse<TicketResponse> listTickets(
            UUID workspaceId,
            UUID callerId,
            TicketStatus status,
            TicketPriority priority,
            UUID assignedTo,
            boolean mine,
            int page,
            int size,
            String sort);

    TicketResponse updateTicket(UUID workspaceId, UUID ticketId, UpdateTicketRequest request);

    TicketResponse updateStatus(UUID workspaceId, UUID ticketId, TicketStatus newStatus, Long version);

    void deleteTicket(UUID workspaceId, UUID ticketId);

    TicketResponse assignTicket(
            UUID workspaceId,
            UUID ticketId,
            AssignTicketRequest request
    );
}
