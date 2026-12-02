package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.dto.CreateMessageRequest;
import com.workpilot.ticketservice.dto.MessageResponse;
import com.workpilot.ticketservice.entity.Conversation;
import com.workpilot.ticketservice.entity.Message;
import com.workpilot.ticketservice.entity.Ticket;
import com.workpilot.ticketservice.exception.TicketNotFoundException;
import com.workpilot.ticketservice.repository.ConversationRepository;
import com.workpilot.ticketservice.repository.MessageRepository;
import com.workpilot.ticketservice.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationServiceImplTest {

    @Mock
    private TicketRepository ticketRepository;

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ModelMapper modelMapper;

    private ConversationServiceImpl conversationService;
    private UUID workspaceId;
    private UUID ticketId;
    private UUID senderId;
    private Ticket ticket;

    @BeforeEach
    void setUp() {
        conversationService = new ConversationServiceImpl(
                ticketRepository,
                conversationRepository,
                messageRepository,
                modelMapper
        );

        workspaceId = UUID.randomUUID();
        ticketId = UUID.randomUUID();
        senderId = UUID.randomUUID();
        ticket = new Ticket();
        ReflectionTestUtils.setField(ticket, "id", ticketId);
        ticket.setWorkspaceId(workspaceId);
    }

    @Test
    void addMessage_ticketMissingInWorkspace_throwsWithoutSaving() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() ->
                conversationService.addMessage(
                        workspaceId, ticketId, messageRequest(), senderId, null))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verify(conversationRepository, never()).save(any(Conversation.class));
        verify(messageRepository, never()).save(any(Message.class));
    }

    @Test
    void getMessages_ticketMissingInWorkspace_throwsWithoutSaving() {
        stubTicketMissingInWorkspace();

        assertThatThrownBy(() -> conversationService.getMessages(workspaceId, ticketId, null))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verify(conversationRepository, never()).save(any(Conversation.class));
        verify(messageRepository, never()).save(any(Message.class));
    }

    @Test
    void staffCanAddMessageToAnotherCreatorsTicket() {
        ticket.setCreatedBy(UUID.randomUUID());
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(conversationRepository.findByTicketId(ticketId)).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(messageRepository.save(any(Message.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        MessageResponse response = new MessageResponse();
        when(modelMapper.map(any(Message.class), eq(MessageResponse.class))).thenReturn(response);

        MessageResponse result = conversationService.addMessage(
                workspaceId,
                ticketId,
                messageRequest(),
                senderId,
                null
        );

        assertThat(result).isSameAs(response);
        ArgumentCaptor<Conversation> conversationCaptor =
                ArgumentCaptor.forClass(Conversation.class);
        verify(conversationRepository).save(conversationCaptor.capture());
        assertThat(conversationCaptor.getValue().getTicket()).isSameAs(ticket);

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).save(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getConversation())
                .isSameAs(conversationCaptor.getValue());
        assertThat(messageCaptor.getValue().getSenderId()).isEqualTo(senderId);
        assertThat(messageCaptor.getValue().getContent()).isEqualTo("Test message");
    }

    @Test
    void restrictedCallerCanAddMessageToOwnTicket() {
        ticket.setCreatedBy(senderId);
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(conversationRepository.findByTicketId(ticketId)).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(messageRepository.save(any(Message.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(modelMapper.map(any(Message.class), eq(MessageResponse.class)))
                .thenReturn(new MessageResponse());

        assertThat(conversationService.addMessage(
                workspaceId, ticketId, messageRequest(), senderId, senderId))
                .isNotNull();

        verify(messageRepository).save(any(Message.class));
    }

    @Test
    void addMessage_reusesExistingConversation() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        Conversation conversation = new Conversation();
        conversation.setTicket(ticket);
        when(conversationRepository.findByTicketId(ticketId))
                .thenReturn(Optional.of(conversation));
        when(messageRepository.save(any(Message.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(modelMapper.map(any(Message.class), eq(MessageResponse.class)))
                .thenReturn(new MessageResponse());

        conversationService.addMessage(
                workspaceId, ticketId, messageRequest(), senderId, null);

        verify(conversationRepository, never()).save(any(Conversation.class));
        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).save(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getConversation()).isSameAs(conversation);
    }

    @Test
    void staffCanReadAnotherCreatorsTicketWithoutConversation() {
        ticket.setCreatedBy(UUID.randomUUID());
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(conversationRepository.findByTicketId(ticketId)).thenReturn(Optional.empty());

        assertThat(conversationService.getMessages(workspaceId, ticketId, null)).isEmpty();
    }

    @Test
    void addMessage_restrictedCallerCannotMessageAnotherCreatorsTicket() {
        ticket.setCreatedBy(UUID.randomUUID());
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThatThrownBy(() ->
                conversationService.addMessage(
                        workspaceId, ticketId, messageRequest(), senderId, senderId))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verify(conversationRepository, never()).save(any(Conversation.class));
        verify(messageRepository, never()).save(any(Message.class));
    }

    @Test
    void getMessages_restrictedCallerCannotReadAnotherCreatorsTicket() {
        ticket.setCreatedBy(UUID.randomUUID());
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));

        assertThatThrownBy(() ->
                conversationService.getMessages(workspaceId, ticketId, senderId))
                .isInstanceOf(TicketNotFoundException.class)
                .hasMessage("Ticket not found with ID: " + ticketId);

        verify(conversationRepository, never()).save(any(Conversation.class));
        verify(messageRepository, never()).save(any(Message.class));
    }

    @Test
    void restrictedCallerCanReadOwnTicketMessages() {
        ticket.setCreatedBy(senderId);
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.of(ticket));
        when(conversationRepository.findByTicketId(ticketId)).thenReturn(Optional.empty());

        assertThat(conversationService.getMessages(workspaceId, ticketId, senderId)).isEmpty();
    }

    private void stubTicketMissingInWorkspace() {
        when(ticketRepository.findByIdAndWorkspaceId(ticketId, workspaceId))
                .thenReturn(Optional.empty());
    }

    private CreateMessageRequest messageRequest() {
        CreateMessageRequest request = new CreateMessageRequest();
        request.setContent("Test message");
        return request;
    }
}
