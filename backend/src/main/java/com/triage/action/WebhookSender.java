package com.triage.action;

import java.time.Duration;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Delivers a structured payload to a customer-configured webhook URL. */
@Component
public class WebhookSender {

    private final RestClient restClient;

    public WebhookSender() {
        // A support webhook that does not answer in five seconds is not going to.
        this.restClient = RestClient.builder()
                .requestFactory(new RestTemplateBuilder()
                        .setConnectTimeout(Duration.ofSeconds(3))
                        .setReadTimeout(Duration.ofSeconds(5))
                        .buildRequestFactory())
                .build();
    }

    public String send(String url, Object payload) {
        var response = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
        return "HTTP " + response.getStatusCode().value();
    }
}
