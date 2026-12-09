package com.triage.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.triage.ai.AnalysisResult;
import com.triage.ai.Analyzer;
import com.triage.api.dto.CorrectionRequest;
import com.triage.api.dto.MetricsResponse;
import com.triage.channel.InboundMessage;
import com.triage.domain.Category;
import com.triage.domain.Channel;
import com.triage.domain.CustomerPlan;
import com.triage.domain.PriorityLabel;
import com.triage.domain.SlaState;
import com.triage.repository.AlertLogRepository;
import com.triage.repository.TicketRepository;
import com.triage.service.MetricsService;
import com.triage.service.TicketService;
import com.triage.service.TriageOutcome;
import com.triage.service.TriageService;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * The pipeline end to end against a real Postgres and a real Redis.
 *
 * <p>Worth the container start-up because it is the only thing that proves the
 * parts the unit tests cannot: that the Flyway migrations actually apply, that
 * the partial unique index really does reject a redelivered message, that
 * incident grouping holds across transactions, and that the entity mapping
 * matches the schema it claims to validate against.
 *
 * <p>The model is the one thing stubbed — triage is tested here, not Claude.
 */
@Testcontainers
// Skipped rather than failed when Docker is not running, so `mvn verify` works
// on a laptop without Docker Desktop started. CI always has a daemon, so this
// always runs there.
@EnabledIf(
        value = "dockerAvailable",
        disabledReason = "needs a running Docker daemon; always available in CI")
