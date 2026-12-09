package com.triage.api;

import com.triage.api.dto.IncidentView;
import com.triage.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/incidents")
@Tag(name = "Incidents", description = "Bursts of related reports, grouped")
public class IncidentController {

    private final TicketService ticketService;

    public IncidentController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping
    public List<IncidentView> list(
            @RequestHeader(name = "X-Tenant-Id", defaultValue = "default") String tenantId,
            @RequestParam(defaultValue = "25") int limit) {
        return ticketService.incidents(tenantId, limit);
    }

    @Operation(summary = "One incident and every ticket attached to it")
    @GetMapping("/{id}")
    public ResponseEntity<IncidentView> detail(@PathVariable UUID id) {
        return ResponseEntity.of(ticketService.incident(id));
    }

    @PostMapping("/{id}/resolve")
    public ResponseEntity<IncidentView> resolve(@PathVariable UUID id) {
        return ResponseEntity.of(ticketService.resolveIncident(id));
    }
}
