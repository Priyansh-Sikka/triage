package com.triage.incident;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The evidence behind the configured similarity threshold.
 *
 * <p>A threshold picked by intuition is a threshold nobody can defend. These
 * are the real messages from the demo scenario, scored against the combined
 * fingerprint of one payment outage. The point is the <em>gap</em>: genuine
 * reports of the outage land an order of magnitude above anything unrelated
 * that arrived in the same window, so the threshold has somewhere safe to sit.
 *
 * <p>If a change to tokenising or scoring ever narrows that gap, this fails
 * before the grouping quietly starts swallowing unrelated tickets.
 */
class IncidentSeparationTest {

    /** Must match triage.incident.similarity-threshold in application.yml. */
    private static final double CONFIGURED_THRESHOLD = 0.30;

    private final TokenCosineSimilarity sim = new TokenCosineSimilarity();

    private static final List<String> OUTAGE_REPORTS = List.of(
            "Our customers cannot complete checkout. Every payment attempt has failed "
                    + "for the last 20 minutes. This is costing us money right now.",
            "Payment failing on checkout!! none of our orders are going through",
            "We can't take any payments since about 2pm. Customers are calling us. Is there an outage?",
            "Bot could not resolve: customer says checkout broken, card declined repeatedly, "
                    + "payment failing for all their buyers",
            "Transcript: Hi, yes, we have a problem, the checkout is broken. Payments are "
                    + "failing for every customer. We need this fixed urgently.",
            "checkout broken, payment failed 5 times");

    private static final List<String> UNRELATED = List.of(
            "Hi! Loving the product. Could you send over your enterprise pricing tiers? No rush at all.",
            "Dear Sir/Madam, we offer guaranteed SEO backlinks. Reply STOP to opt out.",
            "Bot could not resolve: how do I export my invoices to CSV?",
            "We've been patient about the reporting delays but we're now evaluating your competitor.",
            "The date picker is one pixel off on Safari. Not urgent, just noting it.",
            "Transcript: Hello, I wanted to say the new dashboard is excellent. That is all, thank you.");

    private List<String> signature() {
        StringBuilder combined = new StringBuilder();
        for (String report : OUTAGE_REPORTS) {
            combined.append(' ').append(String.join(" ", sim.tokenize(report)));
        }
        return sim.tokenize(combined.toString());
    }

    @Test
    @DisplayName("every genuine report of the outage clears the threshold")
    void outageReportsAreRecognised() {
        List<String> signature = signature();

        for (String report : OUTAGE_REPORTS) {
            double score = sim.similarity(signature, sim.tokenize(report));
            assertThat(score)
                    .as("report should match the incident: %s", report)
                    .isGreaterThan(CONFIGURED_THRESHOLD);
        }
    }

    @Test
    @DisplayName("nothing unrelated comes close, even arriving in the same window")
    void unrelatedTrafficStaysOut() {
        List<String> signature = signature();

        for (String message : UNRELATED) {
            double score = sim.similarity(signature, sim.tokenize(message));
            assertThat(score)
                    .as("should not look like the incident: %s", message)
                    .isLessThan(CONFIGURED_THRESHOLD / 2);
        }
    }

    @Test
    @DisplayName("the threshold sits in a wide gap, not on the edge of one")
    void thresholdHasHeadroom() {
        List<String> signature = signature();

        double quietestReport = OUTAGE_REPORTS.stream()
                .mapToDouble(r -> sim.similarity(signature, sim.tokenize(r)))
                .min().orElseThrow();
        double loudestNoise = UNRELATED.stream()
                .mapToDouble(m -> sim.similarity(signature, sim.tokenize(m)))
                .max().orElseThrow();

        assertThat(loudestNoise).isLessThan(CONFIGURED_THRESHOLD);
        assertThat(quietestReport).isGreaterThan(CONFIGURED_THRESHOLD);
        // Signal should be several times the noise floor, not a hair above it.
        assertThat(quietestReport / Math.max(loudestNoise, 0.001)).isGreaterThan(4.0);
    }
}
