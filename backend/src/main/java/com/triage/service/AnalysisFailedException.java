package com.erdem.triage.service;

public class AnalysisFailedException extends RuntimeException {

    public AnalysisFailedException(Throwable cause) {
        super("AI analysis failed: " + cause.getMessage(), cause);
    }
}
