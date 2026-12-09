package com.triage.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.triage.channel.InboundMessage;
import com.triage.domain.Category;
import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import com.triage.domain.PriorityLabel;
import com.triage.service.RateLimitExceededException;
import com.triage.service.TriageOutcome;
import com.triage.service.TriageService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ChannelController.class)
class ChannelControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TriageService triageService;

    private static TriageOutcome outcome(boolean duplicate) {
        return new TriageOutcome(
                UUID.randomUUID(), UUID.randomUUID(), 9, 10, PriorityLabel.P1,
                "AI scored urgency 9/10; PREMIUM plan +1", Category.BUG_REPORT,
                "Checkout outage", "payments blocked", null, false,
                Instant.parse("2026-01-01T10:15:00Z"), "agent@x.example",
                false, true, false, 2, duplicate);
    }

    @Test
    @DisplayName("JSON ingest returns 201 and the full decision")
    void jsonIngest() throws Exception {
        when(triageService.triage(any())).thenReturn(outcome(false));

        mockMvc.perform(post("/api/v1/ingest")
                        .header("X-Tenant-Id", "acme")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Checkout is down\",\"source\":\"email\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.priority").value(10))
                .andExpect(jsonPath("$.priorityLabel").value("P1"))
                .andExpect(jsonPath("$.category").value("BUG_REPORT"))
                .andExpect(jsonPath("$.piiMasked").value(2))
                .andExpect(jsonPath("$.duplicate").value(false));
    }

    @Test
    @DisplayName("blank content is rejected with 400 before anything is triaged")
    void validatesContent() throws Exception {
        mockMvc.perform(post("/api/v1/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("exceeding the rate limit returns 429")
    void rateLimited() throws Exception {
        when(triageService.triage(any())).thenThrow(new RateLimitExceededException("acme"));

        mockMvc.perform(post("/api/v1/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"anything\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("the e-mail adapter maps subject, sender and Message-ID")
    void emailAdapter() throws Exception {
        when(triageService.triage(any())).thenReturn(outcome(false));

        mockMvc.perform(post("/api/v1/channels/email")
                        .header("X-Tenant-Id", "acme")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"Message-ID":"<abc@mail>","from":"sam@acme.example",
                                 "subject":"Payments failing","text":"We cannot take payments"}
                                """))
                .andExpect(status().isCreated());

        ArgumentCaptor<InboundMessage> captured = ArgumentCaptor.forClass(InboundMessage.class);
        org.mockito.Mockito.verify(triageService).triage(captured.capture());
        InboundMessage message = captured.getValue();
        assertThat(message.channel()).isEqualTo(Channel.EMAIL);
        assertThat(message.externalId()).isEqualTo("<abc@mail>");
        assertThat(message.subject()).isEqualTo("Payments failing");
        assertThat(message.text()).isEqualTo("We cannot take payments");
    }

    @Test
    @DisplayName("the WhatsApp adapter reads Twilio's form fields")
    void whatsappAdapter() throws Exception {
        when(triageService.triage(any())).thenReturn(outcome(false));

        mockMvc.perform(post("/api/v1/channels/whatsapp")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("MessageSid", "SM123")
                        .param("From", "whatsapp:+447700900123")
                        .param("Body", "payment failing"))
                .andExpect(status().isCreated());

        ArgumentCaptor<InboundMessage> captured = ArgumentCaptor.forClass(InboundMessage.class);
        org.mockito.Mockito.verify(triageService).triage(captured.capture());
        assertThat(captured.getValue().channel()).isEqualTo(Channel.WHATSAPP);
        assertThat(captured.getValue().externalId()).isEqualTo("SM123");
        assertThat(captured.getValue().text()).isEqualTo("payment failing");
    }

    @Test
    @DisplayName("a redelivered webhook gets 200, not a second ticket — so the provider stops retrying")
    void duplicateReturnsOk() throws Exception {
        when(triageService.triage(any())).thenReturn(outcome(true));

        mockMvc.perform(post("/api/v1/channels/whatsapp")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("MessageSid", "SM123")
                        .param("Body", "payment failing"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));
    }

    @Test
    @DisplayName("the chat adapter prefixes the bot's reason onto the transcript")
    void chatAdapter() throws Exception {
        when(triageService.triage(any())).thenReturn(outcome(false));

        mockMvc.perform(post("/api/v1/channels/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"conversationId":"c-1","reason":"could not answer",
                                 "transcript":"customer asks about refund"}
                                """))
                .andExpect(status().isCreated());

        ArgumentCaptor<InboundMessage> captured = ArgumentCaptor.forClass(InboundMessage.class);
        org.mockito.Mockito.verify(triageService).triage(captured.capture());
        assertThat(captured.getValue().channel()).isEqualTo(Channel.CHAT_HANDOFF);
        assertThat(captured.getValue().text()).contains("could not answer");
        assertThat(captured.getValue().text()).contains("customer asks about refund");
    }

    @Test
    @DisplayName("the voice adapter takes the transcript and the call id")
    void voiceAdapter() throws Exception {
        when(triageService.triage(any())).thenReturn(outcome(false));

        mockMvc.perform(post("/api/v1/channels/voice")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"CallSid":"CA99","durationSeconds":42,
                                 "transcript":"the checkout is broken"}
                                """))
                .andExpect(status().isCreated());

        ArgumentCaptor<InboundMessage> captured = ArgumentCaptor.forClass(InboundMessage.class);
        org.mockito.Mockito.verify(triageService).triage(captured.capture());
        assertThat(captured.getValue().channel()).isEqualTo(Channel.VOICE);
        assertThat(captured.getValue().externalId()).isEqualTo("CA99");
        assertThat(captured.getValue().subject()).contains("42");
    }

    @Test
    @DisplayName("an unknown plan string falls back to STANDARD instead of failing")
    void unknownPlanFallsBack() throws Exception {
        when(triageService.triage(any())).thenReturn(outcome(false));

        mockMvc.perform(post("/api/v1/channels/email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"hello\",\"plan\":\"PLATINUM_DELUXE\"}"))
                .andExpect(status().isCreated());

        ArgumentCaptor<InboundMessage> captured = ArgumentCaptor.forClass(InboundMessage.class);
        org.mockito.Mockito.verify(triageService).triage(captured.capture());
        assertThat(captured.getValue().plan()).isEqualTo(CustomerPlan.STANDARD);
    }
}
