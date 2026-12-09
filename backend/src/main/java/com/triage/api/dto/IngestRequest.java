package com.erdem.triage.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** JSON ingestion body. The raw payload may itself be free text or stringified JSON. */
public record IngestRequest(
        @NotBlank @Size(max = 20_000) String content,
        @Size(max = 64) String source) {}
