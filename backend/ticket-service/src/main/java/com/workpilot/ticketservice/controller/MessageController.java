package com.workpilot.ticketservice.controller;

import com.workpilot.ticketservice.dto.CreateMessageRequest;
import com.workpilot.ticketservice.dto.MessageResponse;
import com.workpilot.ticketservice.service.ConversationService;
import com.workpilot.ticketservice.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tickets/{ticketId}/messages")
public class MessageController {

    private final ConversationService conversationService;

    public MessageController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    public ResponseEntity<MessageResponse> addMessage(
            @PathVariable UUID ticketId,
            @Valid @RequestBody CreateMessageRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        UUID workspaceId = user.requireWorkspaceId();

        MessageResponse response =
                conversationService.addMessage(
                        workspaceId,
                        ticketId,
                        request,
                        user.userId(),
                        user.creatorRestriction()
                );

        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    public ResponseEntity<List<MessageResponse>> getMessages(
            @PathVariable UUID ticketId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        UUID workspaceId = user.requireWorkspaceId();

        return ResponseEntity.ok(conversationService.getMessages(
                workspaceId, ticketId, user.creatorRestriction()));
    }
}