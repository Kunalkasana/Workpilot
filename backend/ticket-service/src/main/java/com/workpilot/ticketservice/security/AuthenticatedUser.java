package com.workpilot.ticketservice.security;

import java.util.UUID;

public record AuthenticatedUser(UUID userId, String email, UUID workspaceId, String role) {
}
