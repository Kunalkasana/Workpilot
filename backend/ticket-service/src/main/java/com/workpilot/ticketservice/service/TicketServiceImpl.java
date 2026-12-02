package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.dto.CreateTicketRequest;
import com.workpilot.ticketservice.dto.PageResponse;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.UpdateTicketRequest;
import com.workpilot.ticketservice.repository.TicketRepository;
import com.workpilot.ticketservice.repository.TicketSpecifications;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.entity.Ticket;
import com.workpilot.ticketservice.dto.AssignTicketRequest;
import org.springframework.transaction.annotation.Transactional;
import com.workpilot.ticketservice.client.AuthServiceClient;
import com.workpilot.ticketservice.exception.InvalidAssigneeException;
import com.workpilot.ticketservice.exception.InvalidStatusTransitionException;
import com.workpilot.ticketservice.entity.TicketStatus;
import com.workpilot.ticketservice.entity.TicketPriority;
import com.workpilot.ticketservice.exception.InvalidQueryParameterException;
import com.workpilot.ticketservice.exception.StaleTicketVersionException;
import com.workpilot.ticketservice.exception.InsufficientRoleException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class TicketServiceImpl implements TicketService {

    private final TicketRepository ticketRepository;
    private final ModelMapper modelMapper;
    private final ConversationService conversationService;
    private final AuthServiceClient authServiceClient;

    public TicketServiceImpl(
            TicketRepository ticketRepository,
            ModelMapper modelMapper,
            ConversationService conversationService,
            AuthServiceClient authServiceClient) {

        this.ticketRepository = ticketRepository;
        this.modelMapper = modelMapper;
        this.conversationService = conversationService;
        this.authServiceClient = authServiceClient;
    }

    @Override
    public TicketResponse createTicket(
            UUID workspaceId,
            CreateTicketRequest request,
            UUID createdBy,
            UUID creatorRestriction) {

        if (request.getAssignedTo() != null) {
            if (creatorRestriction != null) {
                throw new InsufficientRoleException();
            }
            verifyAssignee(workspaceId, request.getAssignedTo());
        }

        Ticket ticket = modelMapper.map(request, Ticket.class);

        ticket.setWorkspaceId(workspaceId);
        ticket.setCreatedBy(createdBy);

        Ticket savedTicket = ticketRepository.save(ticket);

        return modelMapper.map(savedTicket, TicketResponse.class);
    }

    @Override
    public TicketResponse getTicketById(
            UUID workspaceId, UUID ticketId, UUID creatorRestriction) {
        Ticket ticket = findTicket(workspaceId, ticketId);
        if (creatorRestriction != null && !creatorRestriction.equals(ticket.getCreatedBy())) {
            throw ticketNotFound(ticketId);
        }
        return modelMapper.map(ticket, TicketResponse.class);
    }

    @Override
    public PageResponse<TicketResponse> listTickets(
            UUID workspaceId,
            UUID creatorRestriction,
            UUID callerId,
            TicketStatus status,
            TicketPriority priority,
            UUID assignedTo,
            boolean mine,
            int page,
            int size,
            String sort) {

        if (mine && assignedTo != null) {
            throw new InvalidQueryParameterException(
                    "Use either 'mine' or 'assignedTo', not both");
        }
        if (page < 0) {
            throw new InvalidQueryParameterException("Page must be greater than or equal to 0");
        }
        if (size < 1 || size > 100) {
            throw new InvalidQueryParameterException("Size must be between 1 and 100");
        }

        Sort requestedSort = parseSort(sort);
        List<Specification<Ticket>> specifications = new ArrayList<>();
        specifications.add(TicketSpecifications.belongsToWorkspace(workspaceId));
        if (creatorRestriction != null) {
            specifications.add(TicketSpecifications.createdBy(creatorRestriction));
        }
        if (status != null) {
            specifications.add(TicketSpecifications.hasStatus(status));
        }
        if (priority != null) {
            specifications.add(TicketSpecifications.hasPriority(priority));
        }
        if (mine) {
            specifications.add(TicketSpecifications.assignedTo(callerId));
        } else if (assignedTo != null) {
            specifications.add(TicketSpecifications.assignedTo(assignedTo));
        }

        Pageable pageable = PageRequest.of(page, size, requestedSort);
        Page<Ticket> result = ticketRepository.findAll(
                Specification.allOf(specifications),
                pageable
        );
        List<TicketResponse> content = result.getContent().stream()
                .map(ticket -> modelMapper.map(ticket, TicketResponse.class))
                .toList();

        return new PageResponse<>(
                content,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private Sort parseSort(String sort) {
        String value = sort == null ? "createdAt,desc" : sort;
        String[] parts = value.split(",", -1);
        if (parts.length != 2) {
            throw new InvalidQueryParameterException(
                    "Sort must use the format 'field,direction'");
        }

        String field = parts[0].trim();
        if (!List.of("createdAt", "updatedAt", "title").contains(field)) {
            throw new InvalidQueryParameterException(
                    "Unsupported sort field '" + field
                            + "'. Allowed: createdAt, updatedAt, title");
        }

        String directionValue = parts[1].trim().toLowerCase(Locale.ROOT);
        Sort.Direction direction;
        if ("asc".equals(directionValue)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equals(directionValue)) {
            direction = Sort.Direction.DESC;
        } else {
            throw new InvalidQueryParameterException(
                    "Unsupported sort direction '" + parts[1].trim()
                            + "'. Allowed: asc, desc");
        }

        return Sort.by(direction, field).and(Sort.by(Sort.Direction.ASC, "id"));
    }

    @Override
    public TicketResponse updateTicket(
            UUID workspaceId,
            UUID ticketId,
            UpdateTicketRequest request) {

        Ticket ticket = findTicket(workspaceId, ticketId);
        checkVersion(request.getVersion(), ticket.getVersion());

        modelMapper.map(request, ticket);

        Ticket updatedTicket = ticketRepository.save(ticket);

        return modelMapper.map(updatedTicket, TicketResponse.class);
    }

    @Override
    public TicketResponse updateStatus(
            UUID workspaceId, UUID ticketId, TicketStatus newStatus, Long version) {
        Ticket ticket = findTicket(workspaceId, ticketId);
        checkVersion(version, ticket.getVersion());
        if (!ticket.getStatus().canTransitionTo(newStatus)) {
            throw new InvalidStatusTransitionException(ticket.getStatus(), newStatus);
        }

        ticket.setStatus(newStatus);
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
        checkVersion(request.getVersion(), ticket.getVersion());

        verifyAssignee(workspaceId, request.getAssignedTo());

        ticket.setAssignedTo(request.getAssignedTo());

        Ticket updatedTicket = ticketRepository.save(ticket);

        return modelMapper.map(updatedTicket, TicketResponse.class);
    }

    private Ticket findTicket(UUID workspaceId, UUID ticketId) {
        return ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId)
                .orElseThrow(() -> ticketNotFound(ticketId));
    }

    private TicketNotFoundException ticketNotFound(UUID ticketId) {
        return new TicketNotFoundException("Ticket not found with ID: " + ticketId);
    }

    private void verifyAssignee(UUID workspaceId, UUID assigneeId) {
        if (!authServiceClient.isWorkspaceMember(workspaceId, assigneeId)) {
            throw new InvalidAssigneeException(
                    "The assignee is not a member of this workspace"
            );
        }
    }

    private void checkVersion(Long requestedVersion, Long currentVersion) {
        if (requestedVersion != null && !requestedVersion.equals(currentVersion)) {
            throw new StaleTicketVersionException();
        }
    }
}