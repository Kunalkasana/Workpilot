package com.workpilot.ticketservice.exception;

public class StaleTicketVersionException extends RuntimeException {

    public StaleTicketVersionException() {
        super("The ticket was modified by someone else. Reload it and try again.");
    }
}
