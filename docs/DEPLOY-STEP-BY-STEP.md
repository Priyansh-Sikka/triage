# Deploying this, step by step, assuming you have never deployed anything

`DEPLOYMENT.md` next to this file is the short version for someone who has done
this before. This is the long version. Follow it top to bottom and do not skip
ahead — several steps need a value produced by an earlier one.

Budget about 90 minutes the first time. Nothing here costs money — every
service used, the model included, has a free tier that needs no credit card.

---

## Part 0 — What "deploying" actually means

Right now everything runs on your laptop. `./scripts/dev.sh` starts five things
at once and they find each other over `localhost`:

```
  your browser  ->  localhost:3000   the dashboard (Next.js)
                        |
                        v
                    localhost:8080   the backend (Spring Boot)
                      /    |    \
                     v     v     v
            localhost:5432  6379  1025
             Postgres     Redis   Mailhog
```

When you close the laptop, all of it disappears. Nobody else can see it.

Deploying means: **take each of those boxes, find a computer on the internet
that will run that kind of box for free, and then tell each box the new address
of the boxes it talks to.** That second half is the part people get wrong.
`localhost:5432` means "the Postgres on this same machine" — once the backend
lives in Oregon and the database lives in Singapore, that address is a lie and
has to be replaced.

After deploying:

```
  anyone's browser -> triage.vercel.app        Vercel runs the dashboard
                          |
                          v
                      triage-backend.onrender.com    Render runs the backend
                        /        |         \
                       v         v          v
              Neon (Postgres)  Upstash   Brevo (sends real email)
                                (Redis)
```

Five boxes, four companies, four free accounts. That is the whole job.

### Why four different companies?

Because each one gives away a different thing for free, and no single one gives
away all of it:

| Box | Who runs it | Why them |
| --- | --- | --- |
| Backend (Java) | **Render** | Runs a Docker container for free. Your backend is already a Docker image. |
| Dashboard (Next.js) | **Vercel** | Vercel *makes* Next.js. Free, instant, and it is what the industry uses. |
| Postgres | **Neon** | Free Postgres that does not expire. Render's own free database dies after 30 days. |
| Redis | **Upstash** | Free Redis with no credit card. |
| Email out | **Brevo** | Render blocks outbound port 25, so you cannot send mail yourself. Brevo relays it. |
| The AI | **Google Gemini** | Free tier, no credit card. Swappable for any OpenAI-compatible provider. |

You could pay one company to do all of it. The point of this exercise is that
it costs nothing.

---

## Part 1 — What you give me, and what you never give me

You asked which logins to hand over. The answer is **none of them.**

**Never paste into this chat:** a password, an API key, a database connection
string, or a Google App Password. Everything you type here is stored in the
conversation. A key that leaks is a key someone else bills to your card.

The split that works:

- **You do the clicking.** Signing up, clicking "I agree", solving the
  captcha, confirming the email. I cannot do these and should not.
- **You put secrets in files.** `backend/.env` on your laptop, and the
  provider's own dashboard for the deployed copy. Both are safe places. Chat
  is not.
- **I do everything else.** Writing the config, converting connection strings
  into the exact shape Java wants, running the CLI tools, reading the logs
  when a deploy fails, fixing the code.

For Render and Vercel there are command-line tools. If you install them and
run `vercel login` / `render login` yourself — each opens your browser, you
click approve, and the tool stores a token on your own machine — then I can
drive the deploys from the terminal without ever seeing a credential. That is
the nicest version of this. It is optional; the web dashboards do the same
thing with more clicking.

If you ever do paste a key here by accident: go to that provider, delete the
key, make a new one. Takes thirty seconds and it is the correct response.

---

## Part 2 — The model API key (free)

The app needs to call a language model. The default provider is **Google
Gemini**, whose free tier needs no credit card.

### What an API key even is

A chat subscription lets *you* talk to a model in a browser. It does nothing
for a program. For a program to talk to a model it needs an **API key**: a long
secret string sent with every request, which identifies and meters the caller.

