package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.client.AuthServiceClient;
import com.workpilot.ticketservice.config.ModelMapperConfig;
import com.workpilot.ticketservice.dto.AssignTicketRequest;
import com.workpilot.ticketservice.dto.CreateTicketRequest;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.UpdateTicketRequest;
import com.workpilot.ticketservice.entity.Ticket;
import com.workpilot.ticketservice.entity.TicketPriority;
import com.workpilot.ticketservice.entity.TicketStatus;
import com.workpilot.ticketservice.exception.InvalidAssigneeException;
import com.workpilot.ticketservice.exception.InvalidStatusTransitionException;
import com.workpilot.ticketservice.exception.MembershipCheckUnavailableException;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceImplTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private ConversationService conversationService;

    @Mock
    private AuthServiceClient authServiceClient;

    private TicketServiceImpl ticketService;
    private UUID workspaceId;
    private UUID ticketId;
    private UUID createdBy;
    private Ticket ticket;

    @BeforeEach
    void setUp() {
        ModelMapper modelMapper = new ModelMapperConfig().modelMapper();
        ticketService = new TicketServiceImpl(
                ticketRepository,
                modelMapper,
                conversationService,
                authServiceClient
        );

        workspaceId = UUID.randomUUID();
        ticketId = UUID.randomUUID();
        createdBy = UUID.randomUUID();

        ticket = new Ticket();
        ticket.setId(ticketId);
        ticket.setWorkspaceId(workspaceId);
        ticket.setTitle("Test ticket");
        ticket.setPriority(TicketPriority.MEDIUM);
        ticket.setStatus(TicketStatus.OPEN);
    }

    @Test
    void createTicket_setsCreatorAndWorkspaceOnSavedTicket() {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setTitle("New ticket");
        request.setDescription("Description");
        request.setPriority(TicketPriority.HIGH);
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ticketService.createTicket(workspaceId, request, createdBy);

        ArgumentCaptor<Ticket> ticketCaptor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository).save(ticketCaptor.capture());
        assertThat(ticketCaptor.getValue().getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(ticketCaptor.getValue().getCreatedBy()).isEqualTo(createdBy);
        verifyNoInteractions(authServiceClient);
    }

    @Test
    void createTicket_withNonMemberAssignee_throwsAndDoesNotSave() {
        UUID assigneeId = UUID.randomUUID();
        CreateTicketRequest request = createRequest(assigneeId);
        when(authServiceClient.isWorkspaceMember(workspaceId, assigneeId)).thenReturn(false);

        assertThatThrownBy(() -> ticketService.createTicket(workspaceId, request, createdBy))
                .isInstanceOf(InvalidAssigneeException.class)
                .hasMessage("The assignee is not a member of this workspace");

        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void createTicket_withMemberAssignee_savesWithAssignee() {
        UUID assigneeId = UUID.randomUUID();
        CreateTicketRequest request = createRequest(assigneeId);
        when(authServiceClient.isWorkspaceMember(workspaceId, assigneeId)).thenReturn(true);
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ticketService.createTicket(workspaceId, request, createdBy);

        ArgumentCaptor<Ticket> ticketCaptor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository).save(ticketCaptor.capture());
        assertThat(ticketCaptor.getValue().getAssignedTo()).isEqualTo(assigneeId);
    }

    @Test
    void getAllTickets_returnsWorkspaceScopedTicketsWithoutCallingFindAll() {
        when(ticketRepository.findAllByWorkspaceId(workspaceId)).thenReturn(List.of(ticket));

        List<TicketResponse> responses = ticketService.getAllTickets(workspaceId);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getId()).isEqualTo(ticketId);
        verify(ticketRepository).findAllByWorkspaceId(workspaceId);
        verify(ticketRepository, never()).findAll();
    }

    @Test
    void getTicketById_missingInWorkspace_throwsAndDoesNotMutate() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() -> ticketService.getTicketById(workspaceId, ticketId))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verifyNoTicketMutation();
    }

    @Test
    void updateTicket_missingInWorkspace_throwsAndDoesNotMutate() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() ->
                ticketService.updateTicket(workspaceId, ticketId, new UpdateTicketRequest()))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verifyNoTicketMutation();
    }

    @Test
    void deleteTicket_missingInWorkspace_throwsAndDoesNotMutate() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() -> ticketService.deleteTicket(workspaceId, ticketId))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verifyNoTicketMutation();
    }

    @Test
    void assignTicket_missingInWorkspace_throwsAndDoesNotMutate() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() ->
                ticketService.assignTicket(workspaceId, ticketId, new AssignTicketRequest()))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verifyNoTicketMutation();
    }

    @Test
    void deleteTicket_inWorkspaceDeletesConversationBeforeTicket() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        ticketService.deleteTicket(workspaceId, ticketId);

        InOrder inOrder = inOrder(conversationService, ticketRepository);
        inOrder.verify(conversationService).deleteConversationByTicketId(ticketId);
        inOrder.verify(ticketRepository).delete(ticket);
    }

    @Test
    void updateTicket_inWorkspace_updatesFieldsAndKeepsWorkspaceAndCreator() {
        ticket.setCreatedBy(createdBy);
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UpdateTicketRequest request = new UpdateTicketRequest();
        request.setTitle("Updated ticket");
        request.setPriority(TicketPriority.HIGH);

        ticketService.updateTicket(workspaceId, ticketId, request);

        assertThat(ticket.getTitle()).isEqualTo("Updated ticket");
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.HIGH);
        assertThat(ticket.getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(ticket.getCreatedBy()).isEqualTo(createdBy);
        assertThat(ticket.getId()).isEqualTo(ticketId);
    }

    @Test
    void updateStatus_validTransition_savesAndReturnsNewStatus() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TicketResponse response = ticketService.updateStatus(workspaceId, ticketId, TicketStatus.IN_PROGRESS);

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(response.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void updateStatus_invalidTransition_throwsAndDoesNotSave() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThatThrownBy(() -> ticketService.updateStatus(workspaceId, ticketId, TicketStatus.RESOLVED))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessage("Cannot change status from OPEN to RESOLVED. Allowed: IN_PROGRESS, CLOSED");

        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void updateStatus_ticketFromAnotherWorkspace_throwsNotFound() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() -> ticketService.updateStatus(workspaceId, ticketId, TicketStatus.IN_PROGRESS))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verifyNoTicketMutation();
    }

    @Test
    void assignTicket_inWorkspace_setsAssignee() {
        UUID assigneeId = UUID.randomUUID();
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(authServiceClient.isWorkspaceMember(workspaceId, assigneeId)).thenReturn(true);
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AssignTicketRequest request = new AssignTicketRequest();
        request.setAssignedTo(assigneeId);

        ticketService.assignTicket(workspaceId, ticketId, request);

        assertThat(ticket.getAssignedTo()).isEqualTo(assigneeId);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void assignTicket_toNonMember_throwsAndDoesNotSave() {
        UUID assigneeId = UUID.randomUUID();
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(authServiceClient.isWorkspaceMember(workspaceId, assigneeId)).thenReturn(false);

        AssignTicketRequest request = new AssignTicketRequest();
        request.setAssignedTo(assigneeId);

        assertThatThrownBy(() -> ticketService.assignTicket(workspaceId, ticketId, request))
                .isInstanceOf(InvalidAssigneeException.class);

        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void assignTicket_membershipCheckUnavailable_throwsAndDoesNotSave() {
        UUID assigneeId = UUID.randomUUID();
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(authServiceClient.isWorkspaceMember(workspaceId, assigneeId))
                .thenThrow(new MembershipCheckUnavailableException("Auth service unavailable"));

        AssignTicketRequest request = new AssignTicketRequest();
        request.setAssignedTo(assigneeId);

        assertThatThrownBy(() -> ticketService.assignTicket(workspaceId, ticketId, request))
                .isInstanceOf(MembershipCheckUnavailableException.class);

        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    private CreateTicketRequest createRequest(UUID assigneeId) {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setTitle("New ticket");
        request.setDescription("Description");
        request.setPriority(TicketPriority.HIGH);
        request.setAssignedTo(assigneeId);
        return request;
    }

    private void stubTicketMissingInWorkspace() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.empty());
    }

    private void verifyNoTicketMutation() {
        verify(ticketRepository, never()).save(any(Ticket.class));
        verify(ticketRepository, never()).delete(any(Ticket.class));
    }
}
