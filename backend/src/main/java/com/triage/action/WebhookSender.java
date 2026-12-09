package com.erdem.triage.action;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Delivers the structured payload to a customer-configured webhook URL. */
@Component
public class WebhookSender {

    private final RestClient restClient = RestClient.create();

    public String send(String url, ActionPayload payload) {
        var response = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
        return "HTTP " + response.getStatusCode().value();
    }
}
