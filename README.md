# Triage

**Multi-channel support triage.** Customer messages arrive by e-mail, WhatsApp,
chatbot handoff and phone transcript. Triage scores each one by business impact,
groups bursts of related reports into a single incident, puts a response
deadline on everything, routes it to a person, and escalates when a deadline is
missed.

```
 Email   WhatsApp   Chat handoff   Call transcript
   │         │            │              │
   └─────────┴──── adapters ─────────────┘
                     │  one InboundMessage, whatever the channel
                     ▼
        ┌────────────────────────────┐
        │ 1. redact PII              │  masked before storage and before the model
        │ 2. score (Claude)          │  urgency 1-10 + category + reason
        │ 3. apply business rules    │  plan tier, money/security floors, spam cap
        │ 4. group into incidents    │  40 reports → 1 page to on-call
        │ 5. set deadline + assignee │  P1 15m … P4 3d, round-robin by team
        │ 6. alert, once             │  unique key in alert_log enforces it
        └────────────┬───────────────┘
                     │
         ┌───────────┴────────────┐
         ▼                        ▼
  Next.js dashboard      Scheduled sweep, every minute
  queue · incidents      warn at 80% → escalate to the lead on breach
  ticket · accuracy
```

---

## Why this exists

Chatbots, mail bots and AI phone agents sit at the front door and answer the
easy questions. They do not remove the triage problem; they sharpen it.

- **Bots hand off the hard cases.** What comes out of a handoff is the most
  difficult material, arriving from four channels at once. Something still has
  to decide which of them matters most.
- **Every channel's bot is separate.** The e-mail bot cannot see what the
  WhatsApp bot is seeing. This is the one place all channels meet.
- **Bots judge one message at a time.** None of them notices that forty people
  wrote "payment failed" in the last ten minutes. That pattern means an outage,
  and it is the most valuable signal in a support queue.
- **Bots are tuned to sound helpful, not to assess risk.** "We're moving to your
  competitor next month" is calm in tone and serious in substance. Triage scores
  impact, not tone.

So: chatbots answer customers; this decides what deserves a human, and how fast.

---

## What it does, concretely

### Channels, and why redelivery is handled

Each adapter does one thing — translate a provider's payload into a common
`InboundMessage` — and carries that provider's own message id with it.

| Channel | Endpoint | Shape |
| --- | --- | --- |
| E-mail | `POST /api/v1/channels/email` | SendGrid / Mailgun / Postmark JSON |
| E-mail (no domain) | IMAP polling | any mailbox, incl. Gmail — see below |
| WhatsApp | `POST /api/v1/channels/whatsapp` | Twilio form-encoded, or Meta JSON |
| Chat handoff | `POST /api/v1/channels/chat` | conversation id + transcript |
| Call transcript | `POST /api/v1/channels/voice` | call id + transcript |
| Direct | `POST /api/v1/ingest` | JSON or `text/plain` |

**Receiving real e-mail without a domain.** A provider webhook is the better
production path, but it needs MX records you control. Set `MAILBOX_ENABLED=true`
with the IMAP details of any mailbox and `MailboxPoller` reads unread messages
every 20 seconds instead — enough to e-mail a demo address from your phone and
watch the ticket appear. It asks only for UNSEEN mail and marks each message
SEEN, so a restart does not re-ingest the inbox, and the `Message-ID` still
guards against duplicates if something is marked unread by hand.

A partial unique index on `(tenant_id, channel, external_id)` turns a redelivered
webhook into a no-op. This is not defensive programming: every provider worth
using delivers at-least-once, so without it a Twilio retry becomes a second
ticket and a second page to on-call.

### Priority: the model proposes, the rules dispose

Claude returns `{urgencyScore 1-10, category, summary, reason}` against an
explicit rubric. `PriorityPolicy` then adjusts it, because some things the model
cannot know and some decisions must be guaranteed rather than probable:

| Rule | Effect |
| --- | --- |
| Premium / Enterprise plan | +1 / +2 |
| Mentions payment, refund, security, breach, data leak | floor of 8 |
| Churn or legal signal ("moving to your competitor", "our lawyer") | floor of 7 |
| Part of an active incident | forced to 10 |
| Classified as spam | capped at 2 |
| Model call failed | 5, flagged **needs review** |

Then `P1 9-10 · P2 7-8 · P3 4-6 · P4 1-3`. Every rule records the line it
contributed, so the ticket page can explain a priority in one sentence instead
of defending it as "the AI said so".

### Incidents

Messages whose terms overlap beyond a threshold, inside a ten-minute window,
collapse into one incident; once three of them exist the incident opens and
on-call is paged **once**. Later reports attach silently.

Similarity is term-frequency cosine over stop-worded, crudely stemmed tokens,
behind a `TextSimilarity` interface. Not embeddings — "checkout is broken",
"can't pay" and "payment failing" overlap heavily on surface terms once the
noise is stripped, which buys most of the recall at zero cost, zero latency and
with results reproducible in a unit test. Swapping in embeddings later is one
new class.

