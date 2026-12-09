package com.triage.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.triage.ai.AnalysisResult;
import com.triage.ai.Analyzer;
import com.triage.domain.Category;
import com.triage.domain.CustomerPlan;
import com.triage.triage.PriorityContext;
import com.triage.triage.PriorityDecision;
import com.triage.triage.PriorityPolicy;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Measures how often the system agrees with a human on 50 labelled messages.
 *
 * <p>This is the project's only "dataset", and it is a <em>test</em> set, not a
 * training set — nothing here is learned from. Each message was labelled by
 * hand with the priority a support lead would give it; the test reports how
 * close the pipeline gets.
 *
 * <p>It is skipped unless {@code ANTHROPIC_API_KEY} is set, which is why CI
 * stays green without a paid key. Run it deliberately:
 *
 * <pre>
 *   ANTHROPIC_API_KEY=sk-ant-... mvn test -Dtest=GoldenSetEvaluationTest -Deval=true
 * </pre>
 *
 * <p>The thresholds are deliberately modest. Priority is a judgement call even
 * between two humans, so agreement within one point is the bar, and a test that
 * demanded exact agreement would be measuring noise.
 */
@Tag("eval")
// Gated at the class level, not inside the method: a @SpringBootTest builds the
// whole context (database included) before any assumption in a test body runs,
// so an in-body skip would still fail a machine without Postgres.
@EnabledIfEnvironmentVariable(named = "ANTHROPIC_API_KEY", matches = ".+")
@EnabledIfSystemProperty(named = "eval", matches = "true")
@SpringBootTest
class GoldenSetEvaluationTest {

    public record Labelled(String text, Category category, int priority) {}

    @Autowired(required = false)
    private Analyzer analyzer;

    private final PriorityPolicy policy = new PriorityPolicy();

    private static List<Labelled> goldenSet() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream in = GoldenSetEvaluationTest.class
                .getClassLoader()
                .getResourceAsStream("golden-set.json")) {
            return List.of(mapper.readValue(in, Labelled[].class));
        }
    }

    @Test
    @DisplayName("agrees with a human on category and priority across the labelled set")
    void measureAccuracy() throws Exception {
        assertThat(analyzer).isNotNull();

        List<Labelled> cases = goldenSet();
        int categoryHits = 0;
        int priorityHits = 0;
        int bandHits = 0;

        for (Labelled example : cases) {
            AnalysisResult result = analyzer.analyze(example.text());
            PriorityDecision decision = policy.decide(
                    result, PriorityContext.of(CustomerPlan.STANDARD, example.text()));

            if (result.category() == example.category()) {
                categoryHits++;
            }
            if (Math.abs(decision.priority() - example.priority()) <= 1) {
                priorityHits++;
            }
            if (urgent(decision.priority()) == urgent(example.priority())) {
                bandHits++;
            }
        }

        double categoryAccuracy = categoryHits / (double) cases.size();
        double priorityAccuracy = priorityHits / (double) cases.size();
        double bandAccuracy = bandHits / (double) cases.size();

        System.out.printf(
                "%nGolden set (%d messages)%n  category   %.0f%%%n  priority ±1 %.0f%%%n  urgent/not  %.0f%%%n",
                cases.size(), categoryAccuracy * 100, priorityAccuracy * 100, bandAccuracy * 100);

        assertThat(categoryAccuracy).isGreaterThan(0.70);
        assertThat(priorityAccuracy).isGreaterThan(0.60);
        // The decision that actually matters: does a human get paged or not?
        assertThat(bandAccuracy).isGreaterThan(0.80);
    }

    private static boolean urgent(int priority) {
        return priority >= 8;
    }
}