They are separate products. Having a Gemini or Claude subscription does not
give your code API access, and vice versa.

### Getting one

1. Go to **<https://aistudio.google.com/apikey>** and sign in with a Google
   account.
2. **Create API key**. Pick an existing Google Cloud project or let it make
   one; either is fine.
3. Copy the key. Unlike some providers, AI Studio lets you view it again later.

No billing account, no credit card, no prepaid credit. Your current limits are
shown at <https://aistudio.google.com/rate-limit> — check there rather than
trusting a blog, because the numbers move.

### Where it goes

Open `backend/.env` in your editor (it already exists) and fill the blank:

```
LLM_API_KEY=AIza...
```

Then `./scripts/dev.sh` again. Tickets stop saying "needs review" and start
getting real priorities.

> **Why this file is safe:** `backend/.env` is listed in `.gitignore`, so git
> refuses to commit it. It can never reach GitHub by accident. That is the
> whole reason secrets live in `.env` files instead of in the code.

### Using a different provider

Nothing in the Java code names a provider. `LlmAnalyzer` talks to Spring AI's
`ChatClient`, and the endpoint is configuration:

| Provider | `LLM_BASE_URL` | `LLM_COMPLETIONS_PATH` |
| --- | --- | --- |
| Gemini (default) | `https://generativelanguage.googleapis.com/v1beta/openai` | `/chat/completions` |
| Groq | `https://api.groq.com/openai/v1` | `/chat/completions` |
| OpenAI | `https://api.openai.com` | `/v1/chat/completions` |

Set `TRIAGE_MODEL` to a model that provider serves, and restart. That is the
entire switch — no code change, and the test suite is unaffected because it
stubs the model.

### What it will cost

Nothing, on Gemini's free tier, for anything demo-sized. The 24-hour Redis
response cache means a repeated demo costs no calls at all: the second run of
the same simulation is served entirely from cache, which the dashboard shows as
a rising cache hit rate.

If you later exceed the free tier, every provider in the table above takes a
card and the switch is two environment variables.

---

## Part 3 — Postgres, on Neon

**What Postgres is doing here:** it is the filing cabinet. Every ticket, agent,
incident, SLA deadline and alert is a row in it. If it goes away, the product
has no memory.

> **Already done.** The project `Triage` exists on Neon in `aws-ap-southeast-1`,
> the repo is linked to it (see `.neon`), and all four Flyway migrations have
> been applied — the production schema is live. The three values Render needs
> are sitting in `backend/.env.neon`, gitignored. Read the rest of this part
> anyway: it explains what a connection string is, which is worth knowing the
> first time. Then skip to Part 4.

1. Go to **<https://neon.com>** → Sign up with GitHub (fewest clicks).
2. It drops you into a "Create project" screen:
   - Project name: `triage`
   - Postgres version: leave the default
   - Region: **AWS eu-central-1 (Frankfurt)** or **ap-southeast-1 (Singapore)**
     — pick whichever is nearest you; it only affects speed.
3. It shows a **connection string**. Copy the whole thing. It looks like:

   ```
   postgresql://triage_owner:npg_AbC123xyz@ep-cool-name-12345.eu-central-1.aws.neon.tech/neondb?sslmode=require
   ```

   Paste it into a scratch note. We need it in Part 5 and it is easier to
   re-read than re-find.

### Reading a connection string

It is a URL, and every piece is a separate setting. Learn this once and it
works for every database you ever use:

```
postgresql:// triage_owner : npg_AbC123xyz @ ep-cool-12345.aws.neon.tech / neondb ?sslmode=require
└─ protocol ─┘ └─ username ┘ └─ password ─┘  └──── host (the server) ────┘ └ db ┘ └─ options ─┘
```

Java does not accept that exact format. It wants a `jdbc:` prefix and the
username and password handed over separately. So the string above becomes
three settings:

```
DB_URL=jdbc:postgresql://ep-cool-12345.eu-central-1.aws.neon.tech/neondb?sslmode=require
DB_USER=triage_owner
DB_PASSWORD=npg_AbC123xyz
```

