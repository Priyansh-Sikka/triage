package com.erdem.triage.action;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends a concise alert e-mail for a high-urgency item. */
@Component
public class EmailSender {

    private final JavaMailSender mailSender;

    public EmailSender(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public String send(String to, ActionPayload payload) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(to);
        message.setSubject("[Triage] Urgency %d — %s".formatted(payload.urgencyScore(), payload.category()));
        message.setText(
                """
                A high-urgency item was triaged.

                Urgency : %d/10
                Category: %s
                Summary : %s

                Ingestion: %s
                Tenant   : %s
                Model    : %s
                """
                        .formatted(
                                payload.urgencyScore(),
                                payload.category(),
                                payload.summary(),
                                payload.ingestionId(),
                                payload.tenantId(),
                                payload.model()));
        mailSender.send(message);
        return "sent to " + to;
    }
}
