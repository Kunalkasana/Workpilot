package com.workpilot.ticketservice.exception;

public class InvalidAssigneeException extends RuntimeException {

    public InvalidAssigneeException(String message) {
        super(message);
    }
}