Note what moved: the protocol gained `jdbc:`, and the `user:pass@` chunk was
cut out of the middle. Everything else is untouched. I will do this conversion
for you — just keep the original string.

### You do not create any tables

The project uses **Flyway**. On first boot the backend looks at the database,
sees it is empty, and runs the four files in
`backend/src/main/resources/db/migration/` in order — V1, V2, V3, V4 — which
create every table and index and insert the default SLA policies.

It records which ones it has run in a table called `flyway_schema_history`, so
the second boot does nothing. This is why there is no "set up the database"
step: the application does it, identically, every time, on every machine. That
is a thing worth being able to explain in an interview.

---

## Part 4 — Redis, on Upstash

**What Redis is doing here:** it is the scratchpad. Three jobs — caching the
model's answers for 24 hours so repeats are free, rate-limiting so one noisy tenant
cannot drain your credit, and remembering which agent got the last ticket for
round-robin assignment.

It is deliberately non-essential. If Redis dies the app keeps working, just
more expensively. That is a design choice, not an accident.

> **Already done.** Database `Triage` exists on Upstash in `ap-southeast-1`,
> the same region as Neon. The values Render needs are in
> `backend/.env.upstash`, gitignored.

> **Use the TCP credentials, not the REST ones.** Upstash's console pushes
> `UPSTASH_REDIS_REST_URL` / `_REST_TOKEN` and an `@upstash/redis` JavaScript
> client. That is for JS apps. Spring Data Redis speaks the Redis TCP protocol
> through Lettuce, so what it needs is host, port 6379, password and TLS — the
> `redis-cli --tls` line in the console. The password is the same string as the
> REST token.

> **If port 6379 is refused from your laptop, that is your ISP.** Many consumer
> ISPs block the Redis port outbound. It does not affect Render, whose network
> is unrestricted. You can still confirm the database is alive over HTTPS:
>
> ```bash
> curl -H "Authorization: Bearer $REDIS_PASSWORD" https://$REDIS_HOST/ping
> # {"result":"PONG"}
> ```
>
> The real proof is `/actuator/health` returning `UP` once Render is deployed:
> that health check covers Redis.

1. **<https://upstash.com>** → sign up with GitHub.
2. **Create Database** → Redis.
   - Name: `triage`
   - Region: the same one you picked for Neon, if offered.
   - Type: **Regional** (free). Not Global.
3. On the database page, find the **Endpoint** block. You need three things:

   ```
   REDIS_HOST=cool-name-12345.upstash.io
   REDIS_PORT=6379
   REDIS_PASSWORD=AaBbCc...the long one...
   ```

   The password is hidden behind a reveal toggle. Port 6379 is the standard
   Redis port — if Upstash shows a different one, use theirs.
4. **`REDIS_SSL=true`** is already set for you in `render.yaml`. Upstash refuses
   unencrypted connections, and the error if you get this wrong is an unhelpful
   timeout.

---

## Part 5 — The backend, on Render

This is the big one. Render will take your repo, build the Docker image, and
run it on a public URL.

### What Docker is, in one paragraph

Your backend needs Java 17, Maven, a specific set of libraries, and a specific
startup command. Setting that up on a fresh server by hand is slow and
error-prone. `backend/Dockerfile` is a recipe that describes it exactly:
"start from a machine with Java 17, copy these files in, run `mvn package`,
then run the jar". Docker follows the recipe and produces an **image** — a
frozen, complete machine. That image runs identically on your Mac, on Render,
and on anything else. "Works on my machine" stops being a sentence anyone needs
to say.

### Deploying it

1. **<https://render.com>** → **Sign up with GitHub**. Authorize it to read
   your repositories.
2. Dashboard → **New +** → **Blueprint**.
   - "Blueprint" means: read `render.yaml` from the repo and set everything up
     from it. The alternative is clicking twenty fields by hand. The file is
     already in your repo.
