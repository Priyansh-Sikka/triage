package com.triage.privacy;

/** Redacted text plus how many spans were masked. */
public record Redaction(String text, int maskedCount) {

    public boolean hasPii() {
        return maskedCount > 0;
    }
}
