package com.triage.notify;

import com.triage.domain.AlertKind;

/**
 * One notification to send.
 *
 * @param subjectId what the alert is about (ticket or incident id) — with
 *                  {@code kind}, this forms the key that makes it send-once
 */
public record Alert(
        String tenantId,
        AlertKind kind,
        String subjectId,
        String recipientEmail,
        String subject,
        String body,
        Object webhookPayload) {}
