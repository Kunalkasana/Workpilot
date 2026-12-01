package com.workpilot.ticketservice.exception;

public class InsufficientRoleException extends RuntimeException {

    public InsufficientRoleException() {
        super("Your role is not allowed to perform this action");
    }
}