3. Connect the repo `Priyansh-Sikka/triage`. Branch `main`.
4. Render reads `render.yaml`, sees one service called `triage-backend`, and
   shows you a list of environment variables it needs you to fill in. These are
   every variable marked `sync: false` — "do not read this from the file, ask
   the human", which is exactly how a secret should be handled.

   Fill in what you have so far:

   | Variable | Value |
   | --- | --- |
   | `LLM_API_KEY` | your `AIza...` key from AI Studio |
   | `DB_URL` | from `backend/.env.neon`, without the quotes |
   | `DB_USER` | from `backend/.env.neon` |
   | `DB_PASSWORD` | from `backend/.env.neon` |
   | `DB_POOL_SIZE` | `5` |
   | `REDIS_HOST` | from `backend/.env.upstash` |
   | `REDIS_PASSWORD` | from `backend/.env.upstash` |
   | `REDIS_SSL` | `true` |
   | `DASHBOARD_ORIGIN` | **leave blank for now** — Part 6 creates it |
   | `TRIAGE_ALERT_EMAIL` | your own email, for SLA breach alerts |
   | `MAIL_*` | leave blank for now — Part 7 |

5. **Apply / Create**. Now wait. The first build is 5–10 minutes because Maven
   downloads the entire internet. Watch the log. You want to end on:

   ```
   Started TriageApplication in 12.4 seconds
   ==> Your service is live 🎉
   ```

6. Copy your backend URL: `https://triage-backend-xxxx.onrender.com`.

7. Check it:

   ```bash
   curl https://triage-backend-xxxx.onrender.com/actuator/health
   ```

   `{"status":"UP"}` means the backend is running **and** it reached Neon and
   Upstash. One command proves three boxes.

### Two things about Render's free plan

- **It sleeps after 15 minutes of no traffic.** The next request takes 30–60
  seconds to wake it. This is normal and not a bug in your code. If you are
  showing someone, open the page a minute early. Say so if it happens —
  "that's the free tier spinning up" is a fine sentence.
- **Every push to `main` redeploys automatically.** Render watches GitHub. You
  push, it builds, it swaps. That is continuous deployment, and you now have it.

---

## Part 6 — The dashboard, on Vercel

1. **<https://vercel.com>** → Sign up with GitHub.
2. **Add New** → **Project** → import `Priyansh-Sikka/triage`.
3. **Root Directory** — click Edit and set it to **`frontend`**. This matters:
   your repo has backend and frontend side by side, and Vercel defaults to the
   top level, where there is no `package.json`. It will fail confusingly if you
   skip this.
4. Framework Preset should auto-detect **Next.js**. Leave the build commands
   alone.
5. **Environment Variables** — add two:

   ```
   NEXT_PUBLIC_API_URL=https://triage-backend-xxxx.onrender.com
   NEXT_PUBLIC_TENANT_ID=default
   ```

   No trailing slash on the URL.

   > `NEXT_PUBLIC_` is not decoration. Next.js only ships a variable to the
   > browser if the name starts with that prefix — it is a deliberate guard so
   > you cannot leak a database password into a web page by mistake. It also
   > means these are baked in **at build time**: changing one requires a
   > redeploy, not a restart.

6. **Deploy.** This one takes about a minute.
7. Copy your URL: `https://triage-xxxx.vercel.app`.

---

## Part 7 — Connecting the two halves

Open the Vercel URL now and the dashboard loads but shows no data, and the
browser console says something about CORS. This is correct, and it is the most
instructive failure in the whole process.

**Why:** browsers refuse to let a page from `triage.vercel.app` read data from
`triage-backend.onrender.com` unless the backend explicitly says that origin is
allowed. Without it, any website you visited could quietly read your bank's
API using your logged-in session. The browser blocks it by default; the server
has to opt in.

**Fix:** Render dashboard → your service → **Environment** → set

```
DASHBOARD_ORIGIN=https://triage-xxxx.vercel.app
```

Save. Render restarts the service. Reload the dashboard — data appears.

