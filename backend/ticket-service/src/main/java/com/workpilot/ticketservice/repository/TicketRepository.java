package com.workpilot.ticketservice.repository;

import com.workpilot.ticketservice.entity.Ticket;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID>, JpaSpecificationExecutor<Ticket> {

    Optional<Ticket> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    List<Ticket> findAllByWorkspaceId(UUID workspaceId);
}