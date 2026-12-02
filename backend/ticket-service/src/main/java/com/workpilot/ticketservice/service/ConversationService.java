package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.dto.CreateMessageRequest;
import com.workpilot.ticketservice.dto.MessageResponse;

import java.util.List;
import java.util.UUID;

public interface ConversationService {

    MessageResponse addMessage(
            UUID workspaceId,
            UUID ticketId,
            CreateMessageRequest request,
            UUID senderId,
            UUID creatorRestriction
    );

    List<MessageResponse> getMessages(
            UUID workspaceId, UUID ticketId, UUID creatorRestriction);

    void deleteConversationByTicketId(UUID ticketId);
}