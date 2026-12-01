package com.workpilot.ticketservice.security;

import com.workpilot.ticketservice.exception.WorkspaceContextRequiredException;
import com.workpilot.ticketservice.exception.InsufficientRoleException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthenticatedUserTest {

    @Test
    void requireAnyRole_passesForAllowedRoles() {
        for (String role : new String[]{"OWNER", "ADMIN", "AGENT"}) {
            AuthenticatedUser user = new AuthenticatedUser(
                    UUID.randomUUID(),
                    "user@example.com",
                    UUID.randomUUID(),
                    role
            );

            user.requireAnyRole("OWNER", "ADMIN", "AGENT");
        }
    }

    @Test
    void requireAnyRole_rejectsCustomerRole() {
        AuthenticatedUser user = new AuthenticatedUser(
                UUID.randomUUID(),
                "user@example.com",
                UUID.randomUUID(),
                "CUSTOMER"
        );

        assertThatThrownBy(() -> user.requireAnyRole("OWNER", "ADMIN", "AGENT"))
                .isInstanceOf(InsufficientRoleException.class)
                .hasMessage("Your role is not allowed to perform this action");
    }

    @Test
    void requireAnyRole_rejectsNullRole() {
        AuthenticatedUser user = new AuthenticatedUser(
                UUID.randomUUID(),
                "user@example.com",
                UUID.randomUUID(),
                null
        );

        assertThatThrownBy(() -> user.requireAnyRole("OWNER", "ADMIN", "AGENT"))
                .isInstanceOf(InsufficientRoleException.class)
                .hasMessage("Your role is not allowed to perform this action");
    }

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
