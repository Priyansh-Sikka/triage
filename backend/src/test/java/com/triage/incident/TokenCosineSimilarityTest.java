package com.triage.incident;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TokenCosineSimilarityTest {

    private final TokenCosineSimilarity similarity = new TokenCosineSimilarity();

    private double score(String a, String b) {
        return similarity.similarity(similarity.tokenize(a), similarity.tokenize(b));
    }

    @Test
    @DisplayName("the three ways people report one outage all look alike")
    void outageWordingsMatch() {
        double a = score("Payments are failing for all our customers",
                "payment failed, cannot pay at checkout");
        double b = score("Payments are failing for all our customers",
                "Our customers cannot complete payment - payment failing");

        assertThat(a).isGreaterThan(0.3);
        assertThat(b).isGreaterThan(0.3);
    }

    @Test
    @DisplayName("unrelated messages do not look alike")
    void unrelatedDoNotMatch() {
        double score = score("Payments are failing for all our customers",
                "Could you send me your enterprise pricing tiers?");

        assertThat(score).isLessThan(0.2);
    }

    @Test
    @DisplayName("inflections collapse together")
    void stemming() {
        assertThat(similarity.tokenize("failing failed fails"))
                .allMatch(token -> token.startsWith("fail"));
    }

    @Test
    @DisplayName("stop words and pleasantries are dropped")
    void stopWords() {
        assertThat(similarity.tokenize("Hello team, please could you have a look"))
                .doesNotContain("hello", "please", "team", "could");
    }

    @Test
    @DisplayName("redaction tags do not make two messages look related")
    void redactionTagsIgnored() {
        double score = score("Contact me at [EMAIL_REDACTED] about pricing",
                "Call [PHONE_REDACTED] about the outage");

        assertThat(score).isLessThan(0.3);
    }

    @Test
    @DisplayName("identical text scores 1, empty text scores 0")
    void edges() {
        assertThat(score("checkout is broken", "checkout is broken")).isEqualTo(1.0);
        assertThat(score("", "anything")).isZero();
        assertThat(similarity.tokenize(null)).isEmpty();
    }
}
