#!/usr/bin/env bash
# Start everything needed to see Triage working on localhost.
#
#   ./scripts/dev.sh
#
# Reads secrets from backend/.env if it exists (that file is gitignored).
# Stop everything with Ctrl-C; the containers keep running until you run
# `docker compose down`.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

say()  { printf '\n\033[1;36m==>\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m !\033[0m %s\n' "$*"; }
die()  { printf '\033[1;31m x\033[0m %s\n' "$*" >&2; exit 1; }

# ---------------------------------------------------------------- secrets --
if [[ -f backend/.env ]]; then
  say "Loading backend/.env"
  set -a; # shellcheck disable=SC1091
  source backend/.env; set +a
else
  warn "No backend/.env found. Copy backend/.env.example and add your key."
fi

if [[ -z "${ANTHROPIC_API_KEY:-}" ]]; then
  warn "ANTHROPIC_API_KEY is not set."
  warn "The app still runs: messages are stored, given a deadline and routed,"
  warn "but every one is parked at P3 'needs review' instead of being scored."
fi

# ------------------------------------------------------------ build tools --
command -v docker >/dev/null || die "Docker is not installed."
docker info >/dev/null 2>&1 || die "Docker is installed but not running. Start Docker Desktop."
command -v mvn >/dev/null || die "Maven is not installed (brew install maven)."
command -v node >/dev/null || die "Node is not installed (brew install node)."

JAVA_MAJOR="$(java -version 2>&1 | head -1 | sed -E 's/.*"([0-9]+).*/\1/')"
if [[ "$JAVA_MAJOR" != "17" ]]; then
  for candidate in /opt/homebrew/Cellar/openjdk@17/*/libexec/openjdk.jdk/Contents/Home \
                   /usr/lib/jvm/java-17-openjdk*; do
    [[ -d "$candidate" ]] && { export JAVA_HOME="$candidate"; break; }
  done
  [[ -d "${JAVA_HOME:-}" ]] || die "Java 17 is required; found $JAVA_MAJOR."
  say "Using Java 17 at $JAVA_HOME"
fi

# ----------------------------------------------------------- dependencies --
say "Starting Postgres, Redis and Mailhog"
docker compose up -d
printf '    waiting for Postgres '
for _ in $(seq 1 30); do
  if docker compose exec -T postgres pg_isready -U triage >/dev/null 2>&1; then
    printf ' ready\n'; break
  fi
  printf '.'; sleep 1
done

# --------------------------------------------------------------- backend --
say "Starting the backend on :8080"
( cd backend && mvn -q spring-boot:run ) &
BACKEND_PID=$!

printf '    waiting for the API '
for _ in $(seq 1 60); do
  if curl -fsS http://localhost:8080/actuator/health >/dev/null 2>&1; then
    printf ' ready\n'; break
  fi
  kill -0 "$BACKEND_PID" 2>/dev/null || die "The backend exited. Scroll up for the error."
  printf '.'; sleep 2
done

# -------------------------------------------------------------- frontend --
if [[ ! -d frontend/node_modules ]]; then
  say "Installing dashboard dependencies (first run only)"
  ( cd frontend && npm install --no-audit --no-fund )
fi
[[ -f frontend/.env.local ]] || cp frontend/.env.local.example frontend/.env.local

say "Starting the dashboard on :3000"
( cd frontend && npm run dev ) &
FRONTEND_PID=$!

cleanup() {
  echo
  say "Stopping the backend and dashboard (containers are still running)"
  kill "$BACKEND_PID" "$FRONTEND_PID" 2>/dev/null || true
  wait 2>/dev/null || true
  echo "    docker compose down   # to stop Postgres, Redis and Mailhog too"
}
trap cleanup INT TERM

sleep 4
cat <<BANNER

  ────────────────────────────────────────────────────────────
   Dashboard    http://localhost:3000
   API docs     http://localhost:8080/swagger-ui.html
   Mailhog      http://localhost:8025        (every alert lands here)
  ────────────────────────────────────────────────────────────

   Press "Simulate outage" on the dashboard to fill it in one click,
   or send a message by hand:

     curl -X POST http://localhost:8080/api/v1/ingest \\
       -H 'Content-Type: application/json' \\
       -d '{"content":"Checkout is down, customers cannot pay!",
            "plan":"ENTERPRISE"}'

   Ctrl-C to stop.

BANNER

wait "$BACKEND_PID" "$FRONTEND_PID"
