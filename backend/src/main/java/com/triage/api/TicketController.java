package com.triage.api;

import com.triage.api.dto.CorrectionRequest;
import com.triage.api.dto.TicketDetailView;
import com.triage.api.dto.TicketView;
import com.triage.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tickets")
@Tag(name = "Tickets", description = "The queue an agent works from")
public class TicketController {

    private static final String TENANT_HEADER = "X-Tenant-Id";

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Operation(summary = "The live queue, highest priority first")
    @GetMapping
    public List<TicketView> queue(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String status) {
        return ticketService.queue(tenantId, limit, channel, priority, status);
    }

    @Operation(summary = "Most recent tickets, newest first")
    @GetMapping("/recent")
    public List<TicketView> recent(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestParam(defaultValue = "25") int limit) {
        return ticketService.recent(tenantId, limit);
    }

    @Operation(summary = "One ticket: message, the model's reasoning, the rules applied, history")
    @GetMapping("/{id}")
    public ResponseEntity<TicketDetailView> detail(@PathVariable UUID id) {
        return ResponseEntity.of(ticketService.detail(id));
    }

    @Operation(summary = "Record the first human reply — stops the SLA clock")
    @PostMapping("/{id}/respond")
    public ResponseEntity<TicketDetailView> respond(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "agent") String actor) {
        return ResponseEntity.of(ticketService.markResponded(id, actor));
    }

    @Operation(summary = "Close the ticket")
    @PostMapping("/{id}/resolve")
    public ResponseEntity<TicketDetailView> resolve(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "agent") String actor) {
        return ResponseEntity.of(ticketService.resolve(id, actor));
    }

    @Operation(summary = "Reassign to a different agent")
    @PostMapping("/{id}/assign")
    public ResponseEntity<TicketDetailView> assign(
            @PathVariable UUID id,
            @RequestParam UUID agentId,
            @RequestParam(defaultValue = "agent") String actor) {
        return ResponseEntity.of(ticketService.assign(id, agentId, actor));
    }

    @Operation(summary = "Correct the AI — the only source of ground truth for the accuracy metric")
    @PostMapping("/{id}/correction")
    public ResponseEntity<TicketDetailView> correct(
            @PathVariable UUID id,
            @Valid @RequestBody CorrectionRequest request) {
        return ResponseEntity.of(ticketService.correct(id, request));
    }
}
