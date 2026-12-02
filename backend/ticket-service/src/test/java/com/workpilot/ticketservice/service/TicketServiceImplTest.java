package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.client.AuthServiceClient;
import com.workpilot.ticketservice.config.ModelMapperConfig;
import com.workpilot.ticketservice.dto.AssignTicketRequest;
import com.workpilot.ticketservice.dto.CreateTicketRequest;
import com.workpilot.ticketservice.dto.PageResponse;
import com.workpilot.ticketservice.dto.TicketResponse;
import com.workpilot.ticketservice.dto.UpdateTicketRequest;
import com.workpilot.ticketservice.entity.Ticket;
import com.workpilot.ticketservice.entity.TicketPriority;
import com.workpilot.ticketservice.entity.TicketStatus;
import com.workpilot.ticketservice.exception.InvalidAssigneeException;
import com.workpilot.ticketservice.exception.InvalidQueryParameterException;
import com.workpilot.ticketservice.exception.InvalidStatusTransitionException;
import com.workpilot.ticketservice.exception.InsufficientRoleException;
import com.workpilot.ticketservice.exception.MembershipCheckUnavailableException;
import com.workpilot.ticketservice.exception.StaleTicketVersionException;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.repository.TicketRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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
        ticket.setVersion(2L);
    }

    @Test
    void createTicket_setsCreatorAndWorkspaceOnSavedTicket() {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setTitle("New ticket");
        request.setDescription("Description");
        request.setPriority(TicketPriority.HIGH);
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ticketService.createTicket(workspaceId, request, createdBy, null);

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

        assertThatThrownBy(() -> ticketService.createTicket(workspaceId, request, createdBy, null))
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

        ticketService.createTicket(workspaceId, request, createdBy, null);

        ArgumentCaptor<Ticket> ticketCaptor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository).save(ticketCaptor.capture());
        assertThat(ticketCaptor.getValue().getAssignedTo()).isEqualTo(assigneeId);
    }

    @Test
    void createTicket_restrictedCallerWithAssignee_throwsBeforeAuthServiceOrDatabase() {
        UUID assigneeId = UUID.randomUUID();
        CreateTicketRequest request = createRequest(assigneeId);

        assertThatThrownBy(() ->
                ticketService.createTicket(workspaceId, request, createdBy, createdBy))
                .isInstanceOf(InsufficientRoleException.class)
                .hasMessage("Your role is not allowed to perform this action");

        verifyNoInteractions(authServiceClient);
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void createTicket_restrictedCallerWithoutAssignee_succeeds() {
        CreateTicketRequest request = createRequest(null);
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ticketService.createTicket(workspaceId, request, createdBy, createdBy);

        ArgumentCaptor<Ticket> ticketCaptor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository).save(ticketCaptor.capture());
        assertThat(ticketCaptor.getValue().getCreatedBy()).isEqualTo(createdBy);
        verifyNoInteractions(authServiceClient);
    }

    @Test
    void listTickets_alwaysScopesByWorkspaceAndMapsPageMetadata() {
        Pageable pageable = PageRequest.of(0, 20,
                Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.ASC, "id")));
        when(ticketRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(ticket), pageable, 41));

        PageResponse<TicketResponse> response = ticketService.listTickets(
                workspaceId, null, createdBy, null, null, null, false, 0, 20, null);

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getId()).isEqualTo(ticketId);
        assertThat(response.getPage()).isZero();
        assertThat(response.getSize()).isEqualTo(20);
        assertThat(response.getTotalElements()).isEqualTo(41);
        assertThat(response.getTotalPages()).isEqualTo(3);

        ArgumentCaptor<Specification<Ticket>> specificationCaptor =
                ArgumentCaptor.forClass(Specification.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketRepository).findAll(specificationCaptor.capture(), pageableCaptor.capture());
        assertThat(specificationCaptor.getValue()).isNotNull();
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(pageableCaptor.getValue().getSort().getOrderFor("id").getDirection())
                .isEqualTo(Sort.Direction.ASC);

    }

    @Test
    void listTickets_mineUsesCallerAsAssigneeAndRetainsWorkspaceFilter() {
        when(ticketRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        UUID callerId = UUID.randomUUID();

        ticketService.listTickets(workspaceId, null, callerId, null, null, null, true, 0, 20,
                "createdAt,desc");

        ArgumentCaptor<Specification<Ticket>> specificationCaptor =
                ArgumentCaptor.forClass(Specification.class);
        verify(ticketRepository).findAll(specificationCaptor.capture(), any(Pageable.class));
        Root<Ticket> root = org.mockito.Mockito.mock(Root.class);
        CriteriaQuery<?> query = org.mockito.Mockito.mock(CriteriaQuery.class);
        CriteriaBuilder criteriaBuilder = org.mockito.Mockito.mock(CriteriaBuilder.class);
        Path<Object> workspacePath = org.mockito.Mockito.mock(Path.class);
        Path<Object> assignedToPath = org.mockito.Mockito.mock(Path.class);
        when(root.<Object>get("workspaceId")).thenReturn(workspacePath);
        when(root.<Object>get("assignedTo")).thenReturn(assignedToPath);

        specificationCaptor.getValue().toPredicate(root, query, criteriaBuilder);

        verify(criteriaBuilder).equal(workspacePath, workspaceId);
        verify(criteriaBuilder).equal(assignedToPath, callerId);
    }

    @Test
    void listTickets_withCreatorRestrictionAddsCreatedBySpecification() {
        when(ticketRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        ticketService.listTickets(
                workspaceId, createdBy, createdBy, null, null, null, false, 0, 20,
                "createdAt,desc");

        ArgumentCaptor<Specification<Ticket>> specificationCaptor =
                ArgumentCaptor.forClass(Specification.class);
        verify(ticketRepository).findAll(specificationCaptor.capture(), any(Pageable.class));
        Root<Ticket> root = org.mockito.Mockito.mock(Root.class);
        CriteriaQuery<?> query = org.mockito.Mockito.mock(CriteriaQuery.class);
        CriteriaBuilder criteriaBuilder = org.mockito.Mockito.mock(CriteriaBuilder.class);
        Path<Object> createdByPath = org.mockito.Mockito.mock(Path.class);
        Path<Object> workspacePath = org.mockito.Mockito.mock(Path.class);
        when(root.<Object>get("createdBy")).thenReturn(createdByPath);
        when(root.<Object>get("workspaceId")).thenReturn(workspacePath);

        specificationCaptor.getValue().toPredicate(root, query, criteriaBuilder);

        verify(criteriaBuilder).equal(workspacePath, workspaceId);
        verify(criteriaBuilder).equal(createdByPath, createdBy);
    }

    @Test
    void listTickets_combinesOptionalFiltersWithWorkspaceScope() {
        when(ticketRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        UUID assigneeId = UUID.randomUUID();

        ticketService.listTickets(workspaceId, null, createdBy, TicketStatus.OPEN,
                TicketPriority.HIGH, assigneeId, false, 0, 20, "createdAt,desc");

        ArgumentCaptor<Specification<Ticket>> specificationCaptor =
                ArgumentCaptor.forClass(Specification.class);
        verify(ticketRepository).findAll(specificationCaptor.capture(), any(Pageable.class));
        Root<Ticket> root = org.mockito.Mockito.mock(Root.class);
        CriteriaQuery<?> query = org.mockito.Mockito.mock(CriteriaQuery.class);
        CriteriaBuilder criteriaBuilder = org.mockito.Mockito.mock(CriteriaBuilder.class);
        Path<Object> workspacePath = org.mockito.Mockito.mock(Path.class);
        Path<Object> statusPath = org.mockito.Mockito.mock(Path.class);
        Path<Object> priorityPath = org.mockito.Mockito.mock(Path.class);
        Path<Object> assignedToPath = org.mockito.Mockito.mock(Path.class);
        when(root.<Object>get("workspaceId")).thenReturn(workspacePath);
        when(root.<Object>get("status")).thenReturn(statusPath);
        when(root.<Object>get("priority")).thenReturn(priorityPath);
        when(root.<Object>get("assignedTo")).thenReturn(assignedToPath);

        specificationCaptor.getValue().toPredicate(root, query, criteriaBuilder);

        verify(criteriaBuilder).equal(workspacePath, workspaceId);
        verify(criteriaBuilder).equal(statusPath, TicketStatus.OPEN);
        verify(criteriaBuilder).equal(priorityPath, TicketPriority.HIGH);
        verify(criteriaBuilder).equal(assignedToPath, assigneeId);
    }

    @Test
    void listTickets_rejectsMineTogetherWithAssignedTo() {
        UUID assigneeId = UUID.randomUUID();

        assertThatThrownBy(() -> ticketService.listTickets(
                workspaceId, null, createdBy, null, null, assigneeId, true, 0, 20,
                "createdAt,desc"))
                .isInstanceOf(InvalidQueryParameterException.class)
                .hasMessage("Use either 'mine' or 'assignedTo', not both");
    }

    @Test
    void listTickets_rejectsInvalidPageAndSize() {
        assertThatThrownBy(() -> ticketService.listTickets(
                workspaceId, null, createdBy, null, null, null, false, -1, 20,
                "createdAt,desc"))
                .isInstanceOf(InvalidQueryParameterException.class)
                .hasMessage("Page must be greater than or equal to 0");
        assertThatThrownBy(() -> ticketService.listTickets(
                workspaceId, null, createdBy, null, null, null, false, 0, 0,
                "createdAt,desc"))
                .isInstanceOf(InvalidQueryParameterException.class)
                .hasMessage("Size must be between 1 and 100");
        assertThatThrownBy(() -> ticketService.listTickets(
                workspaceId, null, createdBy, null, null, null, false, 0, 101,
                "createdAt,desc"))
                .isInstanceOf(InvalidQueryParameterException.class)
                .hasMessage("Size must be between 1 and 100");
    }

    @Test
    void listTickets_rejectsUnsupportedSortField() {
        assertThatThrownBy(() -> ticketService.listTickets(
                workspaceId, null, createdBy, null, null, null, false, 0, 20,
                "priority,asc"))
                .isInstanceOf(InvalidQueryParameterException.class)
                .hasMessage("Unsupported sort field 'priority'. Allowed: createdAt, updatedAt, title");
    }

    @Test
    void listTickets_acceptsSortDirectionsCaseInsensitivelyAndAddsIdTieBreaker() {
        when(ticketRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        ticketService.listTickets(workspaceId, null, createdBy, null, null, null, false, 0, 20,
                "title,asc");
        ticketService.listTickets(workspaceId, null, createdBy, null, null, null, false, 0, 20,
                "createdAt,DESC");

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketRepository, org.mockito.Mockito.times(2))
                .findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getAllValues().get(0).getSort().getOrderFor("title").getDirection())
                .isEqualTo(Sort.Direction.ASC);
        assertThat(pageableCaptor.getAllValues().get(1).getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(pageableCaptor.getAllValues())
                .allSatisfy(page -> assertThat(page.getSort().getOrderFor("id").getDirection())
                        .isEqualTo(Sort.Direction.ASC));
    }

    @Test
    void getTicketById_missingInWorkspace_throwsAndDoesNotMutate() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() -> ticketService.getTicketById(workspaceId, ticketId, null))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verifyNoTicketMutation();
    }

    @Test
    void getTicketById_restrictedCallerCannotReadAnotherCreatorsTicket() {
        ticket.setCreatedBy(UUID.randomUUID());
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThatThrownBy(() -> ticketService.getTicketById(workspaceId, ticketId, createdBy))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);
    }

    @Test
    void getTicketById_restrictedCallerCanReadOwnTicket() {
        ticket.setCreatedBy(createdBy);
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThat(ticketService.getTicketById(workspaceId, ticketId, createdBy).getId())
                .isEqualTo(ticketId);
    }

    @Test
    void getTicketById_staffCanReadAnyTicket() {
        ticket.setCreatedBy(UUID.randomUUID());
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThat(ticketService.getTicketById(workspaceId, ticketId, null).getId())
                .isEqualTo(ticketId);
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

        TicketResponse response = ticketService.updateStatus(
                workspaceId, ticketId, TicketStatus.IN_PROGRESS, null);

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(response.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(response.getVersion()).isEqualTo(2L);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void updateStatus_invalidTransition_throwsAndDoesNotSave() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThatThrownBy(() ->
                ticketService.updateStatus(workspaceId, ticketId, TicketStatus.RESOLVED, null))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessage("Cannot change status from OPEN to RESOLVED. Allowed: IN_PROGRESS, CLOSED");

        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void updateStatus_ticketFromAnotherWorkspace_throwsNotFound() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() ->
                ticketService.updateStatus(workspaceId, ticketId, TicketStatus.IN_PROGRESS, null))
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

    @Test
    void updateTicket_matchingVersion_savesAndReturnsVersion() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        UpdateTicketRequest request = new UpdateTicketRequest();
        request.setTitle("Updated ticket");
        request.setPriority(TicketPriority.HIGH);
        request.setVersion(2L);

        TicketResponse response = ticketService.updateTicket(workspaceId, ticketId, request);

        assertThat(response.getVersion()).isEqualTo(2L);
        assertThat(ticket.getVersion()).isEqualTo(2L);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void updateTicket_mismatchingVersion_throwsAndDoesNotSave() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        UpdateTicketRequest request = new UpdateTicketRequest();
        request.setVersion(1L);

        assertThatThrownBy(() -> ticketService.updateTicket(workspaceId, ticketId, request))
                .isInstanceOf(StaleTicketVersionException.class)
                .hasMessage("The ticket was modified by someone else. Reload it and try again.");

        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void updateStatus_matchingVersion_saves() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ticketService.updateStatus(workspaceId, ticketId, TicketStatus.IN_PROGRESS, 2L);

        verify(ticketRepository).save(ticket);
    }

    @Test
    void updateStatus_mismatchingVersion_throwsAndDoesNotSave() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThatThrownBy(() ->
                ticketService.updateStatus(workspaceId, ticketId, TicketStatus.IN_PROGRESS, 1L))
                .isInstanceOf(StaleTicketVersionException.class);

        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void assignTicket_matchingVersion_saves() {
        UUID assigneeId = UUID.randomUUID();
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(authServiceClient.isWorkspaceMember(workspaceId, assigneeId)).thenReturn(true);
        when(ticketRepository.save(any(Ticket.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        AssignTicketRequest request = new AssignTicketRequest();
        request.setAssignedTo(assigneeId);
        request.setVersion(2L);

        ticketService.assignTicket(workspaceId, ticketId, request);

        verify(ticketRepository).save(ticket);
        verify(authServiceClient).isWorkspaceMember(workspaceId, assigneeId);
    }

    @Test
    void assignTicket_mismatchingVersion_doesNotCheckAssigneeOrSave() {
        UUID assigneeId = UUID.randomUUID();
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        AssignTicketRequest request = new AssignTicketRequest();
        request.setAssignedTo(assigneeId);
        request.setVersion(1L);

        assertThatThrownBy(() -> ticketService.assignTicket(workspaceId, ticketId, request))
                .isInstanceOf(StaleTicketVersionException.class);

        verify(ticketRepository, never()).save(any(Ticket.class));
        verifyNoInteractions(authServiceClient);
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
