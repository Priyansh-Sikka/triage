package com.triage.ai;

import com.triage.domain.Category;

/**
 * The outcome of analysing one message: the model's structured judgement plus
 * the metadata the pipeline records (which model ran, whether the answer came
 * from cache, how long the call took).
 */
public record AnalysisResult(
        int urgencyScore,
        Category category,
        String summary,
        String reason,
        String model,
        boolean fromCache,
        int latencyMs) {

    /**
     * What the pipeline falls back to when the model is unreachable. Mid-scale
     * priority and flagged for a human: an outage in the AI provider must never
     * silently downgrade a real emergency, nor page on-call for every message.
     */
    public static AnalysisResult unavailable(String model, String error) {
        return new AnalysisResult(
                5,
                Category.OTHER,
                "Automatic analysis unavailable — needs human review.",
                "Model call failed: " + error,
                model,
                false,
                0);
    }
}
