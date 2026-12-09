package com.triage.triage;

import static org.assertj.core.api.Assertions.assertThat;

import com.triage.ai.AnalysisResult;
import com.triage.domain.Category;
import com.triage.domain.CustomerPlan;
import com.triage.domain.PriorityLabel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PriorityPolicyTest {

    private final PriorityPolicy policy = new PriorityPolicy();

    private static AnalysisResult ai(int score, Category category) {
        return new AnalysisResult(score, category, "summary", "because", "test-model", false, 10);
    }

    @Test
    @DisplayName("passes the model's score through when no rule applies")
    void passesThrough() {
        PriorityDecision decision = policy.decide(
                ai(6, Category.SUPPORT_REQUEST),
                PriorityContext.of(CustomerPlan.STANDARD, "the date picker is misaligned"));

        assertThat(decision.priority()).isEqualTo(6);
        assertThat(decision.label()).isEqualTo(PriorityLabel.P3);
        assertThat(decision.needsReview()).isFalse();
    }

    @ParameterizedTest
    @DisplayName("plan tier raises priority")
    @CsvSource({"FREE,5", "STANDARD,5", "PREMIUM,6", "ENTERPRISE,7"})
    void planBoost(CustomerPlan plan, int expected) {
        PriorityDecision decision = policy.decide(
                ai(5, Category.SUPPORT_REQUEST),
                PriorityContext.of(plan, "the reports page is slow"));

        assertThat(decision.priority()).isEqualTo(expected);
    }

    @Test
    @DisplayName("money and security terms impose a floor, whatever the model said")
    void sensitiveFloor() {
        PriorityDecision decision = policy.decide(
                ai(3, Category.BILLING),
                PriorityContext.of(CustomerPlan.FREE, "I think there is a billing error on my refund"));

        assertThat(decision.priority()).isGreaterThanOrEqualTo(8);
        assertThat(decision.label()).isEqualTo(PriorityLabel.P2);
        assertThat(decision.reason()).contains("floor");
    }

    @Test
    @DisplayName("a calm churn threat outranks the model's low score")
    void churnFloor() {
        PriorityDecision decision = policy.decide(
                ai(2, Category.FEEDBACK),
                PriorityContext.of(CustomerPlan.STANDARD,
                        "We are evaluating your competitor and will decide this month."));

        assertThat(decision.priority()).isGreaterThanOrEqualTo(7);
    }

    @Test
    @DisplayName("a floor never lowers a score that is already higher")
    void floorDoesNotLower() {
        PriorityDecision decision = policy.decide(
                ai(10, Category.BUG_REPORT),
                PriorityContext.of(CustomerPlan.STANDARD, "payment outage, total data leak"));

        assertThat(decision.priority()).isEqualTo(10);
    }

    @Test
    @DisplayName("belonging to an incident forces P1")
    void incidentForcesP1() {
        PriorityDecision decision = policy.decide(
                ai(4, Category.BUG_REPORT),
                PriorityContext.of(CustomerPlan.FREE, "checkout seems broken")
                        .withIncident(true));

        assertThat(decision.priority()).isEqualTo(10);
        assertThat(decision.label()).isEqualTo(PriorityLabel.P1);
    }

    @Test
    @DisplayName("spam is capped however loudly it is written")
    void spamCapped() {
        PriorityDecision decision = policy.decide(
                ai(9, Category.SPAM),
                PriorityContext.of(CustomerPlan.ENTERPRISE, "URGENT!!! ACT NOW!!!"));

        assertThat(decision.priority()).isLessThanOrEqualTo(2);
        assertThat(decision.label()).isEqualTo(PriorityLabel.P4);
    }

    @Test
    @DisplayName("a failed model call parks the ticket mid-scale and flags it")
    void failureFallback() {
        PriorityDecision decision = policy.decide(
                AnalysisResult.unavailable("none", "timeout"),
                PriorityContext.of(CustomerPlan.ENTERPRISE, "anything").failed());

        assertThat(decision.priority()).isEqualTo(5);
        assertThat(decision.needsReview()).isTrue();
        assertThat(decision.reason()).contains("unavailable");
    }

    @Test
    @DisplayName("a model outage does not hide an incident — membership still forces P1")
    void failureInsideAnIncidentStillEscalates() {
        PriorityDecision decision = policy.decide(
                AnalysisResult.unavailable("none", "timeout"),
                PriorityContext.of(CustomerPlan.FREE, "checkout broken")
                        .withIncident(true)
                        .failed());

        assertThat(decision.priority()).isEqualTo(10);
        assertThat(decision.label()).isEqualTo(PriorityLabel.P1);
        assertThat(decision.needsReview()).isTrue();
    }

    @Test
    @DisplayName("the enterprise bump cannot push a score past 10")
    void clampsAtTen() {
        PriorityDecision decision = policy.decide(
                ai(10, Category.BUG_REPORT),
                PriorityContext.of(CustomerPlan.ENTERPRISE, "total outage"));

        assertThat(decision.priority()).isEqualTo(10);
    }

    @Test
    @DisplayName("every decision explains itself")
    void explainsItself() {
        PriorityDecision decision = policy.decide(
                ai(5, Category.BILLING),
                PriorityContext.of(CustomerPlan.PREMIUM, "double charged, need a refund"));

        assertThat(decision.appliedRules()).isNotEmpty();
        assertThat(decision.reason()).contains("AI scored urgency 5/10");
        assertThat(decision.aiScore()).isEqualTo(5);
    }

    @ParameterizedTest
    @DisplayName("priority maps onto the right band")
    @CsvSource({"10,P1", "9,P1", "8,P2", "7,P2", "6,P3", "4,P3", "3,P4", "1,P4"})
    void bands(int priority, PriorityLabel expected) {
        assertThat(PriorityLabel.of(priority)).isEqualTo(expected);
    }
}
