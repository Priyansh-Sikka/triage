package com.erdem.triage.action;

import java.util.UUID;

/**
 * Port: fire the automated actions configured for a high-urgency analysis.
 * Implementations run out-of-band so ingestion latency is unaffected.
 */
public interface ActionDispatcher {

    void dispatch(UUID analysisId, ActionPayload payload);
}
