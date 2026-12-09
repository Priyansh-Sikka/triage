package com.triage.api;

import com.triage.api.dto.MetricsResponse;
import com.triage.service.MetricsService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Metrics", description = "Dashboard aggregates, scoped to the tenant")
public class MetricsController {

    private final MetricsService metricsService;

    public MetricsController(MetricsService metricsService) {
        this.metricsService = metricsService;
    }

    @GetMapping("/metrics")
    public MetricsResponse metrics(
            @RequestHeader(name = "X-Tenant-Id", defaultValue = "default") String tenantId) {
        return metricsService.snapshot(tenantId);
    }
}
