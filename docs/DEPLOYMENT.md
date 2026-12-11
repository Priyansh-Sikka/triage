# Deploying Triage

> Never deployed anything before? Read
> [DEPLOY-STEP-BY-STEP.md](DEPLOY-STEP-BY-STEP.md) instead — same destination,
> every click spelled out, with an explanation of what each piece is for. This
> page assumes you have done this kind of thing already.

Everything here runs on a free tier except the Anthropic API key. Free tiers
change often — check each provider's current page when you sign up.

| Piece | Where | Cost |
| --- | --- | --- |
| Claude API | console.anthropic.com | pay per use; a few dollars of prepaid credit covers building and demos |
| PostgreSQL | Neon | free tier |
| Redis | Upstash | free tier |
| Backend | Render (Docker) | free |
| Dashboard | Vercel | free |
| SMTP | Brevo / Resend / Gmail app password | free at low volume |
| WhatsApp (optional) | Twilio sandbox or Meta test number | free |

---

## 1. Database — Neon

1. Create a project; name the database `triage`.
2. Copy the connection string and convert it to JDBC form:

   ```
   postgres://user:pass@ep-xxx.neon.tech/triage?sslmode=require
   ↓
   DB_URL=jdbc:postgresql://ep-xxx.neon.tech/triage?sslmode=require
   DB_USER=user
   DB_PASSWORD=pass
   ```

Flyway creates every table on first boot. Nothing to run by hand.

**Set `DB_POOL_SIZE=5`.** Free Postgres tiers cap concurrent connections
sharply, and the default pool of 10 per instance will exhaust them.

## 2. Cache — Upstash

Create a Redis database and take the host, port and password. Upstash requires
TLS, so set `REDIS_SSL=true`.

Redis is doing two jobs here, and losing it degrades rather than breaks: the
LLM response cache (a cold cache just costs more model calls) and the rate
limiter and round-robin cursor.

## 3. Backend — Render

Render reads [`render.yaml`](../render.yaml) if you deploy the repo as a
Blueprint; otherwise create a Web Service with:

- Runtime: **Docker**, Dockerfile path `backend/Dockerfile`, context `backend`
- Health check path: `/actuator/health`
- Environment variables: everything marked `sync: false` in `render.yaml`

Set `DASHBOARD_ORIGIN` to the Vercel URL once step 4 is done, or CORS will
block the browser.

> **The free plan sleeps after 15 minutes idle.** The first request then takes
> 30–60 seconds. Open the demo a minute before you share your screen. Say so if
> it happens — it is a property of the free tier, not of the code.

## 4. Dashboard — Vercel

Import the repo, set the root directory to `frontend`, and add:

```
NEXT_PUBLIC_API_URL=https://triage-backend-xxx.onrender.com
NEXT_PUBLIC_TENANT_ID=default
```

These are build-time variables in Next.js — changing them needs a redeploy, not
just a restart.

## 5. E-mail

Any SMTP service works. For Brevo:

```
MAIL_HOST=smtp-relay.brevo.com
MAIL_PORT=587
MAIL_USER=<login>
MAIL_PASSWORD=<key>
MAIL_AUTH=true
MAIL_TLS=true
TRIAGE_ALERT_EMAIL=you@example.com
TRIAGE_FROM_EMAIL=triage@yourdomain.example
```

Locally, Mailhog catches everything at <http://localhost:8025> — which is the
easiest way to watch an SLA escalation actually fire.

## 6. WhatsApp (optional, for a live demo)

Twilio's WhatsApp sandbox is free:

1. Join the sandbox from your phone (Twilio gives you a code to send).
2. Point the sandbox's "when a message comes in" webhook at
   `https://<your-backend>/api/v1/channels/whatsapp`.
3. Message the sandbox number. The ticket appears on the dashboard in seconds.

Twilio posts form-encoded fields and retries on any non-2xx response. The
adapter passes `MessageSid` through as the external id, so a retry is
recognised and answered with 200 rather than becoming a second ticket.

---

## Verifying a deployment

```bash
BASE=https://your-backend.onrender.com

curl -s $BASE/actuator/health

curl -s -X POST $BASE/api/v1/ingest \
  -H 'Content-Type: application/json' -H 'X-Tenant-Id: default' \
  -d '{"content":"Payments are failing for all our customers","plan":"ENTERPRISE"}' | jq

curl -s $BASE/api/v1/metrics -H 'X-Tenant-Id: default' | jq
```

Then open `/swagger-ui.html` on the backend for the full API.

## Costs in practice

With `claude-haiku-4-5`, a 24-hour response cache and a demo-sized volume, the
model spend is cents per day. The cache is what keeps a repeated demo from
costing anything at all: the second run of the same simulation is served
entirely from Redis, which the dashboard shows as a rising cache hit rate.
