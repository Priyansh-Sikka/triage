package com.erdem.triage.domain;

/** Lifecycle of a single ingested item as it moves through the pipeline. */
public enum IngestionStatus {
    RECEIVED,
    ANALYZED,
    ACTIONED,
    FAILED
}
