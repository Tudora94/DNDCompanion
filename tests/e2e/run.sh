#!/usr/bin/env bash
# End-to-end API tests: SQL Server in Docker -> fresh DndDb from SQL/InstallFreshDatabase.sql -> API on :5099 -> every tests/e2e/test_*.py.
#
# Needs: docker, the .NET 10 SDK (the project targets net10.0; DOTNET_ROLL_FORWARD=Major lets a newer runtime run it), python3.
# Designed for Linux (including Claude Code cloud sessions and the GitHub Actions PR checks). The container uses host
# networking and the API connects to it at localhost (Sql:DataSource) with the db_owner login the install script creates.
# Each run makes its own random SQL password and JWT key and passes them to the API as environment variables; nothing
# secret is committed.
#
# Usage: tests/e2e/run.sh [test_name ...]   e.g. tests/e2e/run.sh combat prep   (default: all)
# Env:   KEEP_RUNNING=1 leaves the API running afterwards; DND_API_PORT (default 5099); SA_PASSWORD for the container.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
PORT="${DND_API_PORT:-5099}"
SA_PASSWORD="${SA_PASSWORD:-E2e!Test-Passw0rd}"
CONTAINER=dnd-e2e-sql
# Throwaway secrets for this run only (alphanumeric, so they need no quoting in SQL).
API_SQL_PASSWORD="E2e$(python3 -c 'import secrets; print(secrets.token_hex(16))')"
API_JWT_KEY="$(python3 -c 'import secrets; print(secrets.token_hex(64))')"
WORK="$(mktemp -d)"
API_PID=""

cleanup() {
  if [[ -n "$API_PID" && -z "${KEEP_RUNNING:-}" ]]; then kill "$API_PID" 2>/dev/null || true; fi
  [[ -n "${KEEP_WORK:-}" ]] && echo "Work dir kept: $WORK" || rm -rf "$WORK"
}
trap cleanup EXIT

sqlcmd() { docker exec -i "$CONTAINER" /opt/mssql-tools18/bin/sqlcmd -C -S localhost -U sa -P "$SA_PASSWORD" -b "$@"; }

echo "== SQL Server"
if ! docker info >/dev/null 2>&1; then
  echo "Docker isn't running. Start it (e.g. 'sudo dockerd &') and retry." >&2; exit 1
fi
if ! docker ps -a --format '{{.Names}}' | grep -qx "$CONTAINER"; then
  docker run -d --name "$CONTAINER" --network host -e ACCEPT_EULA=Y -e "MSSQL_SA_PASSWORD=$SA_PASSWORD" \
    mcr.microsoft.com/mssql/server:2022-latest >/dev/null
fi
docker start "$CONTAINER" >/dev/null
for i in $(seq 1 90); do sqlcmd -Q "SELECT 1" >/dev/null 2>&1 && break; sleep 1; [[ $i == 90 ]] && { echo "SQL Server didn't start" >&2; exit 1; }; done

echo "== Fresh DndDb from SQL/InstallFreshDatabase.sql"
# The install script is generated from SQL/run-order.txt (#193); fail if someone changed a script without regenerating it.
python3 "$ROOT/tools/sql/build_install_script.py" --check
# Start from nothing, as on a new server: no database and no API login, so the install script's db_owner-only login
# (not CreateServerUser.sql's sysadmin one) is what the API runs against.
sqlcmd -Q "IF DB_ID('DndDb') IS NOT NULL BEGIN ALTER DATABASE DndDb SET SINGLE_USER WITH ROLLBACK IMMEDIATE; DROP DATABASE DndDb END; IF SUSER_ID('DnDLogin') IS NOT NULL DROP LOGIN [DnDLogin]" >/dev/null
sqlcmd -v SqlPassword="$API_SQL_PASSWORD" < "$ROOT/SQL/InstallFreshDatabase.sql" > "$WORK/install.log" 2>&1 || { cat "$WORK/install.log" >&2; echo "FAILED: SQL/InstallFreshDatabase.sql" >&2; exit 1; }
grep '^Running ' "$WORK/install.log" | sed 's/^Running /   /'
# Re-runnable: a second run on the installed database must succeed too.
sqlcmd -v SqlPassword="$API_SQL_PASSWORD" < "$ROOT/SQL/InstallFreshDatabase.sql" > "$WORK/install2.log" 2>&1 || { cat "$WORK/install2.log" >&2; echo "FAILED: second run of SQL/InstallFreshDatabase.sql" >&2; exit 1; }
echo "   (re-run OK)"

