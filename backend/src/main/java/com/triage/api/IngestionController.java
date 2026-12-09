package com.erdem.triage.api;

import com.erdem.triage.api.dto.IngestRequest;
import com.erdem.triage.api.dto.IngestResponse;
import com.erdem.triage.service.IngestionOutcome;
import com.erdem.triage.service.IngestionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ingestion edge: accepts a single raw item as JSON ({@code {"content": "..."}})
 * or as a plain-text body, runs it through the pipeline, and returns the
 * structured analysis.
 */
@RestController
@RequestMapping("/api/v1")
public class IngestionController {

    private static final String TENANT_HEADER = "X-Tenant-Id";

    private final IngestionService ingestionService;

    public IngestionController(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping(value = "/ingest", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<IngestResponse> ingest(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @Valid @RequestBody IngestRequest request) {
        IngestionOutcome outcome = ingestionService.ingest(tenantId, request.source(), request.content());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(IngestResponse.from(outcome));
    }

    @PostMapping(value = "/ingest", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<IngestResponse> ingestRaw(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestBody String content) {
        IngestionOutcome outcome = ingestionService.ingest(tenantId, "raw", content);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(IngestResponse.from(outcome));
    }
}
