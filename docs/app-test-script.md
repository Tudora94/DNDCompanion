# App test script

A manual test script for the Android app, to run on real phones before a release or after a PR that changes screens. Cloud sessions have no emulator, so this is how a change gets "seen on a device".

Each check has an ID (for example `DICE-03`) so a PR or a bug report can name it: "ran SMOKE and DICE-01 to DICE-06 on a Pixel 7, all pass".

The server's rules (who may see what, HP deltas, secrets) are already covered by the end-to-end API tests in `tests/e2e/`. This script checks what only a person with a phone can: that the screens show it, read well and behave.

## How to run it

**Pick a pass:**

| Pass | When | What to run |
|---|---|---|
| Smoke | Every app release, and any PR that changes screens | The [Smoke](#smoke) section only (about 15 minutes) |
| Area | A PR that touches one area | Smoke, then that area's section |
| Full | Before a Play release, or after a big change | Every section, in order |

**Set up:**

1. Use the **UAT build** (`app_uat_v*` tag, installs as "Bag Of Holding UAT" next to the store app) against the UAT API, so test data never lands in production. Make sure any new `SQL/` scripts have been run on UAT's database first.
2. Have **two phones** (or one phone and a second account you sign in and out of): one for the **GM**, one for the **Player**. Steps say which phone to use with **[GM]** or **[Player]**. A tablet for the GM is a bonus: some checks say what it should show.
3. Make two fresh accounts per run, named so you can find them later, for example `test-gm-1211` and `test-pl-1211`.
4. Copy the [Results](#results) table into the PR, the issue or a note, and fill it in as you go.

**Marking results:** ✅ pass, ❌ fail (write what you saw, and open an issue for it), ⏭ skipped (say why). Look at every screen in passing for cut-off button text (#242), text hidden under the camera cutout, and anything saying "DM" or "Dungeon Master" instead of "GM" (#166).

## Smoke

A quick path through the main features. If any of these fail, stop and report before running more.

| ID | Steps | Expected |
|---|---|---|
| SMOKE-01 | [GM] Create an account and log in. Choose the GM side. | Lands on "Your campaigns" with "Create new campaign" and "GM tools". |
| SMOKE-02 | [GM] Create a campaign, open it, tap "Invite players", "Make a code", "Copy code". | A code shows; "Invite code copied" appears. |
| SMOKE-03 | [Player] Create an account, choose the player side, "Create new character", "Skip, just a name", enter the GM's code. | The character is on "Your characters" and tapping it opens its sheet straight away. |
| SMOKE-04 | [Player] Look at the bottom bar. | Sheet, Dice, Combat, Journal. |
| SMOKE-05 | [GM] On the campaign page, "Start session", pick the player's character. | The GM's live session opens with the character at the table. |
| SMOKE-06 | [Player] Wait a few seconds. | The bottom bar changes to Table, Sheet, Dice, Combat. The Table tab shows the live session. |
| SMOKE-07 | [GM] Tap the character's HP down by 5. | The player's HP drops by 5 within about 2 seconds. |
| SMOKE-08 | [GM] Start combat with one SRD monster (search "Goblin"), roll for monsters. [Player] Roll or type initiative and send it. [GM] Start round 1. | Both see the turn order. The player sees the monster as Healthy, never its HP or AC. |
| SMOKE-09 | [GM] End combat, then end the session. | The player's bar goes back to Sheet, Dice, Combat, Journal. The session shows under "Previous sessions". |
| SMOKE-10 | [Player] Dice tab, pick Advantage, roll a d20. | Two dice show and the higher one is kept, for example "Rolled 14 and 6, kept 14 (advantage)". |

## 1. Accounts and sign-in (AUTH)

| ID | Steps | Expected |
|---|---|---|
| AUTH-01 | Create an account with a username of 2 characters. | Refused: "Usernames are 3 to 32 characters long." |
| AUTH-02 | Try a username with a space or `@` in it. | Refused: only letters, numbers, dots, dashes and underscores. |
| AUTH-03 | Try a blank username, then one of only spaces. | Refused: "Choose a username." No account is made. |
| AUTH-04 | Create an account with mismatched passwords. | Refused before anything is sent. |
| AUTH-05 | Create an account with a username that's already taken. | A clear message; the form keeps what you typed. |
| AUTH-06 | Log in with a wrong password. | A plain error, not a crash or a raw server message. |
| AUTH-07 | Log in correctly, close the app fully, reopen it. | Still signed in; lands on "Welcome back" / the side picker. |
| AUTH-08 | Settings → "Log out". | Back on the login page; reopening the app stays logged out. |
| AUTH-09 | Settings → About. | Shows the SRD 5.2.1 attribution (CC-BY-4.0) and no "D&D" / "Dungeons & Dragons" naming. |
| AUTH-10 | On a throwaway account: Settings → "Delete account" → "Cancel", then again → "Yes, delete". | Cancel does nothing. Yes deletes, shows "Account deleted" and returns to login; logging in again fails. |

## 2. Characters (CHAR)

| ID | Steps | Expected |
|---|---|---|
| CHAR-01 | [Player] With no characters, open the player side. | "No characters yet. Create one to get started." |
| CHAR-02 | "Create new character" and go through the wizard: class, background, species, abilities (try Standard, Point buy and Roll), skills, equipment, name. | Each step shows "Still to choose" until done; no score goes above 20; the finished sheet matches the choices. |
| CHAR-03 | In the wizard, enter the GM's campaign code on the last step. | The character joins the campaign; its starting equipment appears as items, once. |
| CHAR-04 | Create a character with "Skip, just a name", then "Join a campaign" on the Characters list with a code. | Joins. A wrong code gives a plain error. |
| CHAR-05 | Tap a character. | The sheet opens straight away, with no page in between. |
| CHAR-06 | On the sheet, go through each tab (Actions, Gear, Notes and the rest). | Saves, skills and attacks fill in from the build; attacks come from held weapons with damage dice. |
| CHAR-07 | Edit character: change proficiencies, save, reopen. | The change sticks. |
| CHAR-08 | Add a note starting with `## Backstory`. | Shows as a headed note. |
| CHAR-09 | "Long rest" on the sheet. | HP full and every Hit Die back. |
| CHAR-10 | Edit character → delete, cancel, then delete and confirm. | Cancel keeps it. Confirm removes it from the list. Delete a second character straight after: no flicker or stale card. |

## 3. Player bottom bar (TABS)

| ID | Steps | Expected |
|---|---|---|
| TABS-01 | [Player] Out of session, look at the bar on the sheet, Dice, Combat and Journal pages. | The same four tabs everywhere: Sheet, Dice, Combat, Journal. The current one is highlighted. |
| TABS-02 | [GM] Start a session with the character. [Player] Check the bar on every tab. | Table, Sheet, Dice, Combat on every page, including the Table page. |
| TABS-03 | [GM] Start combat. [Player] Look at the Combat tab. | It has a dot while the fight is on. |
| TABS-04 | [Player] Press back from Dice, Combat and the sheet. | Every page that isn't a top-level list has a back arrow; back goes to the Characters list, not round in circles. |
| TABS-05 | [GM] End the session while the player is on the Table tab. | The player lands somewhere sensible (sheet) and the bar returns to the out-of-session tabs. |

## 4. Dice (DICE)

| ID | Steps | Expected |
|---|---|---|
| DICE-01 | Dice tab before rolling. | "Nothing rolled yet" / "Pick a die and roll". |
| DICE-02 | Roll each die: d4, d6, d8, d10, d12, d20, d100. | Results are in range; each shows under Recent. |
| DICE-03 | Raise and lower the modifier, then roll. | The total adds the modifier; negative modifiers work. |
| DICE-04 | Normal, Advantage, Disadvantage on a d20. | Normal: one die. Advantage: two, higher kept. Disadvantage: two, lower kept. The text says which. |
| DICE-05 | Roll a natural 20 and a natural 1 (keep rolling). | Both are marked as crits. |
| DICE-06 | On the sheet, roll an attack with Advantage. | Same two-dice behaviour, with the attack bonus added. |
| DICE-07 | [GM] "Ask for a roll". [Player] Roll with Advantage and send. | The player sees the ability and bonus, never the DC. The GM sees the result. |
| DICE-08 | Roll in the Dice tray during a session. | Nothing is sent to the GM. |

## 5. Campaigns and invites (CAMP)

| ID | Steps | Expected |
|---|---|---|
| CAMP-01 | [GM] Create a campaign, rename it in Campaign settings, save. | "Saved"; the new name shows on the list. |
| CAMP-02 | Make a new invite code. | The old code no longer works for a new player. |
| CAMP-03 | "Send the code" / Share. | The share sheet opens with the code and joining instructions. |
| CAMP-04 | Campaign settings → remove a player. | The character leaves the campaign; the player no longer sees it. |
| CAMP-05 | Archive the campaign, then restore it. | Archived shows "ARCHIVED" and can't start sessions; restore brings it back. |
| CAMP-06 | Award a level to one character. | The player gets a level up to do; the GM sees "Levelling up" until it's done. |
| CAMP-07 | Delete a throwaway campaign: cancel, then "Yes, delete". | Cancel keeps it. Delete removes it for everyone. |
| CAMP-08 | Open the NPCs tile. | The campaign's NPCs: met, not met, secrets kept. Each opens the NPC editor. |

## 6. Level up (LVL)

| ID | Steps | Expected |
|---|---|---|
| LVL-01 | [Player] After CAMP-06, open the sheet and start the level up. | The level-up flow opens. |
| LVL-02 | Hit points: "Take the average", then go back and roll instead. | Max HP goes up by the right amount; rolling can be redone. |
| LVL-03 | At level 4, Ability Score Improvement. | Must "Spend both points"; no score over 20. |
| LVL-04 | Review → "Finish level up". | The sheet shows the new level. [GM] The campaign page shows it too. |

## 7. Items and secret sections (ITEM)

| ID | Steps | Expected |
|---|---|---|
| ITEM-01 | [GM] Campaign → Inventory → "Create item", fill it in, save. | It appears under the inventory, held by nobody. |
| ITEM-02 | Add a secret section ("New secret section", e.g. Curse). | GM view shows it as Hidden. |
| ITEM-03 | Give the item to the player. [Player] Open it. | The player sees the item, but no secret section and no hint that one exists. |
| ITEM-04 | [GM] Reveal the section. [Player] Reopen. | The section now shows. During a session a "Secret revealed" pop-up appears. |
| ITEM-05 | "Give a copy to everyone in the campaign". | Each character gets their own copy. |
| ITEM-06 | Item with charges: use them up, then refill. | "No charges left", then refilled. |
| ITEM-07 | Delete an item nobody holds: "Keep it", then delete. | Keep it does nothing; delete removes it. |
| ITEM-08 | "From my library": add an item saved in GM tools. | A copy appears in the campaign. |

## 8. Journal (JRNL)

| ID | Steps | Expected |
|---|---|---|
| JRNL-01 | [Player] Journal → "New entry", private, save. | "Only you can see this". The GM and other players can't see it. |
| JRNL-02 | Another entry with "Share with the party". | "Everyone in the campaign can read this"; the GM sees it. |
| JRNL-03 | Edit and delete your own entry. | Works; delete asks first. You can't edit someone else's. |
| JRNL-04 | [GM] After a session, write and share the recap. [Player] Open the journal. | The recap shows under Sessions, linked to that session. The GM's private notes don't show. |

## 9. GM tools (TOOLS)

| ID | Steps | Expected |
|---|---|---|
| TOOLS-01 | [GM] GM tools → each tab: Items, NPCs, Monsters, Encounters. | Each lists what you saved, with search. |
| TOOLS-02 | "New monster", save. | It shows under Monsters. |
| TOOLS-03 | "New NPC", then "Add to a campaign". | The NPC moves into the campaign (it's one person) and shows in its NPCs. |
| TOOLS-04 | "New encounter" with monsters, notes and gold, then "Add to a campaign". | A copy goes to the campaign; the original stays in GM tools, marked "Has a copy". |
| TOOLS-05 | Delete something from GM tools. | Asks first; copies already in a campaign stay. |

## 10. Monster search and Mine only (MON)

Run in Prepared encounters (campaign → Encounters) and again in Start combat / Add to combat in a live session.

| ID | Steps | Expected |
|---|---|---|
| MON-01 | Open the monster search without typing. | Your own monsters show; "Type a name to search the SRD monsters too." |
| MON-02 | Type "goblin". | One list of cards: yours first, then up to 10 SRD matches. |
| MON-03 | Turn on "Mine only". | Only monsters you made: "Showing only monsters you made". No SRD monsters, including SRD ones you've added before. |
| MON-04 | Turn Mine only off, add an SRD monster, then search again. | The added SRD monster still counts as SRD, not as yours. |
| MON-05 | Pick several monsters and "Done choosing". | "Done choosing" is under the search, and all picks are kept with their counts. |
| MON-06 | Search something with no match. | "Nothing matches ...". |
| MON-07 | "Custom monster" / "Save for reuse". | It's saved to your monsters in GM tools and shows up next time with Mine only. |

## 11. Live session (LIVE)

| ID | Steps | Expected |
|---|---|---|
| LIVE-01 | [GM] "Start session", choose who's playing. | Live session opens; "LIVE" shows. [Player] "Session live: join" shows on the Characters list. |
| LIVE-02 | [GM] HP up and down in quick taps, while [Player] taps their own HP. | Every tap counts on both phones (deltas, not totals). Quick taps merge into one log entry. |
| LIVE-03 | [GM] Add a condition (Poisoned, Prone). | The player sees it within about 2 seconds (at once with real-time updates, LIVE-11). |
| LIVE-04 | [GM] "Undo". | Only the most recent change is undone. |
| LIVE-05 | [GM] Take the player to 0 HP. [Player] Roll death saves. | "You're down", then success/failure ticks per 2024 rules; healing resets them. |
| LIVE-06 | [GM] Give an item and coins during the session. | The player gets an "Item received" pop-up and the item under Your items. |
| LIVE-07 | [GM] "Long rest". | Everyone's HP is full. |
| LIVE-08 | Turn the player's Wi-Fi off for 10 seconds, then on. | "Offline · catches up when back" / "Reconnecting…", then catches up with no lost changes. |
| LIVE-09 | [GM] Close and reopen the app mid-session. | "Resume live session" on the campaign page puts the GM back in. |
| LIVE-10 | [GM on a tablet] Open the live session. | The table (or loot) sits beside the fight. On a phone, the bottom bar shows Table, Combat, Loot, Tools. |
| LIVE-11 | Real-time updates (#138), on an API with the hub. [GM] Change the player's HP, add a condition, then go to the next turn in a fight. | [Player] Each shows at once (well under a second), on the live session screen and on Combat. The API log shows `Live connection ... over WebSockets` for both phones. |
| LIVE-12 | [Player] Leave the live session open for a minute without changes. | The GM still shows them as connected the whole time (the safety-net fetch keeps presence). |
| LIVE-13 | Turn the player's Wi-Fi off for 30 seconds, change their HP on the GM's phone, then turn Wi-Fi back on. | Within a few seconds of reconnecting, the player sees the change. |

## 12. Combat (CMBT)

| ID | Steps | Expected |
|---|---|---|
| CMBT-01 | [GM] "Start combat" with a prepared encounter. | Its monsters, notes and gold come across. |
| CMBT-02 | "Roll for monsters". [Player] "Roll d20" or type initiative, "Send to the GM". | The GM sees "Rolled on their phone"; the GM can type over any roll. |
| CMBT-03 | "Start round 1", move through turns. | Both phones show whose turn it is. |
| CMBT-04 | Damage a monster to half, then to 0. | Players see Healthy → Bloodied → Down/Defeated, never HP or AC. |
| CMBT-05 | Take an NPC to 0. | The GM is asked: dead, knocked out or fled. |
| CMBT-06 | "Add to combat" mid-fight. | The new monster gets initiative and joins the order. |
| CMBT-07 | [Player] Combat tab with no fight. | "No fight right now". With no session: "No live session right now". |
| CMBT-08 | "End combat" → "End and hand out loot". | Gold waits in the Loot tab, split between everyone; the GM can change it, give it or skip. |

## 13. Recap and history (RCAP)

| ID | Steps | Expected |
|---|---|---|
| RCAP-01 | [GM] "End session". | Offered "Session recap"; "Save it to the journal for the party". |
| RCAP-02 | Open a previous session from the campaign page. | Shows fights, loot handed out and the recap; "Your private notes" only for the GM. |
| RCAP-03 | A session with no recap. | "No recap was saved for this session." with "Write a recap". |

## 14. Rules reference: conditions and SRD items (REF)

| ID | Steps | Expected |
|---|---|---|
| REF-01 | [Player] In a live session, tap another party member's condition tag (e.g. Poisoned). | A sheet shows that condition's SRD rules text, with "Rules text from the SRD 5.2.1 (CC-BY-4.0)." |
| REF-02 | Tap a condition that isn't in the SRD (e.g. Blessed). | "Blessed isn't one of the SRD's conditions …". |
| REF-03 | "What do conditions do?" under the player's own conditions, the GM's condition picker, and Edit character. | Every standard condition with its rules text. Turning conditions on and off still works as before. |
| REF-04 | [GM] Select a party member on the table, and a combatant in a fight with a condition; [Player] Combat tab in that fight. | Their conditions show as tags (with rounds left in a fight); tapping one opens its rules. |
| REF-05 | Tap the condition pill at the top of a character sheet. | The rules of each condition the character has. |
| REF-06 | Turn the phone's internet off after REF-01 has worked once, then repeat it. | The rules text still shows (it's kept on the phone). On a fresh install with no internet: "Couldn't load the rules text …". |
| REF-07 | [GM] New item (campaign inventory or GM tools → Items), type "potion of" in "Search the SRD", pick Potion of Healing. | "Filled in from Potion of Healing (SRD 5.2.1)": Consumable, heals 2d4+2, rules text filled in. Change a field and create; the item saves with your change. |
| REF-08 | Start from Longsword, Chain Mail, Wand of Magic Missiles and Weapon +1. | Damage and properties; AC 16; 7 charges recharging at dawn, Uncommon; magic bonus +1. |
| REF-09 | Edit an existing item. | No "Search the SRD" field or "Browse the SRD" button (they're only for new items). |
| REF-10 | [GM] New item: the top reads "Search the SRD", then "Browse the SRD", then "Or fill in everything yourself below." Tap Browse the SRD. | Every SRD item, by name, with a count. Kind, Type and Rarity chips narrow the list together; tapping a picked chip clears it. Picking Equipment hides Rarity. |
| REF-11 | In the browser, tap an item, then Use this. | Its rules text opens under it; Use this closes the browser and fills the form in ("Filled in from …"), the same as picking it from the search. |
| REF-12 | [GM] GM tools → Monsters → New monster. Type "owl" in "Search the SRD" and pick Owlbear. | "Filled in from Owlbear (SRD 5.2.1)": HP 59, 7d10 + 21, AC 13, CR 3, its attacks and stat block. Save; it's in your monsters and tagged as an SRD copy in the encounter search (not under Mine only). |
| REF-13 | New monster → Browse the SRD: try the CR, Type and Size chips, open a monster, Use this. | Lowest CR first; the chips combine; a monster you already copied says "In your monsters". Use this fills the form in. Editing an existing monster shows neither the search nor the button. |

## 15. Spells and rests (SPEL)

| ID | Steps | Expected |
|---|---|---|
| SPEL-01 | [Player] Open a Wizard's (or other spellcaster's) sheet. | A Spells tab. A Fighter or Rogue made in the creator has none. |
| SPEL-02 | Spells tab: tap slot dots, leave and reopen the sheet. | Spent slots stay spent; the count per level matches the class table for the character's level. |
| SPEL-03 | Check the top of the Spells tab. | Spell save DC and spell attack bonus (8 + proficiency + spellcasting modifier, and proficiency + modifier). |
| SPEL-04 | "Look up a spell": search "fire", then turn the "Wizard spells" (or other class) chip on and off. | With the chip on, only that class's spells up to the highest level the character can cast; off, every SRD spell. |
| SPEL-05 | Open Fireball. | Level, school, casting time, range, components, duration, the rules text and "Using a higher-level spell slot". |
| SPEL-06 | "Add to my spells" for a cantrip and a levelled spell, then turn Prepared off on the levelled one. | Both appear under "Your spells" with Known / Prepared / Not prepared (a Wizard's unprepared spell shows "In book"); the counts line updates ("Cantrips 1 of 4 · Prepared …"). |
| SPEL-07 | "Remove from my spells". Reopen the sheet on the other phone. | Gone; the list matches on both phones. |
| SPEL-08 | [GM] Open a player's sheet, Spells tab. | Their spells and slots, read-only: tapping a spell shows its details, with no add, remove or Prepared switch. |
| SPEL-09 | Turn the internet off after SPEL-04 has worked once, then search again. | Spells still found (kept on the phone). |
| SPEL-10 | [GM] In a live session, Rest → Short rest. [Player] "Spend Hit Dice": roll real dice, enter the total. | HP goes up by the total plus Constitution per die; Hit Dice left go down. The GM sees everyone's Hit Dice left and can enter a roll for a player. |
| SPEL-11 | [GM] End the short rest. A Warlock in the party. | The Spend Hit Dice card goes away; the Warlock's Pact Magic slots are back. |
| SPEL-12 | [GM] Rest → Long rest. | Full HP, every spell slot and every spent Hit Die back. |
| SPEL-13 | [Player] Spend a slot on the live session screen. [GM] Look at that player. | The GM sees e.g. "Level 1: 3 of 4 left". |
| SPEL-14 | [Player] Create a High Elf Wizard with the Sage background. | After Details, a "Choose spells" step: Prestidigitation under "You already know"; Wizard cantrips (3), a spellbook of 6 level 1 spells, "Prepared today" (4 of the spellbook), Magic Initiate cantrips (2) and a level 1 spell. "Read" opens a spell's rules. |
| SPEL-15 | Leave a spell group short and go to Review. | "Still to choose" names the group; it opens the Spells step. Create stays off until it's done. |
| SPEL-16 | Finish and create. Open the Spells tab. | Every spell is there; the spellbook spells not prepared show "In book". |
| SPEL-17 | Create a Fighter (Soldier, Human). | No Spells step (one step fewer). A Tiefling Fighter gets the step, showing only "You already know". |
| SPEL-18 | Change the class from Wizard to Cleric after choosing spells. | The Wizard picks are gone; Magic Initiate picks stay. Thaumaturge (Divine Order) gives a 4th cantrip. |
| SPEL-19 | [GM] Award a level to a Wizard. [Player] Level up. | A Spells step before Review: "Add 2 Wizard spells to your spellbook, of up to level N", plus new cantrips at the levels that give one. Spells they have aren't listed; "Read" opens a spell. |
| SPEL-20 | Choose the spells, finish, open the Spells tab. | The new spells are there; any beyond the prepared count show "In book". |
| SPEL-21 | Level up a Cleric, Paladin or Warlock at a level whose table adds prepared spells. | "N new spells of up to level N" from the class list; Next stays off until chosen. At a level that adds none, there's no Spells step. |
| SPEL-22 | Level up a Fighter or Rogue. | No Spells step. |

## When you add a feature

Add or change checks in the same PR as the feature:

1. Put them in the section for that area, or start a new numbered section with a short ID prefix (four letters or fewer) and add it to the Results table.
2. Give each new check the next free number. Don't renumber old checks, so IDs in old PRs still mean the same thing; mark a removed check *(removed, #N)* instead of deleting the row.
3. If it's one of the app's main paths, add a line to Smoke too.
4. In the PR, say which checks you ran on a device, or that none were.

## Results

Copy this into the PR, issue or note for the run.

```
App test run
Build:   (e.g. app_uat_v1.4.0, or the PR's debug APK)
API:     UAT / production / local
Phones:  GM: ...   Player: ...
Pass:    Smoke / Area (which) / Full
Date:    yyyy-mm-dd   Tester: ...

| Section | Result | Notes / issues |
|---|---|---|
| SMOKE |  |  |
| AUTH  |  |  |
| CHAR  |  |  |
| TABS  |  |  |
| DICE  |  |  |
| CAMP  |  |  |
| LVL   |  |  |
| ITEM  |  |  |
| JRNL  |  |  |
| TOOLS |  |  |
| MON   |  |  |
| LIVE  |  |  |
| CMBT  |  |  |
| RCAP  |  |  |
| REF   |  |  |
| SPEL  |  |  |
```
