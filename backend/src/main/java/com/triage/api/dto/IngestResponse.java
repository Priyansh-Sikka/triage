package com.erdem.triage.api.dto;

import com.erdem.triage.service.IngestionOutcome;
import java.util.UUID;

public record IngestResponse(
        UUID ingestionId,
        UUID analysisId,
        int urgencyScore,
        String category,
        String summary,
        boolean fromCache,
        boolean actionsTriggered) {

    public static IngestResponse from(IngestionOutcome outcome) {
        return new IngestResponse(
                outcome.ingestionId(),
                outcome.analysisId(),
                outcome.urgencyScore(),
                outcome.category().name(),
                outcome.summary(),
                outcome.fromCache(),
                outcome.actionsTriggered());
    }
}
