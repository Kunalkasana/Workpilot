package com.workpilot.ticketservice.service;

import com.workpilot.ticketservice.exception.TicketNotFoundException;

import java.util.UUID;

public class AspectTestServiceImpl {

    public String write(String title, Object request, UUID id) {
        return "written";
    }

    public String getRecord() {
        return "record";
    }

    public void reject(TicketNotFoundException failure) {
        throw failure;
    }

    public void fail(IllegalStateException failure) {
        throw failure;
    }
}
