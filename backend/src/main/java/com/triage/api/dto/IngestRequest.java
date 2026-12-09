package com.triage.api.dto;

import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Generic ingestion body. Channel-specific shapes are mapped by their adapters. */
public record IngestRequest(
        @NotBlank @Size(max = 20_000) String content,
        @Size(max = 64) String source,
        Channel channel,
        @Size(max = 255) String externalId,
        @Size(max = 128) String customerId,
        CustomerPlan plan,
        @Size(max = 255) String subject) {}
