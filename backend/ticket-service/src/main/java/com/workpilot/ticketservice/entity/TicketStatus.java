package com.workpilot.ticketservice.entity;

import java.util.List;

public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    RESOLVED,
    CLOSED;

    public boolean canTransitionTo(TicketStatus target) {
        return allowedTargets().contains(target);
    }

    public List<TicketStatus> allowedTargets() {
        return switch (this) {
            case OPEN -> List.of(IN_PROGRESS, CLOSED);
            case IN_PROGRESS -> List.of(RESOLVED, OPEN);
            case RESOLVED -> List.of(CLOSED, IN_PROGRESS);
            case CLOSED -> List.of(OPEN);
        };
    }
}