echo "== API on :$PORT"
dotnet build "$ROOT/DndServer/DndServer.csproj" -nologo -v q -o "$WORK/api" >/dev/null
# Without its secrets the API must refuse to start (#124), naming the missing setting.
refuses() {
  local expect="$1" out; shift
  if out="$(cd "$WORK/api" && env -u AppSettings__Token -u Sql__Password "$@" DOTNET_ROLL_FORWARD=Major \
      ASPNETCORE_URLS="http://localhost:$PORT" timeout 60 dotnet DndServer.dll 2>&1)"; then return 1; fi
  echo "$out" | grep -q "$expect"
}
refuses "AppSettings:Token" || { echo "API started without AppSettings:Token" >&2; exit 1; }
refuses "Sql:Password" AppSettings__Token="$API_JWT_KEY" || { echo "API started without Sql:Password" >&2; exit 1; }
echo "   refuses to start without AppSettings:Token or Sql:Password"
# A SQL connection that can't open is written to the log file with the real reason (#197), not swallowed.
BAD_PORT=$((PORT + 1))
( cd "$WORK/api" && DOTNET_ROLL_FORWARD=Major ASPNETCORE_URLS="http://localhost:$BAD_PORT" Sql__DataSource=localhost \
    Sql__Password="wrong-$API_SQL_PASSWORD" AppSettings__Token="$API_JWT_KEY" Logging__File__PathFormat="$WORK/badlogs/api-{Date}.log" \
    exec dotnet DndServer.dll ) > "$WORK/bad-api.log" 2>&1 &
BAD_PID=$!
for i in $(seq 1 60); do curl -s -o /dev/null "http://localhost:$BAD_PORT/api/Auth/Login" && break; sleep 1; done
curl -s -o /dev/null -X POST -H 'Content-Type: application/json' -d '{"username":"nobody","password":"x"}' "http://localhost:$BAD_PORT/api/Auth/Login" || true
# A signed-in request whose user lookup fails is logged too, not just answered "Invalid user".
BAD_TOKEN="$(python3 -I - "$API_JWT_KEY" <<'PY'
import base64, hashlib, hmac, json, sys, time
b64 = lambda b: base64.urlsafe_b64encode(b).rstrip(b"=").decode()
head = b64(json.dumps({"alg": "HS512", "typ": "JWT"}).encode())
body = b64(json.dumps({"http://schemas.xmlsoap.org/ws/2005/05/identity/claims/name": "nobody", "exp": int(time.time()) + 600}).encode())
sig = b64(hmac.new(sys.argv[1].encode(), f"{head}.{body}".encode(), hashlib.sha512).digest())
print(f"{head}.{body}.{sig}")
PY
)"
curl -s -o /dev/null -H "Authorization: Bearer $BAD_TOKEN" "http://localhost:$BAD_PORT/api/Rules/GetRules/1/srd-5.2.1" || true
# Sign-in is rate-limited per client IP (#253): with the default limit (10 a minute), a burst of attempts gets 429.
limited=0
for i in $(seq 1 12); do
  code="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' -d '{"username":"nobody","password":"x"}' "http://localhost:$BAD_PORT/api/Auth/Login" || true)"
  [[ "$code" == 429 ]] && limited=1
done
sleep 2; kill "$BAD_PID" 2>/dev/null || true; wait "$BAD_PID" 2>/dev/null || true
[[ $limited == 1 ]] || { echo "A burst of sign-in attempts was never answered 429" >&2; exit 1; }
echo "   rate-limits sign-in attempts (429 after the default 10 a minute)"
grep -Eq "Couldn't open a SQL connection to \"?localhost" "$WORK"/badlogs/api-*.log && grep -q "Login failed for user 'DnDLogin'" "$WORK"/badlogs/api-*.log \
  && grep -Eq "\[ERR\] \"?ClaimValidator\"?\.\"?validateClaimUser\"? failed" "$WORK"/badlogs/api-*.log \
  || { cat "$WORK"/badlogs/api-*.log "$WORK/bad-api.log" 2>/dev/null; echo "A SQL login failure wasn't written to the log file" >&2; exit 1; }
echo "   logs a SQL connection failure, with the reason, and the failed lookups it causes, to the log file"
( cd "$WORK/api" && DOTNET_ROLL_FORWARD=Major ASPNETCORE_URLS="http://localhost:$PORT" \
    Sql__DataSource=localhost Sql__Password="$API_SQL_PASSWORD" AppSettings__Token="$API_JWT_KEY" \
    Auth__RateLimit__PermitLimit=1000000 \
    Logging__File__PathFormat="$WORK/logs/api-{Date}.log" exec dotnet DndServer.dll ) > "$WORK/api.log" 2>&1 &
