package com.triage.action;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Sends a plain-text alert e-mail. */
@Component
public class EmailSender {

    private final JavaMailSender mailSender;
    private final String from;

    public EmailSender(
            JavaMailSender mailSender,
            @Value("${triage.actions.from-email:triage@localhost}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public String send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
        return "sent to " + to;
    }
}
