package com.triage.privacy;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Masks personal data out of a message <em>before</em> it is stored or sent to
 * the model.
 *
 * <p>Two reasons this runs first rather than last. Legally, India's DPDP Act
 * and the GDPR both treat shipping identifiers to a third-party processor as a
 * disclosure, so the cheapest compliance posture is never to send them.
 * Practically, the triage decision never depends on <em>whose</em> card number
 * it is — only that a card number is in play — so masking costs no accuracy.
 *
 * <p>Order matters: e-mail addresses are masked before phone numbers, or the
 * digits inside an address get eaten first and the address stops matching.
 */
@Component
public class Redactor {

    private record Rule(String label, Pattern pattern) {}

    private static final List<Rule> RULES = List.of(
            new Rule("EMAIL", Pattern.compile(
                    "[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")),
            // 13-19 digit card-like runs, optionally grouped by spaces or dashes
            new Rule("CARD", Pattern.compile(
                    "\\b(?:\\d[ \\-]?){13,19}\\b")),
            // Aadhaar: 12 digits, usually in groups of four
            new Rule("AADHAAR", Pattern.compile(
                    "\\b\\d{4}[ \\-]?\\d{4}[ \\-]?\\d{4}\\b")),
            new Rule("PHONE", Pattern.compile(
                    "(?:\\+\\d{1,3}[ \\-]?)?(?:\\(\\d{2,4}\\)[ \\-]?)?\\d{3,5}[ \\-]?\\d{3,5}\\b")),
            new Rule("IP", Pattern.compile(
                    "\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")),
            // Bearer tokens / API keys pasted into a support message
            new Rule("SECRET", Pattern.compile(
                    "\\b(?:sk|pk|ghp|xox[baprs])[-_][A-Za-z0-9\\-_]{12,}\\b")));

    /** @return the text with every recognised identifier replaced by a tag. */
    public Redaction redact(String input) {
        if (input == null || input.isBlank()) {
            return new Redaction(input == null ? "" : input, 0);
        }

        String text = input;
        int masked = 0;

        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(text);
            StringBuilder out = new StringBuilder();
            int count = 0;
            while (matcher.find()) {
                if (shouldSkip(rule, matcher.group())) {
                    matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group()));
                    continue;
                }
                matcher.appendReplacement(out, "[" + rule.label() + "_REDACTED]");
                count++;
            }
            matcher.appendTail(out);
            text = out.toString();
            masked += count;
        }
        return new Redaction(text, masked);
    }

    /**
     * Keep short standalone numbers readable. "down for 2 hours", "order 4471"
     * and "500 errors" are the substance of a support message, not identifiers,
     * and masking them would blind the model to the very detail it scores on.
     */
    private static boolean shouldSkip(Rule rule, String match) {
        if (!rule.label().equals("PHONE")) {
            return false;
        }
        String digits = match.replaceAll("\\D", "");
        return digits.length() < 7;
    }
}
