package com.triage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.triage.ai.AnalysisResult;
import com.triage.ai.Analyzer;
import com.triage.channel.InboundMessage;
import com.triage.domain.Category;
import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import com.triage.domain.PriorityLabel;
import com.triage.domain.Ticket;
import com.triage.privacy.Redaction;
import com.triage.privacy.Redactor;
import com.triage.ratelimit.RateLimiter;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TriageServiceTest {

    @Mock
    private TriageWorkflow workflow;

    @Mock
    private Analyzer analyzer;

    @Mock
    private RateLimiter rateLimiter;

    private TriageService service;
    private final Redactor redactor = new Redactor();

    private static final InboundMessage MESSAGE = new InboundMessage(
            "acme", Channel.EMAIL, "msg-1", "sam@acme.example", CustomerPlan.PREMIUM,
            "Payments failing", "Our customers cannot pay, call me on +44 7700 900123",
            Instant.now(), "email");

    private static TriageOutcome outcome(boolean duplicate) {
        return new TriageOutcome(
                UUID.randomUUID(), UUID.randomUUID(), 9, 10, PriorityLabel.P1, "rules",
                Category.BUG_REPORT, "summary", "reason", null, false, Instant.now(),
                "agent@x.example", false, true, false, 1, duplicate);
    }

    @BeforeEach
    void setUp() {
        service = new TriageService(workflow, analyzer, redactor, rateLimiter);
        when(rateLimiter.tryAcquire(anyString())).thenReturn(true);
        when(workflow.findDuplicate(any())).thenReturn(Optional.empty());
        when(workflow.saveReceived(any(), any())).thenReturn(new Ticket());
        when(workflow.complete(any(), any(), any(), any(), anyBoolean())).thenReturn(outcome(false));
    }

    @Test
    @DisplayName("a message over the rate limit is rejected before any work is done")
    void rateLimited() {
        when(rateLimiter.tryAcquire("acme")).thenReturn(false);

        assertThatThrownBy(() -> service.triage(MESSAGE))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("acme");

        verify(workflow, never()).saveReceived(any(), any());
        verify(analyzer, never()).analyze(anyString());
    }

    @Test
    @DisplayName("a redelivered message is recognised and never analysed twice")
    void duplicateShortCircuits() {
        when(workflow.findDuplicate(any())).thenReturn(Optional.of(outcome(false)));

        TriageOutcome result = service.triage(MESSAGE);

        assertThat(result.duplicate()).isTrue();
        verify(analyzer, never()).analyze(anyString());
        verify(workflow, never()).saveReceived(any(), any());
    }

    @Test
    @DisplayName("personal data is masked before the text ever reaches the model")
    void redactsBeforeAnalysis() {
        when(analyzer.analyze(anyString())).thenReturn(
                new AnalysisResult(9, Category.BUG_REPORT, "s", "r", "m", false, 5));

        service.triage(MESSAGE);

        ArgumentCaptor<String> sentToModel = ArgumentCaptor.forClass(String.class);
        verify(analyzer).analyze(sentToModel.capture());
        assertThat(sentToModel.getValue()).doesNotContain("+44 7700 900123");
        assertThat(sentToModel.getValue()).contains("[PHONE_REDACTED]");
    }

    @Test
    @DisplayName("the redacted text is what gets stored, not the original")
    void storesRedactedText() {
        when(analyzer.analyze(anyString())).thenReturn(
                new AnalysisResult(9, Category.BUG_REPORT, "s", "r", "m", false, 5));

        service.triage(MESSAGE);

        ArgumentCaptor<Redaction> stored = ArgumentCaptor.forClass(Redaction.class);
        verify(workflow).saveReceived(any(), stored.capture());
        assertThat(stored.getValue().text()).doesNotContain("+44 7700 900123");
        assertThat(stored.getValue().maskedCount()).isPositive();
    }

    @Test
    @DisplayName("a model outage still produces a ticket, flagged for a human")
    void modelFailureDoesNotDropTheMessage() {
        when(analyzer.analyze(anyString())).thenThrow(new RuntimeException("connect timed out"));

        service.triage(MESSAGE);

        ArgumentCaptor<AnalysisResult> used = ArgumentCaptor.forClass(AnalysisResult.class);
        verify(workflow).complete(any(), any(), any(), used.capture(), eq(true));
        assertThat(used.getValue().urgencyScore()).isEqualTo(5);
        assertThat(used.getValue().reason()).contains("connect timed out");
    }

    @Test
    @DisplayName("a message with no external id is never treated as a duplicate")
    void noExternalIdMeansNoDedupe() {
        service.triage(InboundMessage.api("acme", "test", "hello"));

        verify(workflow).saveReceived(any(), any());
    }
}
