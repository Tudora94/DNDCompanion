# Tests

## End-to-end API tests (`tests/e2e/`)

Each `test_*.py` registers its own throwaway users and campaigns through the real API and checks behaviour, especially **who may do what** (DM, player, outsider) and **what players must never see**. They need a running API and SQL Server, so run them with the runner:

```bash
tests/e2e/run.sh                 # everything
tests/e2e/run.sh combat prep     # just these suites
KEEP_RUNNING=1 tests/e2e/run.sh  # leave the API up on :5099 afterwards, to poke at it
```

The runner:
1. starts SQL Server 2022 in Docker (container `dnd-e2e-sql`, host networking)
2. drops and rebuilds `DndDb` from `SQL/run-order.txt`
3. builds the API, checks it refuses to start without its JWT key or SQL password, then starts it on port 5099 with random ones made for this run
4. runs the suites and exits non-zero if any check fails

The first run downloads the SQL Server image (about 1.5 GB). After that a full run takes about 1–2 minutes.

**Requirements:** Docker, the .NET 10 SDK (the API targets net10.0), Python 3 (standard library only). Linux, including Claude Code cloud sessions and GitHub Actions. On Windows, use WSL2. The container uses host networking and the API connects to it at `localhost`.

**On every PR:** `.github/workflows/pr-checks.yml` runs this suite (when the PR changes `DndServer/`, `SQL/` or `tests/e2e/`), the app's build and unit tests, and the portal's browser test. See `CLAUDE.md`.

| Suite | Covers | Checks |
|---|---|---|
| `authz` | Campaign and inventory access rules (#108) | 23 |
| `sections` | Item types and secret sections, server-side filtering (#109) | 24 |
| `sheet` | Character sheets, validation, DM read-only access, party summary (#110) | 21 |
| `journal` | Journal visibility, author-only edits, campaign delete (#111) | 23 |
| `session` | Live sessions: HP deltas and merging, concurrency, items, pop-ups, rests, recap (#112) | 45 |
| `combat` | Encounters, initiative, turns, hidden monster HP, combat log (#113) | 39 |
| `prep` | Prepared encounters, loot bundles, give-to-campaign, reveal pop-ups (#114) | 31 |
| `tokens` | Only tokens signed with the configured key are accepted: another key, a changed payload or `alg: none` get 401 (#124) | 6 |
| `passwords` | PBKDF2 for new passwords; an old HMAC-SHA512 account still signs in and is upgraded (run.sh seeds it and checks the upgrade). run.sh also checks sign-in is rate-limited (#253) | 9 |
| `live_hub` | Real-time hub (#138): sign-in required, only members and the GM join a campaign, live-session writes notify that campaign only, no game data in notifications. Uses SignalR's long-polling transport, so standard library only. run.sh also checks connections log their transport and no tokens reach the log | 16 |
| `usernames` | Registration refuses blank, whitespace-only, too short or long and non-ASCII usernames, and blank emails and passwords; padded usernames are stored and signed in trimmed (#248) | 20 |

**Adding tests:** copy the shape of an existing suite. Use `user()` and `call()`, and `check(label, condition)` for each assertion. Finish with the `print` and `sys.exit` lines so the runner sees failures. Give every new server feature a suite or extend one, and check permissions both ways (allowed and refused).

## App unit tests

JVM tests for pure logic and JSON parsing live in `DndApplication/app/src/test/`:

```bash
cd DndApplication && ./gradlew :app:testDebugUnitTest
```

## App screenshots

`ScreenshotTest` renders whole screens on the JVM (Robolectric and Roborazzi, no emulator) so they can be compared with the design canvas. Screens get their data from a fake server that answers with the JSON files in `app/src/test/resources/screenshots/`; nothing goes over the network. It's skipped in normal runs and in CI. To render:

```bash
cd DndApplication && ./gradlew :app:testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest*'
```

The PNGs land in `DndApplication/app/build/screenshots/`. To add a screen, add a fixture and a test that waits for some of its text before capturing.
