# Decisions log

Product and technical decisions made so far, with the reason, so they don't get re-argued and so a new session (person or Claude) knows the ground rules. Add new decisions at the top, with the date and the PR or issue.

## Product

- **The problem we're solving first is between-session admin** (remembering items, stats, handouts, what happened), then in-session flow. *(Lean canvas; Sheldon, Dec 2026)*
- **"GM" / "Game Master", not "DM" / "Dungeon Master"**, in everything users see: app text, server messages, the portal and the store listing. "Dungeon Master" is a Wizards of the Coast trademark, and the SRD says "GM". Code names that say Dm/DungeonMaster stay. Replaces "DM, not GM" (#108). *(Sheldon proposed, Alex approved, #166)*
- **An enhancement layer for in-person play, not a virtual tabletop.** No battle maps.
- **Secrets stay secret.** Players never receive: unrevealed item sections (filtered on the server, not just hidden in the UI), the fact that an item *has* secret sections, monster HP or AC (players get only Healthy, Bloodied at half or less, or Down), the DM's session log, or other players' private journal entries. *(#109, #112, #113)*
- **Handouts and party loot:** "give to everyone" gives each character their own copy, secret sections included, because items have no quantity. *(#112, #114)*
- **Physical dice first.** Players type what their dice show; the app also offers "roll here" for anyone without dice (initiative, rolls the GM asks for, death saves, healing potions). Monsters' initiative and rolled HP are rolled by the server; the GM's attack rolls by the app. *(Live session design; "Use real dice or roll here" from the #176 canvas)*
- **Undo is for the GM's most recent change only:** HP, conditions, reveals, giving items or coins, removing or revealing a combatant, an NPC's fate. Older entries stay as they are, so undo never unpicks something later changes depend on. *(#176)*
- **Rolls the GM asks for:** players see the ability and their bonus, never the DC or anyone else's result. *(#176)*
- **Death saves follow the 2024 rules:** 10 or more succeeds, a 1 counts twice, a 20 brings them back on 1 HP; three successes is stable, three failures is dead; any healing resets them. *(#176)*
- **An NPC at 0 HP is dead, knocked out or fled,** chosen by the GM. Fled leaves on 1 HP; dead marks the NPC dead. Plain monsters at 0 HP are just defeated. *(#176)*
- **Coins are whole gold pieces** for now, split evenly; the remainder goes to the party fund if it's chosen, otherwise to the first person picked. *(#176)*
- **Players enter their own initiative; the DM can type over any roll.** *(Live session design)*
- **The DM can change any attendee's HP and conditions during a live session.** Players can change their own. Between sessions the sheet is the player's alone. *(#112)*
- **The damage pad has quick 1/5/10 steps plus a typed amount.** To be settled by playtesting (#132).
- **Quick taps merge in the log:** taps on the same target by the same person within 3s (same round) are one entry; opposite taps correct it. *(#112, #113)*
- **The end-of-session recap is the story, not the arithmetic:** session start, items, conditions, knockouts, reveals, fights, rests; not each HP change. *(#112)*
- **The GM can use a tablet or a phone.** Phone: a bar along the bottom for Table, Combat, Loot and Tools, as the design canvas lays it out. Tablet: the table (or loot) beside the fight. The session log opens from the table as a sheet. *(Mockup feedback, #112/#113; canvas layout, #176)*
- **Every page follows the design canvas as closely as it can,** apart from the differences Alex asked for: no "Continue with Google", Alex's app badge, and class crests from the app's own icons. *(Sheldon, #187)*
- **The player's bottom bar is the canvas's:** Sheet, Dice, Combat and Journal, or Table, Sheet, Dice and Combat while the GM has a session running. Combat is its own page (initiative, then the turn order) and gets a dot while a fight is on. The dice tray rolls on the phone only; nothing is sent to the GM. *(#187)*
- **Tapping a character opens its sheet straight away;** there is no page in between. Joining a campaign is on the Characters list, and deleting a character is in Edit character, behind a confirmation. Every page that isn't a top-level list has a back arrow, including Dice and Combat. *(Sheldon, #187)*
- **Live session mockup:** https://claude.ai/artifact/WNqrXwoiq5zD4dNk9i7LwM
- **The app's look follows the TTRPG Companion UI Workshop canvas** (its Foundations board): plum surfaces, gold for the main action and what's selected, steel blue for allies and shared things, green for a live session, dark red for deleting; Cinzel headings and Inter body text. **Dark only:** no light theme and no Android wallpaper colours. Colours live in `ui/theme` (`AppColors`, mapped onto the Material colour scheme) and shared pieces in `ui/components`; screens use those rather than their own colours. *(Alex, #170; palette and Inter from the canvas, #176)*

## Technical

- **Live updates poll every 2s** (`LIVE_POLL_MS`) through one endpoint, `Session/GetLiveSession`. Switch to SignalR only if the playtest shows it's too slow (#138); that needs WebSockets on IIS.
- **HP changes are sent as deltas (−5, +1), never as totals,** and applied under a row lock, so simultaneous taps from the DM and a player all count. *(#112, tested with 10 concurrent requests)*
- **Authorization:** every endpoint checks the token matches the `userId` (`ClaimValidator`), **and** that the user may act on that campaign, character or item (`AccessSql`: owner, DM of the campaign, member). Denials return 403. Never trust a `userId` alone. *(#108)*
- **SQL is always parameterised, multi-step writes are transactional, and access checks fail closed** (a DB error means "no").
- **Deleting a campaign is one transaction** that removes its items, sessions, fights, prep and journal. Deleting a character clears its attendance, pop-ups and combat rows. Deleting an account cascades through both. *(#111, #112, #121)*
- **Web portal** (`Portal/`, served at `/portal`) is static HTML/JS on the same site as the API, so it needs no CORS, and it uses only the app's existing endpoints. The signed-in session (JWT, user id, username, expiry) is kept in `sessionStorage` (per tab, gone when the tab closes; never `localStorage` or cookies) and read through `Portal/site/assets/portal.js`. Moving to an HttpOnly cookie would need API changes. *(#144)*
- **Account deletion web page** is `/portal/account-deletion/`, the URL given to Google Play. Its disclosures live in `Portal/site/config.json` and must match what `AuthSql.DeleteUser` deletes: items a user created in someone else's campaign pass to that DM, and session log lines naming their character stay. *(#128)*
- **GitHub flow with tag releases.** Branch from `Main` and PR back into `Main`. Every PR runs `pr-checks.yml` (build and test only, no secrets). Deploys run only from `api_v*`, `app_v*` and `portal_v*` tags on `Main`, never from PRs or merges. *(Alex, #164)*
- **A UAT environment.** `api_uat_v*` deploys the API to `uat.tudor-enterprises.com` `app_uat_v*` builds a UAT APK that talks to it, and `portal_uat_v*` deploys the portal there (#213); also only from tags on `Main`. UAT shares production's secrets for now (through the `uat` GitHub environment, so it can get its own later) but never its database. *(Alex, #206)*
- **Secrets live only in configuration,** never in source: the JWT key and SQL password come from the `JWT_SIGNING_KEY` and `SQL_PASS` GitHub secrets, written into `appsettings.json` at deploy. The server won't start without them. See `docs/server-secrets.md`. *(#124)*
- **Schema scripts are re-runnable and listed in `SQL/run-order.txt`.**
- **The app caches server data in Room** with `fallbackToDestructiveMigration`. When an entity changes, bump that database's version; the cache rebuilds from the server.
- **Change detection uses strictly increasing `updateTime`s** (`max(now, last + 1)`), because the sync skips rows whose time hasn't changed. *(#109, #110)*
- **Rules content is SRD 5.2.1 (the 2024 rules), in SQL Server tables, not bundled in the app.** `RulesEntry` holds it with a `Source` column, so homebrew can sit alongside and re-seeding never touches it. The seed script is generated (`tools/srd/build_level1_seed.py`); the app downloads the rules, caches them for offline use, and only re-downloads when the revision changes. Details in `docs/rules-data.md`; background in `docs/srd-plan.md`. *(Alex, #133, #162)*
- **Characters made in the creation wizard store every choice on the server** (`CharacterBuild`), and the sheet is filled in from them in the same transaction. The wizard replaces "Create Character" for players; "Skip, just a name" keeps the quick path. *(Alex, #162)*
- **Rules text the SRD licence covers needs its attribution in the app** (Settings → About) and "compatible with fifth edition" wording only; no "D&D" or "Dungeons & Dragons" in the app's name. *(#162, `docs/srd-plan.md`)*
- **A character's proficiencies come from its build until the player sets them by hand.** `CharacterSheet.Proficiencies` is NULL until then, and the app works the saves, skills and expertise out from the wizard's choices. Once the player edits them in Edit character, the stored list is used instead. *(#185)*
- **Character notes stay one text field.** A line starting `## ` begins a headed note (Backstory, Bonds, Leads, ...), so the GM and older apps still read the notes as plain text. *(#185)*
- **Attacks on the sheet come from the weapons the character holds** that have damage dice. They use DEX for ranged weapons, the better of STR and DEX for Finesse weapons, and STR otherwise, and they assume proficiency. *(#185)*
- **The NPCs tile on the GM's campaign page opens that campaign's NPCs** (met, not met, secrets kept), not GM tools as the canvas drew it. Each NPC opens the NPC editor. *(Sheldon, #187)*
- **A session's recap is linked to it** through `CampaignJournalEntry.SessionId`: the GM's first entry for the session is the recap, the second their private notes. Recaps saved before this link show as "Session N" with "Write a recap". *(#187)*
- **Form sheets with a save button don't close on a swipe down or a tap outside,** only on Cancel or the back gesture, so scrolling back up a long form can't throw the work away. Sheets without a save button still swipe away. *(Sheldon, #218)*
- **Screens keep clear of the camera cutout as well as the system bars** (`ScreenInsets` on every Scaffold), so headers stay readable when a phone hides its bars. *(Sheldon, #218)*
