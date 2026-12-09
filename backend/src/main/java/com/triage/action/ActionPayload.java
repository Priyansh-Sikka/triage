package com.erdem.triage.action;

import java.util.UUID;

/** The structured event delivered to a webhook or summarised into an e-mail. */
public record ActionPayload(
        UUID ingestionId,
        String tenantId,
        int urgencyScore,
        String category,
        String summary,
        String model) {}
