package com.triage.channel;

import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import java.time.Instant;

/**
 * The one shape every channel normalises into.
 *
 * <p>E-mail, WhatsApp, a chatbot handoff and a call transcript look nothing
 * alike on the wire. Each adapter's only job is to produce this record; every
 * step after it — redaction, scoring, grouping, deadlines, routing — is
 * written once and knows nothing about channels.
 *
 * @param externalId the channel's own id for the message (e-mail Message-ID,
 *     Twilio SID, call id). Carrying it is what makes redelivery safe: the
 *     unique index on (tenant, channel, externalId) turns a retried webhook
 *     into a no-op instead of a second ticket.
 */
public record InboundMessage(
        String tenantId,
        Channel channel,
        String externalId,
        String customerId,
        CustomerPlan plan,
        String subject,
        String text,
        Instant receivedAt,
        String source) {

    public InboundMessage {
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = "default";
        }
        if (channel == null) {
            channel = Channel.API;
        }
        if (plan == null) {
            plan = CustomerPlan.STANDARD;
        }
        if (receivedAt == null) {
            receivedAt = Instant.now();
        }
    }

    public static InboundMessage api(String tenantId, String source, String text) {
        return new InboundMessage(
                tenantId, Channel.API, null, null, CustomerPlan.STANDARD, null, text, Instant.now(), source);
    }
}