### Deadlines

`sla_policy` holds a first-response budget per band (P1 15m, P2 1h, P3 1d, P4
3d, seeded by Flyway and overridable per tenant). A job every minute warns the
assignee at 80% of the budget and escalates to the team lead on breach.

Running more than one instance is safe by three independent means:

1. a Postgres **advisory lock**, so only one instance sweeps;
2. `FOR UPDATE SKIP LOCKED` on the queries, so no row is picked up twice;
3. a uniquely-indexed `dedupe_key` in `alert_log` written *before* sending, so a
   duplicate e-mail is impossible even if the first two fail.

The honest limit: that is **at-most-once**, not exactly-once. If the process
dies between claiming the key and reaching the SMTP server, the alert is lost.
Exactly-once needs a transactional outbox — listed below as future work rather
than pretended at.

### Privacy

E-mail addresses, phone numbers, card numbers, Aadhaar numbers, IPs and API keys
are masked **before** the message is stored and before it leaves for the model.
Short numbers are deliberately left alone, so "down for 2 hours" and "500
errors" — the substance of a support message — survive.

Legally this is the cheapest posture under India's DPDP Act and the GDPR: data
never sent to a processor needs no disclosure agreement. Practically it costs no
accuracy, because triage never depends on *whose* card number it is.

### Measured accuracy, not claimed accuracy

Agents correct the category and priority on the ticket page. The dashboard then
reports how often the AI agreed with them — and reports `—` until somebody has
reviewed something, because an unmeasured accuracy should read as *unknown*,
never as 100%.

Two different numbers are reported on purpose:

- `triageSuccessRate` — the pipeline did not fall over.
- `categoryAccuracy` / `priorityAccuracy` — the AI was actually right.

Conflating those two is how AI projects claim 99%.

There is also a 50-message hand-labelled golden set
(`backend/src/test/resources/golden-set.json`) and a test that measures the
pipeline against it. It is a *test* set, not training data — nothing is learned
from it.

---

## Stack

| Layer | Tech |
| --- | --- |
| Backend | Spring Boot 3.4, Java 17, Spring AI (Anthropic) |
| Data | PostgreSQL + Flyway |
| Cache / coordination | Redis — LLM response cache, rate limiter, round-robin cursor |
| Frontend | Next.js 14 (App Router), TailwindCSS, Recharts |
| Tests | JUnit 5, Mockito, Spring MVC slice tests |
| CI | GitHub Actions — build, test, typecheck, Docker build |

### Backend layout

```
com.triage
├── channel/     InboundMessage — the one shape every adapter produces
├── privacy/     Redactor — PII masked before storage and before the model
├── ai/          Analyzer port + AnthropicAnalyzer (schema-constrained output)
├── triage/      PriorityPolicy — the business rules over the model's score
├── incident/    TextSimilarity port + IncidentDetector
├── sla/         SlaService, SlaScheduler, SchedulerLock (advisory lock)
├── assignment/  AssignmentService — category → team → round-robin
├── notify/      AlertService — send-once, enforced by a unique index
├── service/     TriageService (orchestration) + TriageWorkflow (transactions)
├── domain/      JPA entities and enums
├── repository/  Spring Data JPA
└── api/         controllers and DTOs
```

Three decisions worth pointing at:

- **The model call runs outside any transaction.** A three-second LLM call
  inside one would hold a pooled connection for three seconds and the pool would
  collapse under load. That is why orchestration and transactional work live in
  two beans rather than one — Spring's `@Transactional` works through a proxy,
  so a method calling its own annotated method silently gets no transaction at
  all.
- **Structured output is enforced, not hoped for.** Spring AI's
  `BeanOutputConverter` derives a JSON schema from the `AiAnalysis` record, so
  the model cannot return a shape the application fails to parse. Scores are
  clamped and a null category falls back to `OTHER` anyway.
- **A model outage does not drop messages.** The ticket is still stored, still
  gets a deadline, and is flagged for review at mid priority.

---

## Running it locally

```bash
cp backend/.env.example backend/.env    # add your ANTHROPIC_API_KEY
./scripts/dev.sh                        # starts everything
```

That brings up Postgres, Redis and Mailhog in Docker, the backend on :8080 and
the dashboard on :3000, waiting for each to be healthy before starting the
next. Without an API key it still runs — messages are stored, given a deadline
and routed, but every one is parked at P3 "needs review" rather than scored.

| | |
| --- | --- |
| Dashboard | <http://localhost:3000> |
| API docs | <http://localhost:8080/swagger-ui.html> |
| Mailhog | <http://localhost:8025> — every alert lands here |

<details><summary>Or start the three parts by hand</summary>

```bash
docker compose up -d        # Postgres :5432, Redis :6379, Mailhog :8025

cd backend
export ANTHROPIC_API_KEY=sk-ant-...
mvn spring-boot:run         # JDK 17, Maven 3.9+

cd ../frontend
cp .env.local.example .env.local
npm install && npm run dev  # http://localhost:3000
```
</details>

