# Bag of Holding (DnD Companion)

A companion app for in-person tabletop sessions: character sheets, items with GM-revealable secrets, a campaign journal, and a live session mode (party HP and conditions, combat tracker, loot, recap). Not a virtual tabletop.

Two people work on this, Sheldon (product) and Alex (lead dev, repo owner), often each with their own Claude. **Claude sessions don't share memory**, so anything another person or session needs to know goes in GitHub: issues, PRs, `docs/`. Never leave it only in a chat.

## Repo layout

- `DndServer/`: ASP.NET Core API (net6.0) on SQL Server. Controllers in `Controllers/`, SQL in `Dal/` (raw `SqlCommand`), models per feature folder (`Session/`, `Prep/`, `Inventory/`, ...).
- `DndApplication/`: Android app, Kotlin and Jetpack Compose, package `com.tudorEnterprises.bagofholding`. Retrofit (`interfaces/`, `networking/`), a Room cache (`dataStorage/`), screens in `ui/screens/`.
- `SQL/`: schema scripts. **`SQL/run-order.txt` is the authoritative order**; see `SQL/README.md`.
- `tests/e2e/`: end-to-end API tests (Python) run against a real SQL Server in Docker. See `tests/README.md`.
- `docs/`: `decisions.md` (product and technical decisions so far; read it before designing anything), `app-test-script.md` (manual test script for the app on a device), design notes and plans (for example `srd-plan.md`).
- `Postman/`: API collection with a request for every endpoint; add or change the request when you add or change an endpoint. See its `README.md`.
- `Portal/`: static web portal (sign-in, landing page, account deletion for Google Play), deployed as its own IIS application at `/portal`. Uses only existing API endpoints. See its `README.md`.

## How work is coordinated

