# Database scripts

The API uses SQL Server, database `DndDb`. [`run-order.txt`](run-order.txt) is the authoritative list and order of schema scripts. The end-to-end tests build their database from it.

## Rules for scripts

- **Re-runnable.** Guard every change: `IF OBJECT_ID('DndDb.dbo.X') IS NULL` for tables and `IF COL_LENGTH('DndDb.dbo.X', 'Col') IS NULL` for columns. Running a script twice must be harmless.
- **Start with `USE DndDb`.**
- **Add new scripts to the end of `run-order.txt`** in the same PR, and add a row to the table below.
- **Text that users type** (names, notes, log lines) uses `nvarchar` in new tables, so accents and symbols survive.
- **Say in the PR description** which scripts must run on production before deploying.

## Scripts added for features (run on production in this order)

These came after the original schema. Every one must run on the production database before the server code that uses it is deployed (or with it).

| # | Script | From | Adds |
|---|---|---|---|
| 1 | `CreateInventorySectionTables.sql` | #109 Revealable items | `Inventory.ItemType`, `InventoryItemSection` |
| 2 | `CreateCharacterSheetTables.sql` | #110 Character sheets | `CharacterSheet` |
| 3 | `CreateCampaignJournalTables.sql` | #111 Journal | `CampaignJournalEntry` |
| 4 | `CreateSessionTables.sql` | #112 Live sessions | `CampaignSession`, `SessionAttendee`, `SessionEvent`, `SessionNotice` |
| 5 | `CreateEncounterTables.sql` | #113/#116 Combat | `Encounter`, `Combatant`, `SessionEvent.TargetCombatantId`, `SessionEvent.Round` |
| 6 | `CreatePreparedEncounterTables.sql` | #114/#116 Prep | `PreparedEncounter`, `PreparedMonster`, `Inventory.PreparedEncounterId`, `Encounter.PreparedEncounterId` |

## Checking what a database already has

```sql
USE DndDb;
SELECT x.Item, x.Script, CASE WHEN x.Present = 1 THEN 'present' ELSE 'MISSING' END AS Status
FROM (VALUES
  ('Inventory.ItemType',            '1', CASE WHEN COL_LENGTH('dbo.Inventory','ItemType') IS NULL THEN 0 ELSE 1 END),
  ('InventoryItemSection',          '1', CASE WHEN OBJECT_ID('dbo.InventoryItemSection') IS NULL THEN 0 ELSE 1 END),
  ('CharacterSheet',                '2', CASE WHEN OBJECT_ID('dbo.CharacterSheet') IS NULL THEN 0 ELSE 1 END),
  ('CampaignJournalEntry',          '3', CASE WHEN OBJECT_ID('dbo.CampaignJournalEntry') IS NULL THEN 0 ELSE 1 END),
  ('CampaignSession',               '4', CASE WHEN OBJECT_ID('dbo.CampaignSession') IS NULL THEN 0 ELSE 1 END),
  ('SessionNotice',                 '4', CASE WHEN OBJECT_ID('dbo.SessionNotice') IS NULL THEN 0 ELSE 1 END),
  ('Encounter',                     '5', CASE WHEN OBJECT_ID('dbo.Encounter') IS NULL THEN 0 ELSE 1 END),
  ('SessionEvent.Round',            '5', CASE WHEN COL_LENGTH('dbo.SessionEvent','Round') IS NULL THEN 0 ELSE 1 END),
  ('PreparedEncounter',             '6', CASE WHEN OBJECT_ID('dbo.PreparedEncounter') IS NULL THEN 0 ELSE 1 END),
  ('Inventory.PreparedEncounterId', '6', CASE WHEN COL_LENGTH('dbo.Inventory','PreparedEncounterId') IS NULL THEN 0 ELSE 1 END)
) AS x(Item, Script, Present)
ORDER BY x.Script;
```

## Not schema

`AbilityScores table build.sql`, `Characters Database Creation (and default entry).sql` and `SourceContent table build.sql` are early reference-data experiments that no code uses. `ChangeServerLoginMode.sql` and `CreateServerUser.sql` are one-time server setup. `CreateServerUser.sql` takes the password as a sqlcmd variable (`-v SqlPassword="..."`); see `docs/server-secrets.md`.
