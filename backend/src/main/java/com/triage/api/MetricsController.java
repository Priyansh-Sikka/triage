package com.erdem.triage.api;

import com.erdem.triage.api.dto.MetricsResponse;
import com.erdem.triage.api.dto.RecentItemView;
import com.erdem.triage.repository.IngestionRepository;
import com.erdem.triage.service.MetricsService;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read side for the dashboard: aggregate metrics and the recent item feed. */
@RestController
@RequestMapping("/api/v1")
public class MetricsController {

    private final MetricsService metricsService;
    private final IngestionRepository ingestionRepository;

    public MetricsController(MetricsService metricsService, IngestionRepository ingestionRepository) {
        this.metricsService = metricsService;
        this.ingestionRepository = ingestionRepository;
    }

    @GetMapping("/metrics")
    public MetricsResponse metrics() {
        return metricsService.snapshot();
    }

    @GetMapping("/ingestions")
    public List<RecentItemView> recent(
            @RequestHeader(name = "X-Tenant-Id", defaultValue = "default") String tenantId,
            @RequestParam(defaultValue = "50") int limit) {
        int capped = Math.min(Math.max(limit, 1), 200);
        return ingestionRepository.findRecent(tenantId, PageRequest.of(0, capped)).stream()
                .map(RecentItemView::from)
                .toList();
    }
}
