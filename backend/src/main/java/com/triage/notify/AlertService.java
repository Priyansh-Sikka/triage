package com.triage.notify;

import com.triage.action.EmailSender;
import com.triage.action.WebhookSender;
import com.triage.domain.AlertLog;
import com.triage.repository.AlertLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Sends an alert at most once.
 *
 * <p>The claim rides on a uniquely-indexed row in {@code alert_log}, written
 * before anything is sent. Two instances sweeping the same overdue ticket both
 * try to insert the same key; Postgres lets exactly one through and the other
 * gets a constraint violation it treats as "already handled". A boolean check
 * in application code could not promise this — both instances would read
 * "not sent" before either wrote.
 *
 * <p>The honest limit: this is at-most-once, not exactly-once. If the process
 * dies between claiming the key and reaching the SMTP server, that alert is
 * lost. Exactly-once needs a transactional outbox with retries, which is
 * listed as future work rather than pretended at here.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final AlertLogRepository alertLogRepository;
    private final EmailSender emailSender;
    private final WebhookSender webhookSender;
    private final String webhookUrl;
    private final String fallbackEmail;

    public AlertService(
            AlertLogRepository alertLogRepository,
            EmailSender emailSender,
            WebhookSender webhookSender,
            @Value("${triage.actions.webhook-url:}") String webhookUrl,
            @Value("${triage.actions.alert-email:}") String fallbackEmail) {
        this.alertLogRepository = alertLogRepository;
        this.emailSender = emailSender;
        this.webhookSender = webhookSender;
        this.webhookUrl = webhookUrl;
        this.fallbackEmail = fallbackEmail;
    }

    /**
     * @return true if this call is the one that sent the alert; false if it had
     *     already gone out
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean send(Alert alert) {
        String recipient = StringUtils.hasText(alert.recipientEmail())
                ? alert.recipientEmail()
                : fallbackEmail;

        if (!claim(alert, recipient)) {
            return false;
        }

        boolean delivered = false;

        if (StringUtils.hasText(recipient)) {
            try {
                emailSender.send(recipient, alert.subject(), alert.body());
                delivered = true;
            } catch (Exception e) {
                log.warn("Alert e-mail to {} failed: {}", recipient, e.getMessage());
            }
        }

        if (StringUtils.hasText(webhookUrl) && alert.webhookPayload() != null) {
            try {
                webhookSender.send(webhookUrl, alert.webhookPayload());
                delivered = true;
            } catch (Exception e) {
                log.warn("Alert webhook to {} failed: {}", webhookUrl, e.getMessage());
            }
        }

        if (!delivered) {
            log.warn("Alert {} for {} had no reachable destination", alert.kind(), alert.subjectId());
        }
        return true;
    }

    /** Write the claim first; losing the race is the normal, quiet outcome. */
    private boolean claim(Alert alert, String recipient) {
        String key = AlertLog.dedupeKey(alert.kind(), alert.subjectId());
        if (alertLogRepository.existsByDedupeKey(key)) {
            return false;
        }
        try {
            alertLogRepository.saveAndFlush(AlertLog.of(
                    alert.tenantId(),
                    alert.kind(),
                    alert.subjectId(),
                    StringUtils.hasText(recipient) ? recipient : webhookUrl,
                    alert.subject()));
            return true;
        } catch (DataIntegrityViolationException e) {
            // Another instance claimed it between the check and the insert.
            return false;
        }
    }
}
