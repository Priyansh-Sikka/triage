package com.triage.triage;

import com.triage.ai.AnalysisResult;
import com.triage.domain.Category;
import com.triage.domain.PriorityLabel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Turns the model's urgency score into the priority the business actually acts
 * on.
 *
 * <p>The model does not get the last word, for three reasons. Some facts it
 * cannot know — whether this customer pays for an enterprise plan, whether
 * forty other people just reported the same thing. Some decisions must be
 * guaranteed rather than probable: anything touching money or security gets a
 * floor, whatever the model thought. And when the model is unreachable the
 * system still has to produce a defensible number.
 *
 * <p>Every rule records the line it contributed, so the resulting priority can
 * be explained in one sentence rather than defended as "the AI said so".
 */
@Component
public class PriorityPolicy {

    /** Money and security: never allowed to sit below P2, whatever the model said. */
    private static final int SENSITIVE_FLOOR = 8;
    private static final Set<String> SENSITIVE_TERMS = Set.of(
            "payment", "payments", "refund", "refunded", "chargeback", "billing error",
            "double charged", "overcharged", "invoice wrong",
            "security", "breach", "breached", "hacked", "phishing", "fraud",
            "data leak", "leaked", "unauthorised access", "unauthorized access",
            "gdpr", "dpdp", "credentials", "password reset not working");

    /** A calm churn or legal threat outranks a furious complaint about a typo. */
    private static final int ESCALATION_FLOOR = 7;
    private static final Set<String> ESCALATION_TERMS = Set.of(
            "cancel our contract", "cancelling", "canceling", "terminate the contract",
            "switch to", "moving to your competitor", "competitor", "churn",
            "legal", "lawyer", "solicitor", "sue", "escalate to your ceo",
            "unacceptable service", "refund the whole");

    /** Spam never pages anyone, however loudly it is written. */
    private static final int SPAM_CEILING = 2;

    /** Model unreachable: a defensible middle, flagged for a human. */
    private static final int FALLBACK_PRIORITY = 5;

    public PriorityDecision decide(AnalysisResult analysis, PriorityContext context) {
        List<String> rules = new ArrayList<>();

        if (context.analysisFailed()) {
            // Incident membership is evidence the model is not needed for:
            // several people independently reported the same thing. A provider
            // outage is precisely when real incidents go unnoticed, so this
            // must not fall through to the mid-scale default.
            if (context.partOfIncident()) {
                rules.add("AI unavailable, but part of an active incident — raised to P1");
                return new PriorityDecision(10, PriorityLabel.P1, analysis.urgencyScore(), rules, true);
            }
            rules.add("AI analysis unavailable — parked at P3 for human review");
            return new PriorityDecision(
                    FALLBACK_PRIORITY, PriorityLabel.of(FALLBACK_PRIORITY),
                    analysis.urgencyScore(), rules, true);
        }

        int priority = analysis.urgencyScore();
        rules.add("AI scored urgency " + priority + "/10");

        int boost = context.plan().priorityBoost();
        if (boost > 0) {
            priority += boost;
            rules.add(context.plan() + " plan +" + boost);
        }

        String haystack = context.text() == null ? "" : context.text().toLowerCase(Locale.ROOT);

        String sensitive = firstMatch(haystack, SENSITIVE_TERMS);
        if (sensitive != null && priority < SENSITIVE_FLOOR) {
            priority = SENSITIVE_FLOOR;
            rules.add("mentions \"" + sensitive + "\" — money/security floor " + SENSITIVE_FLOOR);
        }

        String escalation = firstMatch(haystack, ESCALATION_TERMS);
        if (escalation != null && priority < ESCALATION_FLOOR) {
            priority = ESCALATION_FLOOR;
            rules.add("churn or legal signal \"" + escalation + "\" — floor " + ESCALATION_FLOOR);
        }

        if (context.partOfIncident()) {
            priority = 10;
            rules.add("part of an active incident — raised to P1");
        }

        if (analysis.category() == Category.SPAM && !context.partOfIncident()) {
            priority = Math.min(priority, SPAM_CEILING);
            rules.add("classified as spam — capped at " + SPAM_CEILING);
        }

        priority = Math.max(1, Math.min(10, priority));
        return new PriorityDecision(
                priority, PriorityLabel.of(priority), analysis.urgencyScore(), rules, false);
    }

    private static String firstMatch(String haystack, Set<String> terms) {
        for (String term : terms) {
            if (haystack.contains(term)) {
                return term;
            }
        }
        return null;
    }
}
