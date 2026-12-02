package com.workpilot.ticketservice.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public class AssignTicketRequest {

    @NotNull(message = "Assigned user ID is required")
    private UUID assignedTo;

    private Long version;

    public UUID getAssignedTo() {
        return assignedTo;
    }

    public void setAssignedTo(UUID assignedTo) {
        this.assignedTo = assignedTo;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}