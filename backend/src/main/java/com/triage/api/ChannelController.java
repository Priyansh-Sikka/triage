package com.triage.api;

import com.triage.api.dto.IngestRequest;
import com.triage.api.dto.TriageResponse;
import com.triage.channel.InboundMessage;
import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import com.triage.service.TriageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * One entry point per channel. Each does nothing but translate a provider's
 * shape into {@link InboundMessage} — all the judgement lives behind them, so
 * adding a channel never touches the pipeline.
 *
 * <p>Every adapter passes through the provider's own message id. That is what
 * makes these endpoints safe to retry: webhooks are delivered at-least-once by
 * every provider worth using, and without the id a retry would become a second
 * ticket and a second page to on-call.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Channels", description = "Inbound message adapters")
public class ChannelController {

    private static final String TENANT_HEADER = "X-Tenant-Id";

    private final TriageService triageService;

    public ChannelController(TriageService triageService) {
        this.triageService = triageService;
    }

    // ------------------------------------------------------------ generic --

    @Operation(summary = "Generic ingestion (JSON)")
    @PostMapping(value = "/ingest", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TriageResponse> ingest(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @Valid @RequestBody IngestRequest request) {
        return respond(new InboundMessage(
                tenantId,
                request.channel() == null ? Channel.API : request.channel(),
                request.externalId(),
                request.customerId(),
                request.plan(),
                request.subject(),
                request.content(),
                Instant.now(),
                request.source()));
    }

    @Operation(summary = "Generic ingestion (raw text body)")
    @PostMapping(value = "/ingest", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<TriageResponse> ingestRaw(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestBody String content) {
        return respond(InboundMessage.api(tenantId, "raw", content));
    }

    // -------------------------------------------------------------- email --

    /**
     * Inbound-email webhook, in the shape SendGrid / Mailgun / Postmark post.
     * The {@code Message-ID} is the dedupe key; mail providers retry freely.
     */
    @Operation(summary = "Inbound e-mail webhook")
    @PostMapping(value = "/channels/email", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TriageResponse> email(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestBody Map<String, Object> payload) {
        String body = firstNonBlank(payload, "text", "body-plain", "TextBody", "stripped-text", "html");
        return respond(new InboundMessage(
                tenantId,
                Channel.EMAIL,
                firstNonBlank(payload, "Message-ID", "message-id", "MessageID", "messageId"),
                firstNonBlank(payload, "from", "From", "sender"),
                planOf(payload),
                firstNonBlank(payload, "subject", "Subject"),
                body,
                Instant.now(),
                "email-webhook"));
    }

    // ----------------------------------------------------------- whatsapp --

    /**
     * Twilio posts WhatsApp messages as form-encoded fields: {@code MessageSid},
     * {@code From}, {@code Body}. Twilio retries on any non-2xx, so returning
     * 200 for a duplicate rather than erroring is what stops a retry storm.
     */
    @Operation(summary = "WhatsApp webhook (Twilio form-encoded)")
    @PostMapping(value = "/channels/whatsapp",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<TriageResponse> whatsapp(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestParam Map<String, String> form) {
        return respond(new InboundMessage(
                tenantId,
                Channel.WHATSAPP,
                form.getOrDefault("MessageSid", form.get("SmsMessageSid")),
                form.getOrDefault("From", form.get("WaId")),
                CustomerPlan.STANDARD,
                null,
                form.getOrDefault("Body", ""),
                Instant.now(),
                "twilio"));
    }

    /** JSON variant, for Meta's Cloud API or a local test harness. */
    @Operation(summary = "WhatsApp webhook (JSON)")
    @PostMapping(value = "/channels/whatsapp", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TriageResponse> whatsappJson(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestBody Map<String, Object> payload) {
        return respond(new InboundMessage(
                tenantId,
                Channel.WHATSAPP,
                firstNonBlank(payload, "id", "messageId", "MessageSid"),
                firstNonBlank(payload, "from", "wa_id"),
                planOf(payload),
                null,
                firstNonBlank(payload, "text", "body", "Body"),
                Instant.now(),
                "whatsapp"));
    }

    // ------------------------------------------------------- chat handoff --

    /**
     * What a chatbot posts when it gives up. The transcript is sent whole: the
     * handoff itself is the signal, and the conversation leading to it is what
     * a human needs in order not to start from scratch.
     */
    @Operation(summary = "Chatbot handoff to a human")
    @PostMapping(value = "/channels/chat", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TriageResponse> chat(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestBody Map<String, Object> payload) {
        String transcript = firstNonBlank(payload, "transcript", "text", "messages");
        String reason = firstNonBlank(payload, "reason", "handoffReason");
        String body = reason == null ? transcript : "Bot handed off (" + reason + "):\n" + transcript;
        return respond(new InboundMessage(
                tenantId,
                Channel.CHAT_HANDOFF,
                firstNonBlank(payload, "conversationId", "sessionId", "id"),
                firstNonBlank(payload, "customerId", "visitorId"),
                planOf(payload),
                "Chat handoff",
                body,
                Instant.now(),
                "chat-widget"));
    }

    // -------------------------------------------------------------- voice --

    /**
     * A transcribed call. Speech-to-text runs upstream — this takes the text,
     * which is how phone support is processed in practice: the call is recorded,
     * transcribed when it ends, and the transcript is what gets triaged.
     */
    @Operation(summary = "Call transcript")
    @PostMapping(value = "/channels/voice", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TriageResponse> voice(
            @RequestHeader(name = TENANT_HEADER, defaultValue = "default") String tenantId,
            @RequestBody Map<String, Object> payload) {
        String transcript = firstNonBlank(payload, "transcript", "text", "TranscriptionText");
        String duration = firstNonBlank(payload, "durationSeconds", "CallDuration");
        String subject = duration == null ? "Call transcript" : "Call transcript (" + duration + "s)";
        return respond(new InboundMessage(
                tenantId,
                Channel.VOICE,
                firstNonBlank(payload, "callId", "CallSid", "id"),
                firstNonBlank(payload, "from", "From", "customerId"),
                planOf(payload),
                subject,
                transcript,
                Instant.now(),
                "voice"));
    }

    // ------------------------------------------------------------ helpers --

    private ResponseEntity<TriageResponse> respond(InboundMessage message) {
        TriageResponse response = TriageResponse.from(triageService.triage(message));
        // 200 for a duplicate so a retrying provider stops retrying; 201 when a
        // ticket was actually created.
        return response.duplicate()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(201).body(response);
    }

    private static String firstNonBlank(Map<String, ?> payload, String... keys) {
        for (String key : keys) {
            Object value = payload.get(key);
            if (value != null && !value.toString().isBlank()) {
                return value.toString();
            }
        }
        return null;
    }

    private static CustomerPlan planOf(Map<String, ?> payload) {
        String raw = firstNonBlank(payload, "plan", "customerPlan", "tier");
        if (raw == null) {
            return CustomerPlan.STANDARD;
        }
        try {
            return CustomerPlan.valueOf(raw.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return CustomerPlan.STANDARD;
        }
    }
}