API_PID=$!
for i in $(seq 1 60); do curl -s -o /dev/null "http://localhost:$PORT/api/Auth/Login" && break; sleep 1; [[ $i == 60 ]] && { cat "$WORK/api.log"; echo "API didn't start" >&2; exit 1; }; done

# A user whose password is still stored the pre-#253 way (HMAC-SHA512, the salt as the key), for test_passwords.py.
LEGACY_SQL="$(python3 -I - <<'PY'
import hashlib, hmac, secrets
salt = secrets.token_bytes(128)
digest = hmac.new(salt, b"Legacy-pw-1", hashlib.sha512).digest()
print("IF NOT EXISTS (SELECT 1 FROM DndDb.dbo.Users WHERE username = 'e2elegacy') "
      f"INSERT INTO DndDb.dbo.Users (username, Hash, Salt) VALUES ('e2elegacy', 0x{digest.hex()}, 0x{salt.hex()})")
PY
)"
sqlcmd -Q "$LEGACY_SQL" >/dev/null

echo "== Tests"
cd "$ROOT/tests/e2e"
if [[ $# -gt 0 ]]; then suites=("$@"); else suites=(); for f in test_*.py; do n="${f#test_}"; suites+=("${n%.py}"); done; fi
failed=()
for s in "${suites[@]}"; do
  if out="$(python3 -I "test_$s.py" "http://localhost:$PORT" 2>&1)"; then
    echo "PASS  $s: $(echo "$out" | tail -1)"
  else
    echo "FAIL  $s: $(echo "$out" | tail -1)"; echo "$out" | grep -E "^FAIL|Error|Traceback" | head -20 | sed 's/^/        /'
    failed+=("$s")
  fi
done
[[ -n "${KEEP_RUNNING:-}" ]] && echo "API still running on :$PORT (pid $API_PID)"
# Every caught database failure is logged (#197). Show any here, before a failure exits, since they're
# usually the reason a check failed.
if grep -q "\[ERR\]" "$WORK"/logs/api-*.log; then
  echo "Errors the API logged during the run (a clean run has none; they often explain a failed check):"
  grep -h -A2 "\[ERR\]" "$WORK"/logs/api-*.log | cut -c1-300 | head -40 | sed 's/^/   /'
fi
if grep -q "deadlock victim" "$WORK"/logs/api-*.log; then
  echo "Deadlocks the API retried (#199): $(grep -c "deadlock victim" "$WORK"/logs/api-*.log | awk -F: '{n += $NF} END {print n}')"
fi
if [[ ${#failed[@]} -gt 0 ]]; then echo "Failed: ${failed[*]}"; exit 1; fi
# Signing in replaced the old-style hash with PBKDF2 (#253): 37 bytes (format, iterations, key) instead of 64.
if [[ " ${suites[*]} " == *" passwords "* ]]; then
  len="$(sqlcmd -h -1 -W -Q "SET NOCOUNT ON; SELECT DATALENGTH(Hash) FROM DndDb.dbo.Users WHERE username = 'e2elegacy'" | tr -d '[:space:]')"
  [[ "$len" == 37 ]] || { echo "The old-style password hash wasn't upgraded on sign-in (Hash is $len bytes)" >&2; exit 1; }
  echo "Old-style password hash upgraded to PBKDF2 on sign-in."
fi
# Real-time connections (#138) log the transport they use (how we see whether IIS WebSockets works), and tokens never
# appear in the log, since apps send them in the Authorization header rather than the query string.
if [[ " ${suites[*]} " == *" live_hub "* ]]; then
  grep -Eq "Live connection .* over \"?LongPolling" "$WORK"/logs/api-*.log \
    || { echo "The API didn't log the transport of a real-time connection" >&2; exit 1; }
  ! grep -q "access_token" "$WORK"/logs/api-*.log || { echo "A token appeared in the API's log file" >&2; exit 1; }
  echo "Real-time connections logged with their transport, and no tokens in the log."
fi
# The log file has the startup line and one line per request (#197).
grep -Eq "API starting. SQL server: \"?localhost" "$WORK"/logs/api-*.log && grep -q "Request finished" "$WORK"/logs/api-*.log \
  || { echo "The API's log file is missing or incomplete" >&2; exit 1; }
echo "Log file written: startup and requests."
echo "All suites passed."