@SpringBootTest
@Import(TriagePipelineIntegrationTest.StubAnalyzer.class)
class TriagePipelineIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                    .withDatabaseName("triage")
                    .withUsername("triage")
                    .withPassword("triage");

    @Container
    static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.ai.anthropic.api-key", () -> "test-key-not-used");
        // The sweep is exercised directly in its own test rather than on a timer.
        registry.add("triage.sla.sweep-enabled", () -> false);
        registry.add("triage.incident.min-cluster-size", () -> 3);
    }

    /** Returns a fixed score, so the test measures triage rather than the model. */
    @TestConfiguration
    static class StubAnalyzer {
        @Bean
        @Primary
        Analyzer stubAnalyzer() {
            return content -> {
                boolean payments = content.toLowerCase().contains("payment")
                        || content.toLowerCase().contains("checkout");
                return new AnalysisResult(
                        payments ? 9 : 3,
                        payments ? Category.BUG_REPORT : Category.FEEDBACK,
                        "stub summary",
                        "stub reason",
                        "stub-model",
                        false,
                        1);
            };
        }
    }

    static {
        // Docker Desktop on macOS puts its socket under $HOME unless the
        // "default Docker socket" option is ticked, and Testcontainers only
        // looks at /var/run/docker.sock. Pointing it at the real socket here
        // means this test runs on a stock Docker Desktop install rather than
        // requiring everyone to change a setting or export DOCKER_HOST.
        if (System.getenv("DOCKER_HOST") == null
                && System.getProperty("docker.host") == null
                && !java.nio.file.Files.exists(java.nio.file.Path.of("/var/run/docker.sock"))) {
            java.nio.file.Path desktop = java.nio.file.Path.of(
                    System.getProperty("user.home"), ".docker", "run", "docker.sock");
            if (java.nio.file.Files.exists(desktop)) {
                System.setProperty("docker.host", "unix://" + desktop);
            }
        }
    }

    static boolean dockerAvailable() {
        try {
            return org.testcontainers.DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable t) {
            return false;
        }
    }

    @Autowired private TriageService triageService;
    @Autowired private TicketService ticketService;
    @Autowired private MetricsService metricsService;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private AlertLogRepository alertLogRepository;

    private static InboundMessage message(String tenant, String externalId, String text) {
        return new InboundMessage(
                tenant, Channel.EMAIL, externalId, "customer@example.com",
                CustomerPlan.STANDARD, "Subject", text, Instant.now(), "test");
    }

    @Test
    @DisplayName("a message is stored, scored, given a deadline and an owner")
    void endToEnd() {
        String tenant = "it-basic-" + UUID.randomUUID();

        TriageOutcome outcome = triageService.triage(
                message(tenant, null, "Payments are failing for all our customers"));

        assertThat(outcome.priority()).isGreaterThanOrEqualTo(9);
        assertThat(outcome.priorityLabel()).isEqualTo(PriorityLabel.P1);
        assertThat(outcome.category()).isEqualTo(Category.BUG_REPORT);
        assertThat(outcome.dueAt()).isNotNull();
        assertThat(outcome.duplicate()).isFalse();

        // P1 budget is 15 minutes from the seeded default policy.
        assertThat(Duration.between(Instant.now(), outcome.dueAt()).toMinutes())
                .isBetween(13L, 15L);
    }

    @Test
    @DisplayName("personal data is masked before it is ever written to the database")
    void redactsBeforeStorage() {
        String tenant = "it-pii-" + UUID.randomUUID();

        TriageOutcome outcome = triageService.triage(message(
                tenant, null, "I am sam@acme.example, call me on +44 7700 900123"));

        assertThat(outcome.redactionCount()).isGreaterThanOrEqualTo(2);
        String stored = ticketRepository.findById(outcome.ticketId()).orElseThrow().getContent();
        assertThat(stored).doesNotContain("sam@acme.example", "7700 900123");
        assertThat(stored).contains("[EMAIL_REDACTED]");
    }

    @Test
    @DisplayName("a redelivered webhook does not become a second ticket")
    void deduplicatesRedelivery() {
        String tenant = "it-dupe-" + UUID.randomUUID();
        InboundMessage original = message(tenant, "msg-42", "The export is empty again");

        TriageOutcome first = triageService.triage(original);
        TriageOutcome retry = triageService.triage(original);

        assertThat(retry.duplicate()).isTrue();
        assertThat(retry.ticketId()).isEqualTo(first.ticketId());
        assertThat(ticketRepository.countByTenantId(tenant)).isEqualTo(1);
    }

    @Test
    @DisplayName("three related reports open one incident and page on-call once")
    void groupsIntoOneIncident() {
        String tenant = "it-incident-" + UUID.randomUUID();

        TriageOutcome one = triageService.triage(
                message(tenant, "a", "Payments are failing at checkout for every customer"));
        TriageOutcome two = triageService.triage(
                message(tenant, "b", "Checkout broken, payment failing for all our buyers"));
        TriageOutcome three = triageService.triage(
                message(tenant, "c", "Our customers cannot pay — payment failing on checkout"));

        // The third arrival is what reaches the cluster threshold.
        assertThat(three.incidentId()).isNotNull();
        assertThat(three.incidentOpened()).isTrue();

        var incident = ticketService.incident(three.incidentId()).orElseThrow();
        assertThat(incident.ticketCount()).isGreaterThanOrEqualTo(3);
        assertThat(incident.tickets()).hasSizeGreaterThanOrEqualTo(3);

        // All three messages are attached, including the two that arrived first.
        assertThat(ticketRepository.findById(one.ticketId()).orElseThrow().getIncident()).isNotNull();
        assertThat(ticketRepository.findById(two.ticketId()).orElseThrow().getIncident()).isNotNull();

        // Every message in the incident carries the incident's priority, not the
        // one it was given before the pattern was visible.
        assertThat(ticketRepository.findById(one.ticketId()).orElseThrow().getPriority())
                .isEqualTo(10);
        assertThat(ticketRepository.findById(two.ticketId()).orElseThrow().getPriority())
                .isEqualTo(10);
        assertThat(ticketRepository.findById(one.ticketId()).orElseThrow().getPriorityLabel())
                .isEqualTo(PriorityLabel.P1);

        // One page, not three: exactly one INCIDENT row in the alert log.
        long incidentAlerts = alertLogRepository.findAll().stream()
                .filter(a -> a.getTenantId().equals(tenant))
                .filter(a -> a.getKind() == com.triage.domain.AlertKind.INCIDENT)
                .count();
        assertThat(incidentAlerts).isEqualTo(1);
    }

    @Test
    @DisplayName("an unrelated message arriving in the same window is not swept into the incident")
    void unrelatedStaysOut() {
        String tenant = "it-unrelated-" + UUID.randomUUID();
        triageService.triage(message(tenant, "x1", "Payments failing at checkout for everyone"));
        triageService.triage(message(tenant, "x2", "Checkout broken, payment failing"));
        triageService.triage(message(tenant, "x3", "Payment failing on checkout, cannot pay"));

        TriageOutcome unrelated = triageService.triage(
                message(tenant, "x4", "Could you send over your enterprise pricing tiers?"));

        assertThat(unrelated.incidentId()).isNull();
    }

    @Test
    @DisplayName("marking a response stops the clock")
    void respondingMeetsTheDeadline() {
        String tenant = "it-sla-" + UUID.randomUUID();
        TriageOutcome outcome = triageService.triage(
                message(tenant, null, "Payments are failing"));

        ticketService.markResponded(outcome.ticketId(), "tester");

        var ticket = ticketRepository.findById(outcome.ticketId()).orElseThrow();
        assertThat(ticket.getFirstResponseAt()).isNotNull();
        assertThat(ticket.getSlaState()).isEqualTo(SlaState.MET);
    }

    @Test
    @DisplayName("accuracy is unknown until a human reviews, then it is measured")
    void accuracyIsMeasuredNotClaimed() {
        String tenant = "it-accuracy-" + UUID.randomUUID();
        TriageOutcome outcome = triageService.triage(
                message(tenant, null, "Payments are failing for all our customers"));

        MetricsResponse before = metricsService.snapshot(tenant);
        assertThat(before.reviewed()).isZero();
        assertThat(before.categoryAccuracy()).isNull();

        // The agent agrees with the model's category.
        ticketService.correct(
                outcome.ticketId(), new CorrectionRequest(Category.BUG_REPORT, 9, "tester"));

        MetricsResponse after = metricsService.snapshot(tenant);
        assertThat(after.reviewed()).isEqualTo(1);
        assertThat(after.categoryAccuracy()).isEqualTo(1.0);
        assertThat(after.priorityAccuracy()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("a disagreement pulls the measured accuracy down")
    void disagreementLowersAccuracy() {
        String tenant = "it-wrong-" + UUID.randomUUID();
        TriageOutcome outcome = triageService.triage(
                message(tenant, null, "Payments are failing for all our customers"));

        // The model said BUG_REPORT; the agent says it was really billing.
        ticketService.correct(
                outcome.ticketId(), new CorrectionRequest(Category.BILLING, 3, "tester"));

        MetricsResponse metrics = metricsService.snapshot(tenant);
        assertThat(metrics.categoryAccuracy()).isZero();
        assertThat(metrics.priorityAccuracy()).isZero();
    }

    @Test
    @DisplayName("metrics never leak across tenants")
    void metricsAreTenantScoped() {
        String a = "it-tenant-a-" + UUID.randomUUID();
        String b = "it-tenant-b-" + UUID.randomUUID();

        triageService.triage(message(a, null, "Payments are failing"));
        triageService.triage(message(a, null, "Another unrelated question entirely"));
        triageService.triage(message(b, null, "Payments are failing"));

        assertThat(metricsService.snapshot(a).totalTickets()).isEqualTo(2);
        assertThat(metricsService.snapshot(b).totalTickets()).isEqualTo(1);
    }
}