Then open the dashboard and press **Simulate outage**. Twelve messages arrive
across four channels; the six about payments collapse into one incident that
pages once, and the six unrelated ones stay separate. Mailhog
(<http://localhost:8025>) catches every alert, including the SLA escalations a
minute later.

API docs: <http://localhost:8080/swagger-ui.html>

### Try it by hand

```bash
curl -X POST http://localhost:8080/api/v1/ingest \
  -H 'Content-Type: application/json' -H 'X-Tenant-Id: default' \
  -d '{"content":"Our checkout has been down for 2 hours, customers cannot pay!","plan":"ENTERPRISE"}'
```

```json
{
  "priority": 10,
  "priorityLabel": "P1",
  "priorityReason": "AI scored urgency 9/10; ENTERPRISE plan +2",
  "aiUrgencyScore": 9,
  "category": "BUG_REPORT",
  "summary": "Checkout outage for ~2h blocking all payments.",
  "dueAt": "2026-01-01T10:15:00Z",
  "alerted": true,
  "piiMasked": 0
}
```

### Tests

```bash
cd backend && mvn verify
```

The suite runs without an API key: the model sits behind the `Analyzer` port and
is stubbed everywhere, so a green build never depends on a paid third party
being reachable.

`TriagePipelineIntegrationTest` runs the real pipeline against Postgres and
Redis in Testcontainers, and skips itself when no Docker daemon is reachable.
(The build pins the Docker API version, because Engine 25+ refuses the one the
client negotiates by default; override with `-Ddocker.api.version=...` on an
older daemon.)

The golden-set evaluation is opt-in:

```bash
ANTHROPIC_API_KEY=sk-ant-... mvn test -Dtest=GoldenSetEvaluationTest -Deval=true
```

---

## Deployment

Free tiers throughout except the Anthropic key: Neon (Postgres), Upstash
(Redis), Render (backend, Docker), Vercel (dashboard), any SMTP free tier for
alerts, and the Twilio WhatsApp sandbox for a live demo from your own phone.

- [docs/DEPLOY-STEP-BY-STEP.md](docs/DEPLOY-STEP-BY-STEP.md) — every click, and
  what each piece is for. Start here if you have not deployed anything before.
- [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) — the same thing in one page, for
  when you have done it once.

---

## Configuration

| Variable | Default | Purpose |
| --- | --- | --- |
| `ANTHROPIC_API_KEY` | — | required |
| `TRIAGE_MODEL` | `claude-haiku-4-5` | classification against a fixed rubric; a bigger model is not the bottleneck |
| `URGENCY_THRESHOLD` | `8` | priority at or above which a standalone ticket alerts |
| `INCIDENT_WINDOW` | `PT10M` | how far back to look for related reports |
| `INCIDENT_SIMILARITY` | `0.30` | overlap needed to call two messages the same issue |
| `INCIDENT_MIN_CLUSTER` | `3` | reports needed before it counts as an incident |
| `RATE_LIMIT` | `120` | ingestion requests per tenant per minute |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | local Postgres | database |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_SSL` | localhost | cache and coordination |
| `TRIAGE_ALERT_EMAIL` / `TRIAGE_WEBHOOK_URL` | — | where alerts go when nobody is assigned |
| `DASHBOARD_ORIGIN` | `http://localhost:3000` | CORS allow-list |

Full list in [`.env.example`](.env.example).

---

## Known limits

Stated plainly, because they are the first things a reviewer will look for:

- **Alerts are at-most-once, not exactly-once.** A transactional outbox with
  retries and a dead-letter queue is the real answer.
- **The tenant header is unauthenticated.** Multi-tenancy is structural here,
  not enforced; real isolation needs Spring Security and a tenant filter.
- **The rate limiter is a fixed window**, so twice the limit can land across a
  minute boundary. A sliding window or token bucket fixes it.
- **Incident similarity is lexical, and its recall is measured, not assumed.**
  On the built-in outage scenario it groups 5 of the 6 payment reports and
  pulls in none of the 6 unrelated messages that arrive in the same window.
  The one it misses — *"We can't take any payments since about 2pm. Customers
  are calling us. Is there an outage?"* — scores 0.26 against the group, while
  the loudest unrelated message scores 0.067. The threshold sits at 0.30 with
  that headroom deliberately: dropping it to 0.20 would catch the sixth report
  and would also be tuning to a twelve-message fixture. The honest fix is
  sentence embeddings, which is what the `TextSimilarity` port is for —
  `IncidentSeparationTest` records the score distribution so a change to
  scoring cannot narrow the gap unnoticed.
- **Speech-to-text runs upstream.** The voice adapter takes a transcript; it
  does not transcribe audio itself.
- **No retry on a failed model call.** The ticket is parked for review rather
  than reprocessed.

## Licence

MIT.
