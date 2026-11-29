package com.workpilot.ticketservice.security;

import com.workpilot.ticketservice.exception.WorkspaceContextRequiredException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthenticatedUserTest {

    @Test
    void requireWorkspaceId_returnsWorkspaceWhenPresent() {
        UUID workspaceId = UUID.randomUUID();
        AuthenticatedUser user = new AuthenticatedUser(
                UUID.randomUUID(),
                "user@example.com",
                workspaceId,
                "AGENT"
        );

        assertThat(user.requireWorkspaceId()).isEqualTo(workspaceId);
    }

    @Test
    void requireWorkspaceId_withoutWorkspace_throwsWorkspaceContextRequired() {
        AuthenticatedUser user = new AuthenticatedUser(
                UUID.randomUUID(),
                "user@example.com",
                null,
                null
        );

        assertThatThrownBy(user::requireWorkspaceId)
                .isInstanceOf(WorkspaceContextRequiredException.class)
                .hasMessage("No active workspace. Log in again or switch to a workspace.");
    }
}
