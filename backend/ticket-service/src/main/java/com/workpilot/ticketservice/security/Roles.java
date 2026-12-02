package com.workpilot.ticketservice.security;

public final class Roles {

    public static final String OWNER = "OWNER";
    public static final String ADMIN = "ADMIN";
    public static final String AGENT = "AGENT";
    public static final String CUSTOMER = "CUSTOMER";

    public static final String[] STAFF = {OWNER, ADMIN, AGENT};
    public static final String[] MANAGERS = {OWNER, ADMIN};

    private Roles() {
    }
}
