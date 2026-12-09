package com.erdem.triage.ai;

/**
 * Port: turn raw text into a structured {@link AnalysisResult}. The application
 * layer depends on this abstraction, not on any specific LLM provider.
 */
public interface Analyzer {

    AnalysisResult analyze(String content);
}
