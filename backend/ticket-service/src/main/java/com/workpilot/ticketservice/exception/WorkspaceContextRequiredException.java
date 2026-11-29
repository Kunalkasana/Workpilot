package com.workpilot.ticketservice.exception;

public class WorkspaceContextRequiredException extends RuntimeException {

    public WorkspaceContextRequiredException(String message) {
        super(message);
    }
}
