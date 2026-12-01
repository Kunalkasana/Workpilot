package com.workpilot.ticketservice.exception;

import com.workpilot.ticketservice.entity.TicketStatus;

import java.util.stream.Collectors;

public class InvalidStatusTransitionException extends RuntimeException {

    public InvalidStatusTransitionException(TicketStatus currentStatus, TicketStatus targetStatus) {
        super("Cannot change status from " + currentStatus + " to " + targetStatus + ". Allowed: "
                + currentStatus.allowedTargets().stream()
                .map(TicketStatus::name)
                .collect(Collectors.joining(", ")));
    }
}
