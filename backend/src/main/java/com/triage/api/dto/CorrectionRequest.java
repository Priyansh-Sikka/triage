package com.triage.api.dto;

import com.triage.domain.Category;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * An agent's verdict on a ticket. This is the only source of ground truth in
 * the system — without it "AI accuracy" would be a number nobody measured.
 */
public record CorrectionRequest(
        Category category,
        @Min(1) @Max(10) Integer priority,
        @Size(max = 128) String reviewedBy) {}
