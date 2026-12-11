# Rules data and character builds

How the rules content (SRD 5.2.1 now, homebrew later) and the choices a character is created with are stored and sent. Decided in #133, built for the character creation wizard (#162); the reference kinds (monsters, spells, conditions, equipment, magic items, class level tables) were added in #204.

## Where it lives

- **`RulesEntry`** (SQL, `SQL/CreateRulesTables.sql`): one row per class, background, species, feat, skill, tool, language, weapon, ability or alignment. `Kind` says which, `EntryKey` is its stable key (e.g. `wizard`, `sleight-of-hand`), and `DataJson` holds the details in the shapes below. `RulesVersion` is `srd-5.2.1`. `Source` is `SRD 5.2.1` for seeded rows and something else (e.g. `Homebrew`) for anything added by hand.
- **Reference kinds** (#204): `monster`, `spell`, `condition`, `equipment`, `magic-item` and `class-level` rows sit in the same table, `Source` `SRD 5.2.1`. They're for looking things up during play, so `GetRules` leaves them out (see API below).
- **Seed:** `SQL/SeedSrd521Level1Rules.sql` is **generated** by `tools/srd/build_level1_seed.py`. Change the script, never the SQL, and bump `SEED_TIME` in it. Re-running the seed replaces the `SRD 5.2.1` rows of its own kinds and leaves every other row alone. The same script with `--json` writes `DndApplication/app/src/test/resources/srd-5.2.1-rules.json`, which the app's unit tests parse, so the app and the data can't drift apart unnoticed.
- **Reference seed:** `SQL/SeedSrd521Reference.sql` is **generated** by `tools/srd/build_reference_seed.py` from the open [5e-bits/5e-database](https://github.com/5e-bits/5e-database) 2024 files (MIT) at a pinned commit; the script checks each file's SHA-256, so it gives the same SQL every time. Its docstring says how to run it and how to move to a newer commit. Like the level 1 seed, it replaces only its own kinds. Long values are written in pieces of at most 2,000 bytes per line, because `sqlcmd` breaks lines longer than 4,096 bytes (which put a line break inside a monster's JSON).
- **API** (any signed-in user; the token must match `userId`):
  - `GET api/Rules/GetRules/{userId}/{rulesVersion}?revision=...` returns every entry **except the reference kinds**, with `data` as a JSON object. `revision` changes whenever one of those entries is added, changed or removed (latest `UpdateTime` and entry count). Pass the revision you have and the response is `upToDate: true` with no entries.
  - `GET api/Rules/GetKind/{userId}/{rulesVersion}/{kind}?revision=...` is the same for one kind (any kind, e.g. `monster` or `class`), with that kind's own revision, so the app can cache e.g. the spells for offline use (about 400 KB for spells, 500 KB for monsters, before compression).
  - `GET api/Rules/Search/{userId}/{rulesVersion}/{kind}?q=&spellClass=&spellLevel=&limit=` lists entries whose name contains `q` (any case; empty lists them all), in `SortOrder` order, as `key`, `name`, `source` and `line` (the one-line summary below) without `data`. `spellClass` (e.g. `wizard`) and `spellLevel` (0 for cantrips) narrow spells. `limit` is 1-200, default 50.
  - `GET api/Rules/GetEntry/{userId}/{rulesVersion}/{kind}/{key}` returns one entry with its `data`, or 404.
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
| `tool` | `category`: `artisan`, `instrument`, `gaming` or `other`; `equipment`: its `equipment` reference entry's key |
| `language` | `standard`: true for the ones anyone can pick at level 1 |
| `weapon` | `category` (`simple`/`martial`), `range` (`melee`/`ranged`), `mastery`, `properties` |
| `alignment` | `evil` |
| `feat` | `type` (`origin` or `fighting-style`), `description`, `choices` |
| `class` | `hitDie`, `description`, `primary`, `saves`, `weapons`, `armor` (display text), `skillChoice` {`count`, `from`: skill keys, empty for any}, `toolChoice` {`count`, `categories`, `label`}, `fixedTools`, `fixedLanguages`, `extraLanguages`, `expertise`, `masteryCount`, `masteryFilter` {`martial`, `meleeOnly`, `martialProperties`}, `unarmoredDefense` (`con`/`wis`), `options` (choices, e.g. Divine Order), `equipment` [{`key`, `description`, `gold`, `items`}] (see "Starting equipment items" below), `standardArray` {ability: score} |
| `background` | `abilities` (3), `feat` {`key`, `label`, `fixed`: {choice key: [option keys]}}, `skills` (2), `tool` {`fixed`} or {`categories`, `label`}, `equipment`; or `custom: true` with `description` and `equipment` |
| `species` | `sizes`, `speed`, `darkvision`, `hpPerLevel`, `traits` [{`name`, `description`}], `choices` |

### Starting equipment items (#228)

A class or background package that hands over gear lists it in `items`; gold-only packages have none. When the character joins a campaign, the server makes one item per entry, held by the character and owned by the campaign's GM (see "Character build" below). Each entry is one of:

- `{"key": "dagger", "quantity": 2}`: the `equipment` reference entry with that key. `name` (optional) replaces the entry's name, e.g. `{"key": "book", "quantity": 1, "name": "Book (prayers)"}` or a focus, `"Crystal (Arcane Focus)"`.
- `{"chosenTool": "class", "quantity": 1}`: the tool the player chose: `class` is the first of the build's `classTools` (the Bard's instrument, the Monk's tool), `background` is its `backgroundTool` (the Soldier's gaming set). Made from the tool entry's `equipment` key.
- `{"name": "Holy Symbol", "description": "...", "quantity": 1}`: no single SRD entry (the player picks which). A plain gear item.

`tools/srd/build_level1_seed.py` checks every key against `SQL/SeedSrd521Reference.sql`.

## Reference kinds (`DataJson`, #204)

Every reference kind except `condition` and `class-level` has `line`, a one-line summary for search results and lists. Text fields keep the SRD's wording, including its `**bold**` markdown and line breaks. Fields that would be empty are left out.

| Kind | Key example | Fields |
|---|---|---|
| `monster` | `goblin-warrior` | `line` ("CR 1/4 · Small fey · 10 HP · AC 15"), `size`, `type`, `alignment`, `ac`, `acNote` (armour worn), `hp`, `hpDice` ("3d6"), `speed` (text), `abilities` {`str`..`cha`: score}, `initiativeBonus` (DEX modifier), `cr` ("1/4"), `xp`, `proficiencyBonus`, `passivePerception`, `languages`, `saves` {ability: bonus}, `skills` {name: bonus}, `vulnerabilities`, `resistances`, `immunities`, `conditionImmunities`, `senses` (text), `gear`; and the lists `traits`, `actions`, `bonusActions`, `reactions`, `legendaryActions`, each [{`name`, `desc`, `usage` ("3/Day", "Recharge 5–6"), `attackBonus`, `damage` ["1d6+2 slashing"]}] |
| `spell` | `fireball` | `line` ("Level 3 evocation · Sorcerer, Wizard"), `level` (0 = cantrip), `school`, `classes` (class keys), `castingTime`, `ritual`, `range`, `components` ("V, S, M (a ball of bat guano and sulfur)"), `duration`, `concentration`, `description`, `higherLevel`, `attackType` (`melee`/`ranged`), `damageType` |
| `condition` | `prone` | `description` |
| `equipment` | `longsword` | `line`, `categories`, `cost` ("15 gp"), `weight` (lb), `description`; weapons: `damage` ("1d8 slashing"), `twoHandedDamage`, `range`, `throwRange` ("20/60 ft."), `properties`, `mastery`; armour: `armorClass` {`base`, `dexBonus`, `maxBonus`}, `stealthDisadvantage`, `strengthMinimum`; packs: `contents` [{`key`, `name`, `quantity`}]; ammunition: `quantity` |
| `magic-item` | `bag-of-holding` | `line`, `category`, `rarity` (text, e.g. "Uncommon (+1), Rare (+2), or Very Rare (+3)"), `attunement`, `attunementBy` ("Cleric or Paladin"), `description`, `variants` (keys of the specific items), `variant` (true for those) |
| `class-level` | `wizard-5` | `class`, `level` (also `SortOrder`), `proficiencyBonus`, `features` (names), `spellcasting` {`cantrips`, `prepared`, `slots` [9 numbers, levels 1-9], `pactMagic` (warlock: slots return on a Short Rest)}, `classSpecific` (as 5e-bits has it, e.g. `rage_count`, `arcane_recovery_levels`). Subclass levels aren't included. |

Monsters are shared, read-only rules entries. When the GM picks one for an encounter (#134), the app copies it into the GM's own monster library (`Monster`), where it can be changed.

**Monster search in the app (#134):** the encounter editor and Start combat / Add to combat have one search field over the GM's own monsters (their homebrew, listed first), the campaign's NPCs where offered, and the SRD monsters; the "Mine only" chip leaves the SRD out, including the GM's copies of SRD monsters: it shows only monsters they made (#266). The matches are one list in a container (at most half the screen tall, scrolling inside itself), a card each, tagged NPC, Yours or SRD (#266). SRD matches appear once something is typed, at most 10 at a time (the GM's copies first), and an SRD monster the GM has copied is listed only as the copy, still tagged SRD. A copy is marked by `Monster.SrdKey` (the SRD entry's key, sent as `srdKey` when it's created in `SaveMonster`, checked against `RulesEntry`, and kept through later edits; #266). `objects/SrdMonsterRepository.kt` downloads them with `GetKind/.../monster`, keeps a copy in the app's files (`rules-monster-<version>.json`) for offline use, and asks only for changes by revision. GM tools → Monsters → New monster has the same "Search the SRD" and "Browse the SRD" (#279: CR bands 0–1, 2–4, 5–10, 11–16, 17+, type with every swarm as "Swarm", and size, "Medium or small" counting as both); picking one fills the form in from `toLibraryMonster` and saves it with its `srdKey` when the GM saves. Adding an SRD monster from the encounter search saves a copy to the library straight away (`objects/SrdMonsters.toLibraryMonster`: HP, HP dice, AC, initiative bonus, CR, up to 12 actions that roll damage as attacks with their first damage dice, and the rest of the stat block as the `Abilities` text), so the tracker shows its stat block.

**Conditions and items in the app (#137):** `objects/SrdKindCache.kt` downloads one reference kind with `GetKind`, keeps a copy in the app's files (`rules-<kind>-<version>.json`) for offline use, and asks only for changes by revision; the monster search uses it too.
- *Conditions:* wherever a character's or combatant's conditions are shown as tags (party cards, the player's party list and turn order, the GM's selected character and combatant, the sheet's condition pill), tapping one opens its `condition` entry's rules text (`**bold**` shown in bold). Names are matched ignoring case and anything in brackets; a condition the SRD doesn't have ("Blessed") says so. Condition pickers have "What do conditions do?", listing all of them.
- *Items:* the GM's new item form (not editing) starts with "Search the SRD": a search over `equipment` and `magic-item` (needs a query, at most 10 matches, names starting with it first). Under it, "Browse the SRD" (#279) lists every item for ideas, with a name filter and Kind, Type (equipment by its categories: Weapons, Armour, Ammunition, Tools, else Adventuring gear; magic items by `category`) and Rarity chips (a magic item counts as every rarity its `rarity` text names, so "Uncommon (+1), Rare (+2), or Very Rare (+3)" is all three; "Rarity Varies" matches none). Tapping one shows its rules text and "Use this". Logic in `objects/SrdBrowse.kt`. Picking one fills the form in (`objects/SrdItems.toInventoryItem`), which the GM can then change; nothing is linked to the SRD entry afterwards. Equipment is mapped like starting equipment (#228): weapons get damage and properties, armour its base AC, packs their contents in the rules text, ammunition its quantity, the summary `line` as flavour text; anything whose description says it "regains XdY + Z Hit Points" becomes a consumable that heals that roll. Magic items get their category (Weapons, Armor, Potions as consumables, the rest Wondrous), rarity (null for "Rarity Varies"), attunement (and who may attune, in the rules text), a weapon's +N, and charges ("has 7 charges", at dawn when it says so). The lines a magic item's description starts with, repeating its type and rarity, are left out.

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
  "languages": ["elvish", "draconic"], "extraLanguages": [], "expertise": [], "alignment": "neutral-good",
  "spellChoices": { "class-cantrips": ["fire-bolt", "mage-hand", "light"], "class-spells": ["magic-missile", "shield", "sleep", "mage-armor", "detect-magic", "find-familiar"],
                    "wizard-prepared": ["magic-missile", "shield", "sleep", "mage-armor"],
                    "magic-initiate-background-cantrips": ["minor-illusion", "ray-of-frost"], "magic-initiate-background-spell": ["identify"] }
}
```

- `customBackground` (custom background only): `abilities`, `featKey`, `skills`, `tool`.
- `featChoices[].source` is `background` (the origin feat) or `species` (the Human's Versatile feat).
- `abilityMethod` is `standard`, `pointBuy` or `roll`. With `roll` the player rolls real dice and types the totals in (the app doesn't roll for players).
- **Starting equipment** (#228): `CharacterBuild.StartingEquipmentGiven` is 0 until the character first joins a campaign (`AddPlayerToCampaign`, or `CreateCharacterFromBuild` with a campaign code). In the same transaction as the join, the server makes the items of the `classEquipment` and `backgroundEquipment` packages and sets it to 1, so it happens once: rejoining or moving campaign makes nothing. Weapons get their damage and properties, armour its AC, everything its quantity and the entry's summary line as the description. Characters made with "Skip, just a name" have no build and get nothing.
- **Spells** (#275): `spellChoices` keeps the creator's picks by group (`wizard/CreatorSpells.kt`): `class-cantrips`, `class-spells` (a Wizard's 6 spellbook spells), `wizard-prepared`, `magic-initiate-<background|species>-cantrips` and `-spell`, `tome-cantrips`, `tome-rituals`. The counts come from the class's `class-level` entry for level 1, plus one cantrip for a Cleric's Thaumaturge or a Druid's Magician. Spells a species or invocation gives (High Elf, Drow, Wood Elf, Forest and Rock Gnome, Tiefling, Armor of Shadows, Pact of the Chain) aren't picks; the app adds them. The request's top-level `spells` [{`key`, `prepared`}] is what's saved on the sheet (`CharacterSheet.Spells`), checked like `SetCharacterSpells` (known spells, no repeats, at most 100). If the app couldn't load the spells, it sends none, and the player adds them on the Spells tab.
- The server checks the four keys exist in `RulesEntry` and the size (32,000 characters at most); the rest is the app's job. The sheet the app sends with it (HP, AC, final scores, gold, notes) is validated like any sheet, at level 1.

## Character spells (#136)

The sheet stores the character's spells in `CharacterSheet.Spells` as JSON, `[{"key": "fire-bolt", "prepared": true}]`, where `key` is a `spell` entry's key. `GET api/Player/GetCharacterSheet` returns them as `spells` [{`key`, `name`, `level`, `prepared`}] sorted by level then name (names from the newest rules version; cantrips are always prepared), plus `spellcastingClass`, `cantripsKnown` and `preparedSpells` from the class level table.

- `POST api/Player/SetCharacterSpells` replaces the whole list (owner, or the character's GM). At most 100 spells, no repeats, and every key must be a spell in the rules; the character needs a sheet. A sheet save doesn't touch the list, so it can't undo a change.
- **Levelling up** (#277): `POST api/Player/LevelUp` takes optional `newSpells` [{`key`, `prepared`}], added to the character's spells in the same transaction as the level (at most 20, known spells, no repeats, none already on the sheet). The app's level-up screen has a Spells step when the class table's row for the new level brings more cantrips or prepared spells than the current one (a Wizard always adds 2 spellbook spells), offering the class's spells up to the new highest slot level (`objects/LevelUpSpells.kt`). New spells are prepared while the new prepared count allows. Swapping out an old spell is left to the Spells tab.
- The app's Spells tab (`ui/screens/SpellBookParts.kt`) shows the save DC and attack bonus (spellcasting ability per class in `SrdSpells.SPELL_ABILITY`), the slots, the character's spells, and a lookup over the cached `spell` kind, filtered to the class and the highest level it can cast. The counts are a guide: the server doesn't stop a player going over them.

## Not covered yet

Swapping a known spell on level up, subclass spells, levels above 1 in the wizard, multiclassing, homebrew editing, portraits.
