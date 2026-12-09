package com.erdem.triage.action;

import com.erdem.triage.domain.ActionExecution;
import com.erdem.triage.domain.ActionType;
import com.erdem.triage.domain.Analysis;
import com.erdem.triage.repository.ActionExecutionRepository;
import com.erdem.triage.repository.AnalysisRepository;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class DefaultActionDispatcher implements ActionDispatcher {

    private static final Logger log = LoggerFactory.getLogger(DefaultActionDispatcher.class);

    private final AnalysisRepository analysisRepository;
    private final ActionExecutionRepository actionRepository;
    private final WebhookSender webhookSender;
    private final EmailSender emailSender;
    private final String webhookUrl;
    private final String alertEmail;

    public DefaultActionDispatcher(
            AnalysisRepository analysisRepository,
            ActionExecutionRepository actionRepository,
            WebhookSender webhookSender,
            EmailSender emailSender,
            @Value("${triage.actions.webhook-url:}") String webhookUrl,
            @Value("${triage.actions.alert-email:}") String alertEmail) {
        this.analysisRepository = analysisRepository;
        this.actionRepository = actionRepository;
        this.webhookSender = webhookSender;
        this.emailSender = emailSender;
        this.webhookUrl = webhookUrl;
        this.alertEmail = alertEmail;
    }

    @Async
    @Override
    public void dispatch(UUID analysisId, ActionPayload payload) {
        // A reference proxy is enough — the action row only needs the FK id.
        Analysis analysisRef = analysisRepository.getReferenceById(analysisId);

        if (StringUtils.hasText(webhookUrl)) {
            fire(analysisRef, ActionType.WEBHOOK, webhookUrl, () -> webhookSender.send(webhookUrl, payload));
        }
        if (StringUtils.hasText(alertEmail)) {
            fire(analysisRef, ActionType.EMAIL, alertEmail, () -> emailSender.send(alertEmail, payload));
        }
    }

    private void fire(Analysis analysisRef, ActionType type, String target, Supplier<String> action) {
        ActionExecution execution = ActionExecution.pending(analysisRef, type, target);
        try {
            execution.succeeded(action.get());
        } catch (Exception e) {
            log.warn("Action {} to {} failed: {}", type, target, e.getMessage());
            execution.failed(e.getMessage());
        }
        actionRepository.save(execution);
    }
}