That is the last wire. The system is live.

---

## Part 8 — Real email

Two separate things, both optional, and they are not the same:

**Sending (alerts out).** When an SLA is about to breach, the backend emails
the assigned agent. Locally that mail goes to Mailhog. In production it needs a
real relay, because cloud hosts block outbound mail ports to stop spammers.

Sign up at **<https://brevo.com>** (free: 300 emails/day), go to SMTP & API →
SMTP, and put these on Render:

```
MAIL_HOST=smtp-relay.brevo.com
MAIL_PORT=587
MAIL_USER=<the login Brevo shows you>
MAIL_PASSWORD=<the SMTP key — not your Brevo account password>
MAIL_AUTH=true
MAIL_TLS=true
TRIAGE_ALERT_EMAIL=sikkapriyansh79@gmail.com
```

**Receiving (tickets in).** That is the IMAP poller reading your Gmail
`Triage` label, set up in `backend/.env`. You can run it in production too by
setting the same `MAILBOX_*` variables on Render — but think first: the
deployed copy would then read the same mailbox as your laptop, and whichever
one polls first marks the message read and wins. Pick one. For a demo, keep
the poller local and let the deployed copy take tickets over the HTTP API.

---

## Part 9 — Proving it works

```bash
BASE=https://triage-backend-xxxx.onrender.com

# 1. alive, and talking to Neon and Upstash
curl -s $BASE/actuator/health

# 2. file a ticket through the API
curl -s -X POST $BASE/api/v1/ingest \
  -H 'Content-Type: application/json' -H 'X-Tenant-Id: default' \
  -d '{"content":"Checkout has been down for 20 minutes, we are losing orders","plan":"ENTERPRISE"}'

# 3. see it on the dashboard
open https://triage-xxxx.vercel.app
```

If step 2 comes back with a priority of P1 or P2 and a reason written in
English, every single box in the diagram is working: Vercel served the page,
Render ran the code, Neon stored the row, Upstash cached the answer, and
Gemini did the thinking.

Also open `$BASE/swagger-ui.html` — that is auto-generated API documentation
for every endpoint, and it is a good thing to be able to point at.

---

## Part 10 — Putting it on your résumé

Put **two** links, not one:

- **Live demo:** `https://triage-xxxx.vercel.app`
- **Code:** `https://github.com/Priyansh-Sikka/triage`

Most people only have the second. The first is what makes someone stop.

Before you share it:

1. Open the demo in a private window. If it needs a login you forgot about, a
   recruiter will not get past it.
2. Make sure there are tickets on it. An empty dashboard looks broken. Run the
   seed script so it opens with real-looking data, a grouped incident and a
   breached SLA.
3. Add the sleep warning to your README: *"hosted on a free tier — the first
   load may take 30 seconds while the backend wakes."* Explaining a limitation
   beats having someone assume it is broken.
4. Re-read the README's own first paragraph. It is the first thing anyone
   reads and it should say what the thing does in two sentences.

---

## When something goes wrong

| What you see | What it means |
| --- | --- |
| Render build fails on `mvn` | Usually a Maven Central rate limit. Hit "Manual Deploy" again. |
| `relation "ticket" does not exist` | Flyway could not run. Your `DB_URL` is wrong, or missing `?sslmode=require`. |
| `API key not valid` / `429` | Wrong key, or you hit the free-tier rate limit. Check <https://aistudio.google.com/rate-limit>. |
| Backend logs `Connection refused` to Redis | `REDIS_SSL` is not `true`, or the password is wrong. |
| Dashboard loads but is empty, console says CORS | Part 7. `DASHBOARD_ORIGIN` is unset or has a trailing slash. |
| Vercel build fails, "no package.json" | Root Directory is not set to `frontend`. |
| First request takes 50 seconds | Free tier waking up. Not a bug. |

Logs are where the answer is, every time: Render → your service → **Logs**.
Read from the bottom. The first line with `ERROR` or `Caused by:` is the one
that matters; everything below it is consequence.
