package com.workpilot.ticketservice.security;

import com.workpilot.ticketservice.exception.WorkspaceContextRequiredException;
import com.workpilot.ticketservice.exception.InsufficientRoleException;

import java.util.Arrays;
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

    public boolean isStaff() {
        return role != null && Arrays.asList(Roles.STAFF).contains(role);
    }

    public UUID creatorRestriction() {
        return isStaff() ? null : userId;
    }

    public void requireAnyRole(String... allowedRoles) {
        if (role == null || Arrays.stream(allowedRoles).noneMatch(role::equals)) {
            throw new InsufficientRoleException();
        }
    }
}
