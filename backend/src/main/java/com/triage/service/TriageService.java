package com.triage.service;

import com.triage.ai.AnalysisResult;
import com.triage.ai.Analyzer;
import com.triage.channel.InboundMessage;
import com.triage.domain.Ticket;
import com.triage.privacy.Redaction;
import com.triage.privacy.Redactor;
import com.triage.ratelimit.RateLimiter;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The use case: take one normalised inbound message and decide what happens to
 * it.
 *
 * <p>Order of operations, and why:
 * <ol>
 *   <li><b>Rate limit</b> — before any work is done, let alone paid for.
 *   <li><b>Deduplicate</b> — a redelivered webhook must not become a second
 *       ticket, so this happens before anything is written.
 *   <li><b>Redact</b> — personal data is masked before the text is stored and
 *       before it leaves the building for the model.
 *   <li><b>Analyse</b> — deliberately outside any transaction. A three-second
 *       model call inside one would hold a pooled connection for three seconds
 *       and the pool would collapse under load. This is why the transactional
 *       steps live in {@link TriageWorkflow} rather than here.
 *   <li><b>Everything else</b> — one short transaction in the workflow bean.
 * </ol>
 *
 * <p>A failing model does not fail the request. The message is still stored,
 * still gets a deadline, and is flagged for human review at mid priority: an
 * outage at the AI provider must neither drop a real emergency nor page
 * on-call for every message that arrives during it.
 */
@Service
public class TriageService {

    private static final Logger log = LoggerFactory.getLogger(TriageService.class);

    private final TriageWorkflow workflow;
    private final Analyzer analyzer;
    private final Redactor redactor;
    private final RateLimiter rateLimiter;

    public TriageService(
            TriageWorkflow workflow,
            Analyzer analyzer,
            Redactor redactor,
            RateLimiter rateLimiter) {
        this.workflow = workflow;
        this.analyzer = analyzer;
        this.redactor = redactor;
        this.rateLimiter = rateLimiter;
    }

    public TriageOutcome triage(InboundMessage message) {
        if (!rateLimiter.tryAcquire(message.tenantId())) {
            throw new RateLimitExceededException(message.tenantId());
        }

        Optional<TriageOutcome> alreadySeen = workflow.findDuplicate(message);
        if (alreadySeen.isPresent()) {
            log.debug("Ignoring redelivery of {}/{}", message.channel(), message.externalId());
            return TriageOutcome.duplicateOf(alreadySeen.get());
        }

        Redaction redaction = redactor.redact(message.text());
        Ticket ticket = workflow.saveReceived(message, redaction);

        AnalysisResult result;
        boolean failed = false;
        try {
            result = analyzer.analyze(redaction.text());   // external call, no open transaction
        } catch (Exception e) {
            log.warn("Analysis failed for ticket {}: {}", ticket.getId(), e.getMessage());
            result = AnalysisResult.unavailable("unavailable", e.getMessage());
            failed = true;
        }

        return workflow.complete(ticket.getId(), message, redaction, result, failed);
    }
}
