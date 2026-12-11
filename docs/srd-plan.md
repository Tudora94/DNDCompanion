# SRD plan

Decisions: #133 (settled Dec 2026, see below). Build issues: #134 (import and monster lookup), #135 (spell slots, Hit Dice, short rests), #136 (spellbook), #137 (conditions reference and item catalogue).

## What's available (checked Dec 2026)

- **Licence.** SRD 5.2 (2024 rules) and SRD 5.1 (2014 rules) are both under **CC-BY-4.0**: free to use, including commercially, with attribution to Wizards of the Coast LLC. Irrevocable. https://dndbeyond.com/srd
- **The SRD is a subset.** For example, one subclass per class, and not every monster or spell. Anything else can only be homebrew entered by users.
- **The licence doesn't cover trademarks.** Don't use "D&D" or "Dungeons & Dragons" in the app or store name. The usual phrasing is "compatible with fifth edition". (Not legal advice.)
- **Machine-readable data:** the open-source 5e-bits project (https://github.com/5e-bits/5e-database, API at https://www.dnd5eapi.co) has both versions:

  | | 2024 (`/api/2024`) | 2014 (`/api/2014`) |
  |---|---|---|
  | Monsters | 341 | 334 |
  | Spells | 339 | 319 |
  | Classes | 12 | 12 |

  The data includes full monster stat blocks (AC, HP, hit dice, abilities, actions, resistances, senses, CR), spell slots per class level (for example, a level 3 Bard has 4 first-level and 2 second-level slots), and hit dice per class.

## Approach

The four questions in #133 are settled (Sheldon and Alex, Dec 2026); this is what we're building.

1. **2024 rules** (SRD 5.2.1), since that's what new players buy. A 2014 rules option isn't planned; reopen #133 if groups ask for it.
   Sheldon (Dec 2026, #135): a 2014 option may come later, so code that applies a rule the two versions differ on is marked `RULES VERSION` in a comment. The list so far:
   - **Long rest Hit Dice:** 2024 gives back every spent Hit Die, 2014 half (at least one). See `SessionSql.LongRest` and `SheetLogic.longRest`.
   - **Characters already carry their version:** `CharacterBuild.RulesVersion`, and the rules data is keyed by `RulesVersion`, so per-character rules have somewhere to come from. Characters made without the creator have no version and would need a default.
2. **Import into our SQL Server** with a one-off script from the 5e-bits JSON, not live calls to dnd5eapi.co. That's a free community service we don't control, and live calls wouldn't work offline at the table. The app caches what it uses: a character's spells and class table, a prepared encounter's monsters.
3. **Homebrew alongside the SRD** in the same tables, with a `Source` column (`SRD 5.2.1` or `Homebrew`). The DM's custom monsters and items, and players' non-SRD spells, appear in the same searches.
4. **Single-class characters first** (link the sheet to an SRD class, keeping free text as a fallback). Multiclass spell slots follow their own rules; add them later.
5. **Public release, with attribution.** The CC-BY-4.0 attribution and any other legal text live in the app's About section (Settings → About), and the store listing says "compatible with fifth edition", never "D&D".

## Order of work

**Done first:** the data itself (#204). Monsters, spells, conditions, equipment, magic items and class level tables are in `RulesEntry`, with search, per-kind download and single-entry endpoints; see `docs/rules-data.md`. The steps below are the app's use of it.

1. **Import and monster lookup** (#134): search when adding monsters, which fills HP, AC and initiative bonus, plus the full stat block from the tracker. DM-only, so it's contained.
2. **Spell slots, Hit Dice and short rests** (#135): needs the sheet linked to a class. Built: see `docs/decisions.md`.
3. **Spellbook and spell lookup** (#136): the lean canvas's "new players forget what their spells do". Built: the sheet's Spells tab, see `docs/rules-data.md`.
4. **Conditions reference and item catalogue** (#137): tap a condition for its rules text; "Start from the SRD" in the new item form. See `docs/rules-data.md`.

## Decisions (#133)

| Question | Decided |
|---|---|
| 2014 or 2024 rules? | 2024 (SRD 5.2.1). |
| Import into our database or bundle in the app? | Import into SQL Server (`RulesEntry`); the app caches it. |
| Homebrew alongside the SRD? | Yes, in the same tables, told apart by `Source`. |
| Public release? | Yes. Legal and attribution text is in the app's About section. |
