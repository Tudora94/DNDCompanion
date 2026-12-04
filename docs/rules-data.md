# Rules data and character builds

How the rules content (SRD 5.2.1 now, homebrew later) and the choices a character is created with are stored and sent. Decided in #133, built for the character creation wizard (#162).

## Where it lives

- **`RulesEntry`** (SQL, `SQL/CreateRulesTables.sql`): one row per class, background, species, feat, skill, tool, language, weapon, ability or alignment. `Kind` says which, `EntryKey` is its stable key (e.g. `wizard`, `sleight-of-hand`), and `DataJson` holds the details in the shapes below. `RulesVersion` is `srd-5.2.1`. `Source` is `SRD 5.2.1` for seeded rows and something else (e.g. `Homebrew`) for anything added by hand.
- **Seed:** `SQL/SeedSrd521Level1Rules.sql` is **generated** by `tools/srd/build_level1_seed.py`. Change the script, never the SQL, and bump `SEED_TIME` in it. Re-running the seed replaces the `SRD 5.2.1` rows of that version and leaves other sources alone. The same script with `--json` writes `DndApplication/app/src/test/resources/srd-5.2.1-rules.json`, which the app's unit tests parse, so the app and the data can't drift apart unnoticed.
- **API:** `GET api/Rules/GetRules/{userId}/{rulesVersion}?revision=...` returns every entry, with `data` as a JSON object. `revision` changes whenever an entry is added, changed or removed (latest `UpdateTime` and entry count). Pass the revision you have and the response is `upToDate: true` with no entries.
- **App:** `wizard/RulesRepository.kt` caches the last response in the app's files and uses it when offline. `wizard/RulesBook.kt` parses it; a field that's missing or the wrong type gets a default rather than failing.
- **`CharacterBuild`** (SQL, `SQL/CreateCharacterBuildTables.sql`): one row per character made in the wizard, with its class, background and species keys and `BuildJson`, every choice (below). Characters made with only a name have none. Deleting a character or an account deletes its build.

## Entry shapes (`DataJson`)

A choice, used by classes, species and feats:

```json
{ "key": "keen-senses", "label": "Keen Senses skill", "count": 1, "grants": "skill",
  "options": [ { "key": "insight", "name": "Insight", "description": "...", "speed": 35 } ],
  "optionsFrom": ["skill", "tool", "feat:origin"] }
```

`options` lists the choices; `optionsFrom` instead means "every entry of these kinds". `grants` says what a pick gives the character that the sheet tracks: `skill`, `proficiency` (skill or tool), `feat` or `size`. An option's `speed` replaces the species' speed (Wood Elf).

| Kind | Fields |
|---|---|
| `ability` | none (`str`, `dex`, `con`, `int`, `wis`, `cha`) |
| `skill` | `ability` |
| `tool` | `category`: `artisan`, `instrument`, `gaming` or `other` |
| `language` | `standard`: true for the ones anyone can pick at level 1 |
| `weapon` | `category` (`simple`/`martial`), `range` (`melee`/`ranged`), `mastery`, `properties` |
| `alignment` | `evil` |
| `feat` | `type` (`origin` or `fighting-style`), `description`, `choices` |
| `class` | `hitDie`, `description`, `primary`, `saves`, `weapons`, `armor` (display text), `skillChoice` {`count`, `from`: skill keys, empty for any}, `toolChoice` {`count`, `categories`, `label`}, `fixedTools`, `fixedLanguages`, `extraLanguages`, `expertise`, `masteryCount`, `masteryFilter` {`martial`, `meleeOnly`, `martialProperties`}, `unarmoredDefense` (`con`/`wis`), `options` (choices, e.g. Divine Order), `equipment` [{`key`, `description`, `gold`}], `standardArray` {ability: score} |
| `background` | `abilities` (3), `feat` {`key`, `label`, `fixed`: {choice key: [option keys]}}, `skills` (2), `tool` {`fixed`} or {`categories`, `label`}, `equipment`; or `custom: true` with `description` and `equipment` |
| `species` | `sizes`, `speed`, `darkvision`, `hpPerLevel`, `traits` [{`name`, `description`}], `choices` |

## Character build (`BuildJson`)

Sent as `build` in `POST api/Player/CreateCharacterFromBuild` and returned by `GET api/Player/GetCharacterBuild/{userId}/{characterId}` (owner, or the GM of the character's campaign). The app's `wizard/CharacterBuild.kt` is the source; every field is optional when reading.

```json
{
  "rulesVersion": "srd-5.2.1",
  "classKey": "wizard", "classSkills": ["investigation", "medicine"], "classTools": [], "weaponMasteries": [],
  "classOptions": { "divine-order": ["protector"] }, "classEquipment": "A",
  "backgroundKey": "sage", "customBackground": null, "backgroundTool": "", "backgroundEquipment": "A",
  "featChoices": [ { "featKey": "magic-initiate", "source": "background", "choices": { "spellList": ["wizard"], "ability": ["int"] } } ],
  "speciesKey": "elf", "speciesChoices": { "lineage": ["high-elf"], "spellAbility": ["int"], "keen-senses": ["perception"] },
  "abilityMethod": "standard", "baseScores": { "str": 8, "dex": 12, "con": 13, "int": 15, "wis": 14, "cha": 10 },
  "abilityBoosts": { "int": 2, "wis": 1 },
  "languages": ["elvish", "draconic"], "extraLanguages": [], "expertise": [], "alignment": "neutral-good"
}
```

- `customBackground` (custom background only): `abilities`, `featKey`, `skills`, `tool`.
- `featChoices[].source` is `background` (the origin feat) or `species` (the Human's Versatile feat).
- `abilityMethod` is `standard`, `pointBuy` or `roll`. With `roll` the player rolls real dice and types the totals in (the app doesn't roll for players).
- The server checks the four keys exist in `RulesEntry` and the size (32,000 characters at most); the rest is the app's job. The sheet the app sends with it (HP, AC, final scores, gold, notes) is validated like any sheet, at level 1.

## Not covered yet

Spells (cantrips, prepared spells, Magic Initiate and species spells; #136), levels above 1, multiclassing, homebrew editing, portraits.
