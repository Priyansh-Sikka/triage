package com.erdem.triage.service;

import com.erdem.triage.ai.AnalysisResult;
import com.erdem.triage.ai.Analyzer;
import com.erdem.triage.action.ActionDispatcher;
import com.erdem.triage.action.ActionPayload;
import com.erdem.triage.domain.Analysis;
import com.erdem.triage.domain.Ingestion;
import com.erdem.triage.domain.IngestionStatus;
import com.erdem.triage.ratelimit.RateLimiter;
import com.erdem.triage.repository.AnalysisRepository;
import com.erdem.triage.repository.IngestionRepository;
import com.erdem.triage.support.Hashing;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The pipeline use case: rate-limit, persist the raw item, analyse it with the
 * AI agent, persist the structured result, and trigger actions when urgent.
 *
 * The external LLM call deliberately runs <em>outside</em> a database
 * transaction so a slow model response never holds a pooled connection open;
 * each persistence step is its own short transaction.
 */
@Service
public class IngestionService {

    private final IngestionRepository ingestionRepository;
    private final AnalysisRepository analysisRepository;
    private final Analyzer analyzer;
    private final ActionDispatcher actionDispatcher;
    private final RateLimiter rateLimiter;
    private final int urgencyThreshold;

    public IngestionService(
            IngestionRepository ingestionRepository,
            AnalysisRepository analysisRepository,
            Analyzer analyzer,
            ActionDispatcher actionDispatcher,
            RateLimiter rateLimiter,
            @Value("${triage.actions.urgency-threshold}") int urgencyThreshold) {
        this.ingestionRepository = ingestionRepository;
        this.analysisRepository = analysisRepository;
        this.analyzer = analyzer;
        this.actionDispatcher = actionDispatcher;
        this.rateLimiter = rateLimiter;
        this.urgencyThreshold = urgencyThreshold;
    }

    public IngestionOutcome ingest(String tenantId, String source, String content) {
        if (!rateLimiter.tryAcquire(tenantId)) {
            throw new RateLimitExceededException(tenantId);
        }

        Ingestion ingestion = saveReceived(tenantId, source, content);

        AnalysisResult result;
        try {
            result = analyzer.analyze(content); // external call — no open transaction
        } catch (Exception e) {
            markFailed(ingestion.getId());
            throw new AnalysisFailedException(e);
        }

        boolean actioned = result.urgencyScore() >= urgencyThreshold;
        Analysis analysis = persistResult(ingestion, result, actioned);

        if (actioned) {
            actionDispatcher.dispatch(
                    analysis.getId(),
                    new ActionPayload(
                            ingestion.getId(),
                            tenantId,
                            result.urgencyScore(),
                            result.category().name(),
                            result.summary(),
                            result.model()));
        }

        return new IngestionOutcome(
                ingestion.getId(),
                analysis.getId(),
                result.urgencyScore(),
                result.category(),
                result.summary(),
                result.fromCache(),
                actioned);
    }

    private Ingestion saveReceived(String tenantId, String source, String content) {
        String hash = Hashing.sha256(content);
        return ingestionRepository.save(Ingestion.create(tenantId, source, content, hash));
    }

    private Analysis persistResult(Ingestion ingestion, AnalysisResult result, boolean actioned) {
        Analysis analysis = analysisRepository.save(Analysis.of(
                ingestion,
                result.urgencyScore(),
                result.category().name(),
                result.summary(),
                result.model(),
                result.fromCache(),
                result.latencyMs()));

        ingestion.setStatus(actioned ? IngestionStatus.ACTIONED : IngestionStatus.ANALYZED);
        ingestionRepository.save(ingestion);
        return analysis;
    }

    private void markFailed(UUID ingestionId) {
        ingestionRepository.findById(ingestionId).ifPresent(i -> {
            i.setStatus(IngestionStatus.FAILED);
            ingestionRepository.save(i);
        });
    }
}
