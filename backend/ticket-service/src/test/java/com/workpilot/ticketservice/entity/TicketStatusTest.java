package com.workpilot.ticketservice.entity;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TicketStatusTest {

    @Test
    void canTransitionTo_allowsOnlyConfiguredTransitions() {
        Map<TicketStatus, Set<TicketStatus>> allowedTransitions = Map.of(
                TicketStatus.OPEN, Set.of(TicketStatus.IN_PROGRESS, TicketStatus.CLOSED),
                TicketStatus.IN_PROGRESS, Set.of(TicketStatus.RESOLVED, TicketStatus.OPEN),
                TicketStatus.RESOLVED, Set.of(TicketStatus.CLOSED, TicketStatus.IN_PROGRESS),
                TicketStatus.CLOSED, Set.of(TicketStatus.OPEN)
        );

        for (TicketStatus source : TicketStatus.values()) {
            for (TicketStatus target : TicketStatus.values()) {
                assertThat(source.canTransitionTo(target))
                        .as("transition from %s to %s", source, target)
                        .isEqualTo(allowedTransitions.get(source).contains(target));
            }
        }
    }
}
