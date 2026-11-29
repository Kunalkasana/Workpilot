package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.dto.CreateTicketRequest;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.UpdateTicketRequest;
import com.workpilot.ticketservice.repository.TicketRepository;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.entity.Ticket;
import com.workpilot.ticketservice.dto.AssignTicketRequest;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import java.util.List;

@Service
public class TicketServiceImpl implements TicketService {

    private final TicketRepository ticketRepository;
    private final ModelMapper modelMapper;
    private final ConversationService conversationService;

    public TicketServiceImpl(
            TicketRepository ticketRepository,
            ModelMapper modelMapper,
            ConversationService conversationService) {

        this.ticketRepository = ticketRepository;
        this.modelMapper = modelMapper;
        this.conversationService = conversationService;
    }

    @Override
    public TicketResponse createTicket(
            UUID workspaceId,
            CreateTicketRequest request,
            UUID createdBy) {

        Ticket ticket = modelMapper.map(request, Ticket.class);

        ticket.setWorkspaceId(workspaceId);
        ticket.setCreatedBy(createdBy);

        Ticket savedTicket = ticketRepository.save(ticket);

        return modelMapper.map(savedTicket, TicketResponse.class);
    }

    @Override
    public TicketResponse getTicketById(UUID workspaceId, UUID ticketId) {
        Ticket ticket = findTicket(workspaceId, ticketId);
        return modelMapper.map(ticket, TicketResponse.class);
    }

    @Override
    public List<TicketResponse> getAllTickets(UUID workspaceId) {

        List<Ticket> tickets = ticketRepository.findAllByWorkspaceId(workspaceId);

        return tickets.stream()
                .map(ticket -> modelMapper.map(ticket, TicketResponse.class))
                .toList();
    }

    @Override
    public TicketResponse updateTicket(
            UUID workspaceId,
            UUID ticketId,
            UpdateTicketRequest request) {

        Ticket ticket = findTicket(workspaceId, ticketId);

        modelMapper.map(request, ticket);

        Ticket updatedTicket = ticketRepository.save(ticket);

        return modelMapper.map(updatedTicket, TicketResponse.class);
    }

    @Override
    @Transactional
    public void deleteTicket(UUID workspaceId, UUID ticketId) {

        Ticket ticket = findTicket(workspaceId, ticketId);

        conversationService.deleteConversationByTicketId(ticketId);

        ticketRepository.delete(ticket);
    }

    @Override
    public TicketResponse assignTicket(
            UUID workspaceId,
            UUID ticketId,
            AssignTicketRequest request) {
        Ticket ticket = findTicket(workspaceId, ticketId);

        ticket.setAssignedTo(request.getAssignedTo());

        Ticket updatedTicket = ticketRepository.save(ticket);

        return modelMapper.map(updatedTicket, TicketResponse.class);
    }

    private Ticket findTicket(UUID workspaceId, UUID ticketId) {
        return ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId)
                .orElseThrow(() ->
                        new TicketNotFoundException("Ticket not found with ID: " + ticketId));
    }
}