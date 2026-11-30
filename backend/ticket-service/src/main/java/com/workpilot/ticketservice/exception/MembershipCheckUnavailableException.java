package com.workpilot.ticketservice.exception;

public class MembershipCheckUnavailableException extends RuntimeException {

    public MembershipCheckUnavailableException(String message) {
        super(message);
    }

    public MembershipCheckUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
