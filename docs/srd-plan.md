# SRD plan (draft for discussion)

Tracking issue: #133 (decisions). Build issues: #134 (import and monster lookup), #135 (spell slots, Hit Dice, short rests), #136 (spellbook), #137 (conditions reference and item catalogue).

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

## Recommended approach

1. **2024 rules by default**, since that's what new players buy, with a per-campaign "2014 rules" option later if groups ask.
2. **Import into our SQL Server** with a one-off script from the 5e-bits JSON, not live calls to dnd5eapi.co. That's a free community service we don't control, and live calls wouldn't work offline at the table. The app caches what it uses: a character's spells and class table, a prepared encounter's monsters.
3. **Homebrew alongside the SRD** in the same tables, with a `Source` column (`SRD 5.2` or `Homebrew`). The DM's custom monsters and items, and players' non-SRD spells, appear in the same searches.
4. **Single-class characters first** (link the sheet to an SRD class, keeping free text as a fallback). Multiclass spell slots follow their own rules; add them later.
5. **Attribution** shown in the app (an About screen) and in the store listing.

## Order of work

**Done first:** the data itself (#204). Monsters, spells, conditions, equipment, magic items and class level tables are in `RulesEntry`, with search, per-kind download and single-entry endpoints; see `docs/rules-data.md`. The steps below are the app's use of it.

1. **Import and monster lookup** (#134): search when adding monsters, which fills HP, AC and initiative bonus, plus the full stat block from the tracker. DM-only, so it's contained.
2. **Spell slots, Hit Dice and short rests** (#135): needs the sheet linked to a class.
3. **Spellbook and spell lookup** (#136): the lean canvas's "new players forget what their spells do".
4. **Conditions reference and item catalogue** (#137).

## Open questions (#133)

1. 2014 or 2024 rules, or both per campaign?
2. Import into our database (recommended) or bundle in the app?
3. Homebrew alongside the SRD?
4. Public release: attribution placement and the store name.
