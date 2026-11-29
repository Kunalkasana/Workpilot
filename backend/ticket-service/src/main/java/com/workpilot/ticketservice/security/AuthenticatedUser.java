package com.workpilot.ticketservice.security;

import com.workpilot.ticketservice.exception.WorkspaceContextRequiredException;

import java.util.UUID;

public record AuthenticatedUser(UUID userId, String email, UUID workspaceId, String role) {

    public UUID requireWorkspaceId() {
        if (workspaceId == null) {
            throw new WorkspaceContextRequiredException(
                    "No active workspace. Log in again or switch to a workspace."
            );
        }
        return workspaceId;
    }
}
