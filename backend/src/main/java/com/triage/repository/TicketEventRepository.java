package com.triage.repository;

import com.triage.domain.TicketEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketEventRepository extends JpaRepository<TicketEvent, UUID> {

    @Query("select e from TicketEvent e where e.ticket.id = :ticketId order by e.createdAt asc")
    List<TicketEvent> findForTicket(@Param("ticketId") UUID ticketId);
}
