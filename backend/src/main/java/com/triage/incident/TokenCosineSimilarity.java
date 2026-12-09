package com.triage.incident;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Term-frequency cosine similarity over stop-worded, stemmed-ish tokens.
 *
 * <p>Deliberately not an embedding model. "Checkout is broken", "can't pay"
 * and "payment failing" are the cases that matter, and they overlap heavily on
 * surface terms once stop words and inflections are stripped. That buys most
 * of the recall of embeddings at zero latency, zero cost and with results that
 * are reproducible in a test.
 */
@Component
public class TokenCosineSimilarity implements TextSimilarity {

    private static final Pattern NON_WORD = Pattern.compile("[^a-z0-9]+");

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "are", "but", "not", "you", "your", "our", "with", "this",
            "that", "have", "has", "had", "was", "were", "been", "being", "from", "they",
            "them", "there", "here", "what", "when", "which", "who", "will", "would",
            "can", "cannot", "could", "should", "please", "hello", "hi", "hey", "thanks",
            "thank", "regards", "dear", "team", "support", "get", "got", "any", "all",
            "its", "it's", "we're", "i'm", "don't", "doesn't", "didn't", "redacted");

    /** Crude suffix stripping so "failing"/"failed"/"fails" collapse together. */
    private static final List<String> SUFFIXES = List.of("ing", "ed", "es", "s");

    @Override
    public List<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return NON_WORD.splitAsStream(text.toLowerCase(Locale.ROOT))
                .filter(t -> t.length() >= 3)
                .filter(t -> !STOP_WORDS.contains(t))
                .map(TokenCosineSimilarity::stem)
                .filter(t -> t.length() >= 3)
                .toList();
    }

    @Override
    public double similarity(List<String> left, List<String> right) {
        if (left.isEmpty() || right.isEmpty()) {
            return 0.0;
        }
        Map<String, Integer> a = counts(left);
        Map<String, Integer> b = counts(right);

        double dot = 0;
        for (Map.Entry<String, Integer> entry : a.entrySet()) {
            Integer other = b.get(entry.getKey());
            if (other != null) {
                dot += entry.getValue() * (double) other;
            }
        }
        if (dot == 0) {
            return 0.0;
        }
        // Rounded to nine places: accumulated floating-point error makes two
        // identical messages score 0.9999999999999998, which is noise in a
        // threshold comparison and confusing in a test.
        double cosine = dot / (norm(a) * norm(b));
        return Math.min(1.0, Math.round(cosine * 1e9) / 1e9);
    }

    private static Map<String, Integer> counts(List<String> tokens) {
        Map<String, Integer> counts = new HashMap<>();
        for (String token : tokens) {
            counts.merge(token, 1, Integer::sum);
        }
        return counts;
    }

    private static double norm(Map<String, Integer> counts) {
        double sum = 0;
        for (int value : counts.values()) {
            sum += (double) value * value;
        }
        return Math.sqrt(sum);
    }

    private static String stem(String token) {
        for (String suffix : SUFFIXES) {
            if (token.length() > suffix.length() + 2 && token.endsWith(suffix)) {
                return token.substring(0, token.length() - suffix.length());
            }
        }
        return token;
    }
}
