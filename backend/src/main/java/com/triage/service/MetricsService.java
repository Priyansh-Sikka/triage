package com.erdem.triage.service;

import com.erdem.triage.api.dto.CategorySlice;
import com.erdem.triage.api.dto.MetricsResponse;
import com.erdem.triage.domain.ActionStatus;
import com.erdem.triage.domain.IngestionStatus;
import com.erdem.triage.repository.ActionExecutionRepository;
import com.erdem.triage.repository.AnalysisRepository;
import com.erdem.triage.repository.IngestionRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MetricsService {

    private final IngestionRepository ingestionRepository;
    private final AnalysisRepository analysisRepository;
    private final ActionExecutionRepository actionRepository;

    public MetricsService(
            IngestionRepository ingestionRepository,
            AnalysisRepository analysisRepository,
            ActionExecutionRepository actionRepository) {
        this.ingestionRepository = ingestionRepository;
        this.analysisRepository = analysisRepository;
        this.actionRepository = actionRepository;
    }

    @Transactional(readOnly = true)
    public MetricsResponse snapshot() {
        long total = ingestionRepository.count();
        long analyzedOnly = ingestionRepository.countByStatus(IngestionStatus.ANALYZED);
        long actioned = ingestionRepository.countByStatus(IngestionStatus.ACTIONED);
        long failed = ingestionRepository.countByStatus(IngestionStatus.FAILED);
        long analyzed = analyzedOnly + actioned;

        long analyses = analysisRepository.count();
        long cacheHits = analysisRepository.countByFromCacheTrue();
        double cacheHitRate = analyses == 0 ? 0 : (double) cacheHits / analyses;
        double avgUrgency = Optional.ofNullable(analysisRepository.averageUrgency()).orElse(0.0);
        double successRate = total == 0 ? 0 : (double) analyzed / total;

        long actionsOk = actionRepository.countByStatus(ActionStatus.SUCCEEDED);
        long actionsFailed = actionRepository.countByStatus(ActionStatus.FAILED);

        List<CategorySlice> categories = analysisRepository.countByCategory().stream()
                .map(c -> new CategorySlice(c.getCategory(), c.getCount()))
                .toList();

        return new MetricsResponse(
                total,
                analyzed,
                actioned,
                failed,
                cacheHits,
                round(cacheHitRate),
                round(successRate),
                round(avgUrgency),
                actionsOk,
                actionsFailed,
                categories);
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
