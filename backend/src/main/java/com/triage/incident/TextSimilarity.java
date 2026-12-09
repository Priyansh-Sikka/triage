package com.triage.incident;

import java.util.List;

/**
 * Port: how alike are two messages? Implemented here with term-frequency
 * cosine over normalised tokens, which costs nothing and needs no network
 * call. Swapping in sentence embeddings later means one new class and no
 * change to {@link IncidentDetector} — the reason this is an interface and
 * not a static helper.
 */
public interface TextSimilarity {

    /** Reduce raw text to its comparable terms. */
    List<String> tokenize(String text);

    /** @return similarity in [0,1]; 1 means identical term profiles. */
    double similarity(List<String> left, List<String> right);
}
