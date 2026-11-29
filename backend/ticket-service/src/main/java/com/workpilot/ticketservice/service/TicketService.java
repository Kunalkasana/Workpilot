package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.dto.CreateTicketRequest;
import com.workpilot.ticketservice.dto.UpdateTicketRequest;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.AssignTicketRequest;
import java.util.List;
import java.util.UUID;

public interface TicketService {

    TicketResponse createTicket(UUID workspaceId, CreateTicketRequest request, UUID createdBy);

    TicketResponse getTicketById(UUID workspaceId, UUID ticketId);

    List<TicketResponse> getAllTickets(UUID workspaceId);

    TicketResponse updateTicket(UUID workspaceId, UUID ticketId, UpdateTicketRequest request);

    void deleteTicket(UUID workspaceId, UUID ticketId);

    TicketResponse assignTicket(
            UUID workspaceId,
            UUID ticketId,
            AssignTicketRequest request
    );
}