1. **Every piece of work has a GitHub issue.** Before starting, check the issue isn't assigned or already has an open PR (`gh issue view N`, `gh pr list`). If there's no issue, create one.
2. **Claim it:** assign the issue to your GitHub user and comment "Starting on this" with your plan in a few lines. If you stop partway, comment where you got to.
3. **Branch from the latest `Main`:** `feature/<issue#>-short-name` (or `fix/...`, `chore/...`).
4. **Open a draft PR early** (target **`Main`**), with "Closes #N" in the body. That's the visible "work in progress" signal.
5. **Avoid stacked PRs.** If one PR must build on another, say so at the top of the PR, and **delete each branch when it's merged** so GitHub moves the next PR onto `Main`. (In Dec 2026, stacked PRs merged within a minute of each other landed in feature branches instead of `Develop` and needed #116 to recover.)
6. **Never push to someone else's branch or PR without asking them first,** even to fix a conflict. Suggest the fix on the PR instead.
7. **Discussions and drafts** go in the issue's comments, or in a `docs/` file through a draft PR. Decisions that set a rule go in `docs/decisions.md`.
8. **Keep PRs small and focused.** Merge the latest `Main` into your branch (don't rebase shared branches) before asking for review.

## Building and testing (run before every PR)

```bash
# Server
dotnet build DndServer/DndServer.csproj

# End-to-end API tests: starts SQL Server in Docker, builds the DB from SQL/run-order.txt, runs the API, runs every suite
tests/e2e/run.sh

# App (needs ANDROID_HOME pointing at an SDK with platform 36)
cd DndApplication && ./gradlew :app:assembleDebug :app:testDebugUnitTest
```

- **Every PR into `Main` runs these automatically** (`.github/workflows/pr-checks.yml`): the API build and e2e tests, the app build and unit tests, and the portal browser test. Each runs only when the PR changes that part. They use no secrets and deploy nothing. Don't merge while "All checks" is red.
- New server behaviour gets an end-to-end test in `tests/e2e/`. New pure app logic gets a JVM unit test in `app/src/test/`.
- In the PR description, say what you tested **and what you didn't**. In particular, say whether you saw the screens on a device: cloud sessions have no emulator.
- **On a device:** `docs/app-test-script.md` is the manual test script (a smoke pass plus checks per area, each with an ID). Name the checks you ran in the PR, and add checks for new features in the same PR.

## Conventions

- **Authorization on every endpoint:** check the token matches `userId` (`ClaimValidator.validateClaimUser`), then check the user may act on that campaign, character or item (`Dal/AccessSql.cs`: `IsCampaignOwner`, `IsCampaignMember`, `OwnsCharacter`, `IsDmOfCharacter`). Return 403 when denied. Never trust a `userId` from the request alone.
- **GM-only information never leaves the server for players:** unrevealed item sections (and whether an item has any), monster HP and AC, the GM's session log, other people's private journal entries. Filter on the server, not in the UI.
- **SQL:** always parameterised; multi-step writes in a transaction (`SET XACT_ABORT ON` or `SqlTransaction`); access checks fail closed. Schema changes are new re-runnable scripts added to the end of `SQL/run-order.txt` and to the table in `SQL/README.md`. Say in the PR which scripts production needs.
- **Live session HP changes are deltas, not totals** (see `docs/decisions.md`).
- **App:** Gson model fields that the server may omit are nullable or defaulted. When a Room entity changes, bump that database's `version` (all use `fallbackToDestructiveMigration`). Live screens refresh through `LiveUpdates.keepFresh` (SignalR "changed" notifications, polling at `LIVE_SLOW_POLL_MS` while connected and `LIVE_POLL_MS` otherwise; #138). Build screens from `ui/components` (cards, buttons, headers, fields) and the theme (`AppColors`, `HeadingStyle`); no one-off colours (#170).
- **Wording:** "GM" / "Game Master" in everything users see (app, server messages, portal, store listing), never "DM" / "Dungeon Master" (#166). Existing code names (`DungeonMasterLandingScreen`, `isDm`, `IsDmOfCharacter`, `UserRole.DUNGEON_MASTER`, columns) stay as they are. Plain, friendly UI text.
- **Secrets:** never commit passwords, keys or tokens. The JWT key and SQL password come from configuration (GitHub secrets `JWT_SIGNING_KEY` and `SQL_PASS` on deploy, user-secrets or env vars locally); see `docs/server-secrets.md`.
- **Rules content (SRD):** CC-BY-4.0, needs attribution; don't use "D&D" or "Dungeons & Dragons" in the app name. See `docs/srd-plan.md`.

## Deploying

**Releases run only from tags on `Main`** (#164); merging a PR deploys nothing. Each part has its own tag prefix:

| Tag | Workflow | Does |
|---|---|---|
| `api_v*` | `Publish-Dnd-server.yml` | Publishes the API, writes the `JWT_SIGNING_KEY` and `SQL_PASS` secrets into `appsettings.json`, deploys to IIS. |
| `api_uat_v*` | `Publish-Dnd-server.yml` | The same as `api_v*`, deployed to the UAT server (`uat.tudor-enterprises.com`), with `Sql:DataSource` set to UAT's own SQL Server (#206). |
| `app_v*` | `android-sign-release.yml` | Builds and signs the release AAB (for Google Play) and APK (for sideloading) with the upload key, as artifacts. Use the app's `versionName` as the version, and raise `versionCode` for every Play upload. |
| `app_uat_v*` | `android-sign-release.yml` | Instead of the AAB and release APK: a signed APK of the `uat` build type: talks to the UAT API and installs next to the store app as "Bag Of Holding UAT". |
| `portal_v*` | `deploy-portal.yml` | Deploys `Portal/site` to `/portal`. |
| `portal_uat_v*` | `deploy-portal.yml` | The same as `portal_v*`, deployed to the UAT server; the UAT portal calls UAT's own API (#213). |

```bash
git tag api_v1.0.0 origin/Main && git push origin api_v1.0.0
```

- Only Alex creates release tags. Claude sessions never push tags unless asked to in that conversation.
- **Run any new `SQL/` scripts on production before pushing an `api_v*` tag** (on UAT's database before an `api_uat_v*` tag): the manual **Install or update the database** workflow (`install-database.yml`) runs `SQL/InstallFreshDatabase.sql` there over WinRM.
- Each build's API address is in `DndApplication/environments.properties`; the app reads it as `BuildConfig.API_BASE_URL`.
- Deploy jobs run in the GitHub environments `production` and `uat`. They use the repository secrets for now; a secret with the same name saved on an environment overrides it there.
- A deploy refuses a tag whose commit isn't on `Main`. A manual run (Actions → Run workflow) must pick a tag under "Use workflow from".
