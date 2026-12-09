package com.triage.ai;

import com.triage.domain.Category;
import com.triage.support.Hashing;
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

    public static final String CACHE_NAME = "llm-analysis";

    /**
     * The scoring rubric is spelled out rather than left to the model's taste,
     * because the same message must score the same way today and next month.
     * Tone is explicitly excluded: a calm "we are moving to your competitor"
     * outranks an furious complaint about a typo.
     */
    private static final String SYSTEM_PROMPT =
            """
            You triage inbound customer messages for a B2B software company.
            You receive one message — it may be an e-mail, a WhatsApp message, a
            chatbot handoff, or a phone-call transcript — and you classify it.

            Score urgency by business impact and time-sensitivity, never by tone.
            An angry message about a cosmetic bug is not urgent. A calm message
            saying payments are failing is.

              9-10  Many customers blocked or money is being lost right now:
                    outage, payments failing, data loss, security incident.
              7-8   One customer blocked with no workaround, or a hard deadline
                    today, or an explicit threat to churn or escalate legally.
              4-6   Something is broken but a workaround exists, or a question
                    that needs a real answer but not today.
              1-3   General questions, feature requests, praise, sales enquiries,
                    newsletters, automated notifications, spam.

            Personal data has already been masked as [EMAIL_REDACTED],
            [PHONE_REDACTED] and similar. Treat those tags as ordinary
            placeholders; their presence says nothing about urgency.

            Never invent facts that are not in the message. If the message is
            too vague to judge, score it in the 4-6 band and say so in the
            reason. Return only the requested structured fields.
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
        String reason = analysis.reason() != null ? analysis.reason() : "";
        return new AnalysisResult(score, category, summary, reason, model, fromCache, latencyMs);
    }

    private static int clamp(int score) {
        return Math.max(1, Math.min(10, score));
    }
}
