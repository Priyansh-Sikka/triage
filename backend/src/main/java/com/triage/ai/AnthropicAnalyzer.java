package com.erdem.triage.ai;

import com.erdem.triage.domain.Category;
import com.erdem.triage.support.Hashing;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

/**
 * Drives the model (via Spring AI) to produce a structured analysis, with a
 * Redis-backed cache so identical inputs are never analysed — or paid for —
 * twice. The cache is consulted explicitly (rather than via {@code @Cacheable})
 * so a hit can be reported back as {@code fromCache} and timed accurately.
 */
@Service
public class AnthropicAnalyzer implements Analyzer {

    static final String CACHE_NAME = "llm-analysis";

    private static final String SYSTEM_PROMPT =
            """
            You are a triage agent for a B2B pipeline. You receive a single raw
            customer item (free text or JSON) and classify it. Be decisive and
            consistent. Judge urgency by real business impact and time-sensitivity,
            not by tone. Never invent facts that are not in the input. Return only
            the requested structured fields.
            """;

    private final ChatClient chatClient;
    private final CacheManager cacheManager;
    private final String model;

    public AnthropicAnalyzer(
            ChatClient.Builder chatClientBuilder,
            CacheManager cacheManager,
            @Value("${spring.ai.anthropic.chat.options.model}") String model) {
        this.chatClient = chatClientBuilder.build();
        this.cacheManager = cacheManager;
        this.model = model;
    }

    @Override
    public AnalysisResult analyze(String content) {
        String key = Hashing.sha256(model + ":" + content);
        Cache cache = cacheManager.getCache(CACHE_NAME);

        if (cache != null) {
            AiAnalysis cached = cache.get(key, AiAnalysis.class);
            if (cached != null) {
                return toResult(cached, true, 0);
            }
        }

        long startedAt = System.nanoTime();
        AiAnalysis fresh = chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(content)
                .call()
                .entity(AiAnalysis.class);
        int latencyMs = (int) ((System.nanoTime() - startedAt) / 1_000_000);

        if (cache != null && fresh != null) {
            cache.put(key, fresh);
        }
        return toResult(fresh, false, latencyMs);
    }

    private AnalysisResult toResult(AiAnalysis analysis, boolean fromCache, int latencyMs) {
        int score = clamp(analysis.urgencyScore());
        Category category = analysis.category() != null ? analysis.category() : Category.OTHER;
        String summary = analysis.summary() != null ? analysis.summary() : "";
        return new AnalysisResult(score, category, summary, model, fromCache, latencyMs);
    }

    private static int clamp(int score) {
        return Math.max(1, Math.min(10, score));
    }
}
