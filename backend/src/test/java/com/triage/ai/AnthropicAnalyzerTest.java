package com.triage.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triage.domain.Category;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnthropicAnalyzerTest {

    @Mock
    private ChatClient.Builder builder;

    @Mock
    private ChatClient chatClient;

    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;

    @Mock
    private ChatClient.CallResponseSpec callSpec;

    private CacheManager cacheManager;
    private AnthropicAnalyzer analyzer;

    private final AiAnalysis modelAnswer =
            new AiAnalysis(9, Category.BUG_REPORT, "Checkout outage", "payments blocked");

    @BeforeEach
    void setUp() {
        cacheManager = new ConcurrentMapCacheManager(AnthropicAnalyzer.CACHE_NAME);
        when(builder.build()).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callSpec);
        when(callSpec.entity(any(Class.class))).thenReturn(modelAnswer);
        analyzer = new AnthropicAnalyzer(builder, cacheManager, "test-model");
    }

    @Test
    @DisplayName("a first call reaches the model and reports it was not cached")
    void callsTheModel() {
        AnalysisResult result = analyzer.analyze("Checkout is down");

        assertThat(result.urgencyScore()).isEqualTo(9);
        assertThat(result.category()).isEqualTo(Category.BUG_REPORT);
        assertThat(result.reason()).isEqualTo("payments blocked");
        assertThat(result.fromCache()).isFalse();
        assertThat(result.model()).isEqualTo("test-model");
        verify(chatClient, times(1)).prompt();
    }

    @Test
    @DisplayName("an identical message is answered from cache without paying twice")
    void secondCallIsCached() {
        analyzer.analyze("Checkout is down");
        AnalysisResult second = analyzer.analyze("Checkout is down");

        assertThat(second.fromCache()).isTrue();
        assertThat(second.latencyMs()).isZero();
        verify(chatClient, times(1)).prompt();
    }

    @Test
    @DisplayName("a different message is not served from another message's cache entry")
    void differentInputMissesCache() {
        analyzer.analyze("Checkout is down");
        AnalysisResult other = analyzer.analyze("How much is the pro plan?");

        assertThat(other.fromCache()).isFalse();
        verify(chatClient, times(2)).prompt();
    }

    @Test
    @DisplayName("the cache key includes the model, so switching models re-analyses")
    void cacheKeyIncludesModel() {
        analyzer.analyze("Checkout is down");

        AnthropicAnalyzer otherModel = new AnthropicAnalyzer(builder, cacheManager, "other-model");
        AnalysisResult result = otherModel.analyze("Checkout is down");

        assertThat(result.fromCache()).isFalse();
    }

    @Test
    @DisplayName("an out-of-range score from the model is clamped to 1-10")
    void clampsScore() {
        when(callSpec.entity(any(Class.class)))
                .thenReturn(new AiAnalysis(47, Category.OTHER, "s", "r"));

        assertThat(analyzer.analyze("weird").urgencyScore()).isEqualTo(10);

        when(callSpec.entity(any(Class.class)))
                .thenReturn(new AiAnalysis(-3, Category.OTHER, "s", "r"));

        assertThat(analyzer.analyze("weird too").urgencyScore()).isEqualTo(1);
    }

    @Test
    @DisplayName("a null category from the model becomes OTHER rather than an NPE")
    void nullCategoryFallsBack() {
        when(callSpec.entity(any(Class.class)))
                .thenReturn(new AiAnalysis(5, null, null, null));

        AnalysisResult result = analyzer.analyze("ambiguous");

        assertThat(result.category()).isEqualTo(Category.OTHER);
        assertThat(result.summary()).isEmpty();
    }

    @Test
    @DisplayName("works when no cache is configured at all")
    void toleratesMissingCache() {
        CacheManager empty = new CacheManager() {
            @Override
            public Cache getCache(String name) {
                return null;
            }

            @Override
            public java.util.Collection<String> getCacheNames() {
                return java.util.List.of();
            }
        };
        AnthropicAnalyzer noCache = new AnthropicAnalyzer(builder, empty, "test-model");

        assertThat(noCache.analyze("anything").fromCache()).isFalse();
    }

    @Test
    @DisplayName("the fallback result is mid-priority and explains itself")
    void unavailableFallback() {
        AnalysisResult fallback = AnalysisResult.unavailable("m", "connect timed out");

        assertThat(fallback.urgencyScore()).isEqualTo(5);
        assertThat(fallback.category()).isEqualTo(Category.OTHER);
        assertThat(fallback.reason()).contains("connect timed out");
    }
}
