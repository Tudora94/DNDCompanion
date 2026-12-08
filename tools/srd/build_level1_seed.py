#!/usr/bin/env python3
"""Generates SQL/SeedSrd521Level1Rules.sql: the SRD 5.2.1 rules a level 1 character needs, for the
character creation wizard (#162).

    python3 tools/srd/build_level1_seed.py > SQL/SeedSrd521Level1Rules.sql
    python3 tools/srd/build_level1_seed.py --json > DndApplication/app/src/test/resources/srd-5.2.1-rules.json

The --json output is the same entries as the server's GetRules response, for the app's unit tests.

Self-contained on purpose: the facts were checked against SRD 5.2.1 (pages 19-23, 28-94, 192-193) and
the open 5e-bits/5e-database 2024 data, then written out here, so re-running needs nothing downloaded.
The JSON shape of each kind of entry is described in docs/rules-data.md; the app's parser
(objects/wizard/RulesData.kt) must agree with it.

When you change anything here, bump SEED_TIME (any larger number, e.g. today's epoch seconds), so apps
that cached the old rules download them again.

SRD 5.2.1 is (c) Wizards of the Coast LLC, licensed CC-BY-4.0. See docs/srd-plan.md for the attribution.
"""
import json
import sys

RULES_VERSION = "srd-5.2.1"
SOURCE = "SRD 5.2.1"
SEED_TIME = 1796688000  # bump on every change

ABILITIES = [("str", "Strength"), ("dex", "Dexterity"), ("con", "Constitution"),
             ("int", "Intelligence"), ("wis", "Wisdom"), ("cha", "Charisma")]

SKILLS = [
    ("acrobatics", "Acrobatics", "dex"), ("animal-handling", "Animal Handling", "wis"),
    ("arcana", "Arcana", "int"), ("athletics", "Athletics", "str"), ("deception", "Deception", "cha"),
    ("history", "History", "int"), ("insight", "Insight", "wis"), ("intimidation", "Intimidation", "cha"),
    ("investigation", "Investigation", "int"), ("medicine", "Medicine", "wis"), ("nature", "Nature", "int"),
    ("perception", "Perception", "wis"), ("performance", "Performance", "cha"),
    ("persuasion", "Persuasion", "cha"), ("religion", "Religion", "int"),
    ("sleight-of-hand", "Sleight of Hand", "dex"), ("stealth", "Stealth", "dex"),
    ("survival", "Survival", "wis"),
]

# category: artisan, instrument, gaming or other
# (key, name, category). Each tool's SRD equipment entry (#228) has the same key unless TOOL_EQUIPMENT says otherwise.
TOOLS = [
    ("alchemists-supplies", "Alchemist's Supplies", "artisan"), ("brewers-supplies", "Brewer's Supplies", "artisan"),
    ("calligraphers-supplies", "Calligrapher's Supplies", "artisan"), ("carpenters-tools", "Carpenter's Tools", "artisan"),
    ("cartographers-tools", "Cartographer's Tools", "artisan"), ("cobblers-tools", "Cobbler's Tools", "artisan"),
    ("cooks-utensils", "Cook's Utensils", "artisan"), ("glassblowers-tools", "Glassblower's Tools", "artisan"),
    ("jewelers-tools", "Jeweler's Tools", "artisan"), ("leatherworkers-tools", "Leatherworker's Tools", "artisan"),
    ("masons-tools", "Mason's Tools", "artisan"), ("painters-supplies", "Painter's Supplies", "artisan"),
    ("potters-tools", "Potter's Tools", "artisan"), ("smiths-tools", "Smith's Tools", "artisan"),
    ("tinkers-tools", "Tinker's Tools", "artisan"), ("weavers-tools", "Weaver's Tools", "artisan"),
    ("woodcarvers-tools", "Woodcarver's Tools", "artisan"),
    ("bagpipes", "Bagpipes", "instrument"), ("drum", "Drum", "instrument"), ("dulcimer", "Dulcimer", "instrument"),
    ("flute", "Flute", "instrument"), ("horn", "Horn", "instrument"), ("lute", "Lute", "instrument"),
    ("lyre", "Lyre", "instrument"), ("pan-flute", "Pan Flute", "instrument"), ("shawm", "Shawm", "instrument"),
    ("viol", "Viol", "instrument"),
    ("dice-set", "Dice Set", "gaming"), ("dragonchess-set", "Dragonchess Set", "gaming"),
    ("playing-card-set", "Playing Card Set", "gaming"), ("three-dragon-ante-set", "Three-Dragon Ante Set", "gaming"),
    ("disguise-kit", "Disguise Kit", "other"), ("forgery-kit", "Forgery Kit", "other"),
    ("herbalism-kit", "Herbalism Kit", "other"), ("navigators-tools", "Navigator's Tools", "other"),
    ("poisoners-kit", "Poisoner's Kit", "other"), ("thieves-tools", "Thieves' Tools", "other"),
]

TOOL_EQUIPMENT = {"cartographers-tools": "cartographer-tools", "dice-set": "dice", "dragonchess-set": "dragonchess",
                  "playing-card-set": "playing-cards", "three-dragon-ante-set": "three-dragon-ante"}

# (key, name, standard): standard languages are the ones anyone can pick at level 1.
LANGUAGES = [
    ("common", "Common", True), ("common-sign-language", "Common Sign Language", True),
    ("draconic", "Draconic", True), ("dwarvish", "Dwarvish", True), ("elvish", "Elvish", True),
    ("giant", "Giant", True), ("gnomish", "Gnomish", True), ("goblin", "Goblin", True),
    ("halfling", "Halfling", True), ("orc", "Orc", True),
    ("abyssal", "Abyssal", False), ("celestial", "Celestial", False), ("deep-speech", "Deep Speech", False),
    ("druidic", "Druidic", False), ("infernal", "Infernal", False), ("primordial", "Primordial", False),
    ("sylvan", "Sylvan", False), ("thieves-cant", "Thieves' Cant", False), ("undercommon", "Undercommon", False),
]

# (key, name, category, range, mastery, properties)
WEAPONS = [
    ("club", "Club", "simple", "melee", "Slow", ["light"]),
    ("dagger", "Dagger", "simple", "melee", "Nick", ["finesse", "light", "thrown"]),
    ("greatclub", "Greatclub", "simple", "melee", "Push", ["two-handed"]),
    ("handaxe", "Handaxe", "simple", "melee", "Vex", ["light", "thrown"]),
    ("javelin", "Javelin", "simple", "melee", "Slow", ["thrown"]),
    ("light-hammer", "Light Hammer", "simple", "melee", "Nick", ["light", "thrown"]),
    ("mace", "Mace", "simple", "melee", "Sap", []),
    ("quarterstaff", "Quarterstaff", "simple", "melee", "Topple", ["versatile"]),
    ("sickle", "Sickle", "simple", "melee", "Nick", ["light"]),
    ("spear", "Spear", "simple", "melee", "Sap", ["thrown", "versatile"]),
    ("dart", "Dart", "simple", "ranged", "Vex", ["finesse", "thrown"]),
    ("light-crossbow", "Light Crossbow", "simple", "ranged", "Slow", ["ammunition", "loading", "two-handed"]),
    ("shortbow", "Shortbow", "simple", "ranged", "Vex", ["ammunition", "two-handed"]),
    ("sling", "Sling", "simple", "ranged", "Slow", ["ammunition"]),
    ("battleaxe", "Battleaxe", "martial", "melee", "Topple", ["versatile"]),
    ("flail", "Flail", "martial", "melee", "Sap", []),
    ("glaive", "Glaive", "martial", "melee", "Graze", ["heavy", "reach", "two-handed"]),
    ("greataxe", "Greataxe", "martial", "melee", "Cleave", ["heavy", "two-handed"]),
    ("greatsword", "Greatsword", "martial", "melee", "Graze", ["heavy", "two-handed"]),
    ("halberd", "Halberd", "martial", "melee", "Cleave", ["heavy", "reach", "two-handed"]),
    ("lance", "Lance", "martial", "melee", "Topple", ["heavy", "reach", "two-handed"]),
    ("longsword", "Longsword", "martial", "melee", "Sap", ["versatile"]),
    ("maul", "Maul", "martial", "melee", "Topple", ["heavy", "two-handed"]),
    ("morningstar", "Morningstar", "martial", "melee", "Sap", []),
    ("pike", "Pike", "martial", "melee", "Push", ["heavy", "reach", "two-handed"]),
    ("rapier", "Rapier", "martial", "melee", "Vex", ["finesse"]),
    ("scimitar", "Scimitar", "martial", "melee", "Nick", ["finesse", "light"]),
    ("shortsword", "Shortsword", "martial", "melee", "Vex", ["finesse", "light"]),
    ("trident", "Trident", "martial", "melee", "Topple", ["thrown", "versatile"]),
    ("war-pick", "War Pick", "martial", "melee", "Sap", ["versatile"]),
    ("warhammer", "Warhammer", "martial", "melee", "Push", ["versatile"]),
    ("whip", "Whip", "martial", "melee", "Slow", ["finesse", "reach"]),
    ("blowgun", "Blowgun", "martial", "ranged", "Vex", ["ammunition", "loading"]),
    ("hand-crossbow", "Hand Crossbow", "martial", "ranged", "Vex", ["ammunition", "light", "loading"]),
    ("heavy-crossbow", "Heavy Crossbow", "martial", "ranged", "Push", ["ammunition", "heavy", "loading", "two-handed"]),
    ("longbow", "Longbow", "martial", "ranged", "Slow", ["ammunition", "heavy", "two-handed"]),
    ("musket", "Musket", "martial", "ranged", "Slow", ["ammunition", "loading", "two-handed"]),
    ("pistol", "Pistol", "martial", "ranged", "Vex", ["ammunition", "loading"]),
]

ALIGNMENTS = [
    ("lawful-good", "Lawful Good"), ("neutral-good", "Neutral Good"), ("chaotic-good", "Chaotic Good"),
    ("lawful-neutral", "Lawful Neutral"), ("neutral", "Neutral"), ("chaotic-neutral", "Chaotic Neutral"),
    ("lawful-evil", "Lawful Evil"), ("neutral-evil", "Neutral Evil"), ("chaotic-evil", "Chaotic Evil"),
]
EVIL = {"lawful-evil", "neutral-evil", "chaotic-evil"}


def opt(key, name, description=""):
    o = {"key": key, "name": name}
    if description:
        o["description"] = description
    return o


def ability_choice(key="spellAbility", label="Spellcasting ability for species magic"):
    return {"key": key, "label": label, "count": 1,
            "options": [opt("int", "INT"), opt("wis", "WIS"), opt("cha", "CHA")]}


# ---- Feats: origin feats (backgrounds, Human Versatile) and Fighter's Fighting Style feats ------------------

FEATS = [
    ("alert", "Alert", "origin",
     "**Initiative Proficiency.** When you roll Initiative, you can add your Proficiency Bonus to the roll.\n"
     "**Initiative Swap.** Immediately after you roll Initiative, you can swap your Initiative with the Initiative "
     "of one willing ally in the same combat. You can't make this swap if you or the ally has the Incapacitated condition.",
     []),
    ("magic-initiate", "Magic Initiate", "origin",
     "**Two Cantrips.** You learn two cantrips of your choice from the Cleric, Druid, or Wizard spell list. "
     "Intelligence, Wisdom, or Charisma is your spellcasting ability for this feat's spells (choose when you select this feat).\n"
     "**Level 1 Spell.** Choose a level 1 spell from the same list you selected for this feat's cantrips. You always "
     "have that spell prepared. You can cast it once without a spell slot, and you regain the ability to cast it in "
     "that way when you finish a Long Rest. You can also cast the spell using any spell slots you have.\n"
     "**Spell Change.** Whenever you gain a new level, you can replace one of the spells you chose for this feat with "
     "a different spell of the same level from the chosen spell list.",
     [{"key": "spellList", "label": "Spell list", "count": 1,
       "options": [opt("cleric", "Cleric"), opt("druid", "Druid"), opt("wizard", "Wizard")]},
      ability_choice("ability", "Spellcasting ability")]),
    ("savage-attacker", "Savage Attacker", "origin",
     "Once per turn when you hit a target with a weapon, you can roll the weapon's damage dice twice and use either "
     "roll against the target.",
     []),
    ("skilled", "Skilled", "origin",
     "You gain proficiency in any combination of three skills or tools of your choice.",
     [{"key": "proficiencies", "label": "Skills or tools", "count": 3, "optionsFrom": ["skill", "tool"],
       "grants": "proficiency"}]),
    ("archery", "Archery", "fighting-style", "You gain a +2 bonus to attack rolls you make with Ranged weapons.", []),
    ("defense", "Defense", "fighting-style",
     "While you're wearing Light, Medium, or Heavy armor, you gain a +1 bonus to Armor Class.", []),
    ("great-weapon-fighting", "Great Weapon Fighting", "fighting-style",
     "When you roll damage for an attack you make with a Melee weapon that you are holding with two hands, you can "
     "treat any 1 or 2 on a damage die as a 3. The weapon must have the Two-Handed or Versatile property to gain this benefit.",
     []),
    ("two-weapon-fighting", "Two-Weapon Fighting", "fighting-style",
     "When you make an extra attack as a result of using a weapon that has the Light property, you can add your "
     "ability modifier to the damage of that attack if you aren't already adding it to the damage.",
     []),
]


# ---- Classes ------------------------------------------------------------------------------------------------

def equipment(*packages):
    """packages: (key, description, gold) or (key, description, gold, items). items (#228) are what the server
    creates when the character joins a campaign: see item(), focus(), placeholder() and chosen_tool()."""
    out = []
    for k, d, g, *rest in packages:
        p = {"key": k, "description": d, "gold": g}
        if rest and rest[0]:
            p["items"] = rest[0]
        out.append(p)
    return out


def item(key, quantity=1, name=None):
    """An SRD equipment entry (kind "equipment", SeedSrd521Reference.sql), optionally under another name."""
    i = {"key": key, "quantity": quantity}
    if name:
        i["name"] = name
    return i


def focus(key, name):
    """A spellcasting focus the package names, e.g. "Arcane Focus (crystal)": the SRD item, under that name."""
    return item(key, 1, name)


def placeholder(name, description):
    """An item with no single SRD entry (the player picks which one, e.g. a Holy Symbol): a plain gear item."""
    return {"name": name, "description": description, "quantity": 1}


def chosen_tool(source):
    """The tool the player chose in the wizard: "class" = the first of the build's classTools, "background" = its
    backgroundTool. Made from that tool's SRD equipment entry (the tool entry's "equipment" key)."""
    return {"chosenTool": source, "quantity": 1}


HOLY_SYMBOL = placeholder("Holy Symbol", "An amulet, emblem or reliquary: your choice. A spellcasting focus for "
                                         "Cleric and Paladin spells.")


def array(s, d, c, i, w, ch):
    return {"str": s, "dex": d, "con": c, "int": i, "wis": w, "cha": ch}


ALL_MARTIAL = {"martial": True, "meleeOnly": False}

CLASSES = [
    dict(key="barbarian", name="Barbarian", hitDie=12, primary=["str"], saves=["str", "con"],
         description="A fierce warrior who channels primal rage.",
         weapons="Simple and Martial weapons", armor="Light and Medium armor, Shields",
         skillChoice={"count": 2, "from": ["animal-handling", "athletics", "intimidation", "nature", "perception", "survival"]},
         masteryCount=2, masteryFilter={"martial": True, "meleeOnly": True},
         unarmoredDefense="con",
         equipment=equipment(("A", "Greataxe, 4 Handaxes, Explorer's Pack and 15 GP", 15,
                                [item("greataxe"), item("handaxe", 4), item("explorers-pack")]), ("B", "75 GP", 75)),
         standardArray=array(15, 13, 14, 10, 12, 8)),
    dict(key="bard", name="Bard", hitDie=8, primary=["cha"], saves=["dex", "cha"],
         description="A performer whose music and words weave magic.",
         weapons="Simple weapons", armor="Light armor",
         skillChoice={"count": 3, "from": []},
         toolChoice={"count": 3, "categories": ["instrument"], "label": "Musical instruments"},
         equipment=equipment(("A", "Leather Armor, 2 Daggers, a Musical Instrument of your choice, Entertainer's Pack and 19 GP", 19,
                              [item("leather-armor"), item("dagger", 2), chosen_tool("class"), item("entertainers-pack")]),
                             ("B", "90 GP", 90)),
         standardArray=array(8, 14, 12, 13, 10, 15)),
    dict(key="cleric", name="Cleric", hitDie=8, primary=["wis"], saves=["wis", "cha"],
         description="A priest who wields divine magic in service of a god.",
         weapons="Simple weapons", armor="Light and Medium armor, Shields",
         skillChoice={"count": 2, "from": ["history", "insight", "medicine", "persuasion", "religion"]},
         options=[{"key": "divine-order", "label": "Divine Order", "count": 1, "options": [
             opt("protector", "Protector", "Trained for battle: you gain proficiency with Martial weapons and training with Heavy armor."),
             opt("thaumaturge", "Thaumaturge", "You know one extra Cleric cantrip, and you add your Wisdom modifier (minimum +1) to Intelligence (Arcana or Religion) checks."),
         ]}],
         equipment=equipment(("A", "Chain Shirt, Shield, Mace, Holy Symbol, Priest's Pack and 7 GP", 7,
                                [item("chain-shirt"), item("shield"), item("mace"), HOLY_SYMBOL, item("priests-pack")]), ("B", "110 GP", 110)),
         standardArray=array(14, 8, 13, 10, 15, 12)),
    dict(key="druid", name="Druid", hitDie=8, primary=["wis"], saves=["int", "wis"],
         description="A priest of the Old Faith who wields the powers of nature.",
         weapons="Simple weapons", armor="Light armor, Shields",
         skillChoice={"count": 2, "from": ["arcana", "animal-handling", "insight", "medicine", "nature", "perception", "religion", "survival"]},
         fixedTools=["herbalism-kit"], fixedLanguages=["druidic"],
         options=[{"key": "primal-order", "label": "Primal Order", "count": 1, "options": [
             opt("magician", "Magician", "You know one extra Druid cantrip, and you add your Wisdom modifier (minimum +1) to Intelligence (Arcana or Nature) checks."),
             opt("warden", "Warden", "Trained for battle: you gain proficiency with Martial weapons and training with Medium armor."),
         ]}],
         equipment=equipment(("A", "Leather Armor, Shield, Sickle, Druidic Focus (Quarterstaff), Explorer's Pack, Herbalism Kit and 9 GP", 9,
                              [item("leather-armor"), item("shield"), item("sickle"), focus("quarterstaff", "Quarterstaff (Druidic Focus)"),
                               item("explorers-pack"), item("herbalism-kit")]),
                             ("B", "50 GP", 50)),
         standardArray=array(8, 12, 14, 13, 15, 10)),
    dict(key="fighter", name="Fighter", hitDie=10, primary=["str", "dex"], saves=["str", "con"],
         description="A master of martial combat, skilled with many weapons and armor.",
         weapons="Simple and Martial weapons", armor="Light, Medium and Heavy armor, Shields",
         skillChoice={"count": 2, "from": ["acrobatics", "animal-handling", "athletics", "history", "insight", "intimidation", "perception", "survival"]},
         masteryCount=3, masteryFilter=ALL_MARTIAL,
         options=[{"key": "fighting-style", "label": "Fighting Style feat", "count": 1, "grants": "feat",
                   "options": [opt("archery", "Archery"), opt("defense", "Defense"),
                               opt("great-weapon-fighting", "Great Weapon Fighting"), opt("two-weapon-fighting", "Two-Weapon Fighting")]}],
         equipment=equipment(("A", "Chain Mail, Greatsword, Flail, 8 Javelins, Dungeoneer's Pack and 4 GP", 4,
                              [item("chain-mail"), item("greatsword"), item("flail"), item("javelin", 8), item("dungeoneer-pack")]),
                             ("B", "Studded Leather Armor, Scimitar, Shortsword, Longbow, 20 Arrows, Quiver, Dungeoneer's Pack and 11 GP", 11,
                              [item("studded-leather-armor"), item("scimitar"), item("shortsword"), item("longbow"), item("arrows", 20),
                               item("quiver"), item("dungeoneer-pack")]),
                             ("C", "155 GP", 155)),
         standardArray=array(15, 14, 13, 8, 10, 12)),
    dict(key="monk", name="Monk", hitDie=8, primary=["dex", "wis"], saves=["str", "dex"],
         description="A martial artist who harnesses the power of the body.",
         weapons="Simple weapons, and Martial weapons that have the Light property", armor="None",
         skillChoice={"count": 2, "from": ["acrobatics", "athletics", "history", "insight", "religion", "stealth"]},
         toolChoice={"count": 1, "categories": ["artisan", "instrument"], "label": "Artisan's tools or a musical instrument"},
         unarmoredDefense="wis",
         equipment=equipment(("A", "Spear, 5 Daggers, the Artisan's Tools or Musical Instrument you chose, Explorer's Pack and 11 GP", 11,
                              [item("spear"), item("dagger", 5), chosen_tool("class"), item("explorers-pack")]),
                             ("B", "50 GP", 50)),
         standardArray=array(12, 15, 13, 10, 14, 8)),
    dict(key="paladin", name="Paladin", hitDie=10, primary=["str", "cha"], saves=["wis", "cha"],
         description="A holy warrior bound to a sacred oath.",
         weapons="Simple and Martial weapons", armor="Light, Medium and Heavy armor, Shields",
         skillChoice={"count": 2, "from": ["athletics", "insight", "intimidation", "medicine", "persuasion", "religion"]},
         masteryCount=2, masteryFilter=ALL_MARTIAL,
         equipment=equipment(("A", "Chain Mail, Shield, Longsword, 6 Javelins, Holy Symbol, Priest's Pack and 9 GP", 9,
                              [item("chain-mail"), item("shield"), item("longsword"), item("javelin", 6), HOLY_SYMBOL, item("priests-pack")]), ("B", "150 GP", 150)),
         standardArray=array(15, 10, 13, 8, 12, 14)),
    dict(key="ranger", name="Ranger", hitDie=10, primary=["dex", "wis"], saves=["str", "dex"],
         description="A wandering warrior who uses martial prowess and nature magic.",
         weapons="Simple and Martial weapons", armor="Light and Medium armor, Shields",
         skillChoice={"count": 3, "from": ["animal-handling", "athletics", "insight", "investigation", "nature", "perception", "stealth", "survival"]},
         masteryCount=2, masteryFilter=ALL_MARTIAL,
         equipment=equipment(("A", "Studded Leather Armor, Scimitar, Shortsword, Longbow, 20 Arrows, Quiver, Druidic Focus (sprig of mistletoe), Explorer's Pack and 7 GP", 7,
                              [item("studded-leather-armor"), item("scimitar"), item("shortsword"), item("longbow"), item("arrows", 20),
                               item("quiver"), focus("sprig-of-mistletoe", "Sprig of Mistletoe (Druidic Focus)"), item("explorers-pack")]),
                             ("B", "150 GP", 150)),
         standardArray=array(12, 15, 13, 8, 14, 10)),
    dict(key="rogue", name="Rogue", hitDie=8, primary=["dex"], saves=["dex", "int"],
         description="A dexterous expert in stealth and subterfuge.",
         weapons="Simple weapons, and Martial weapons that have the Finesse or Light property", armor="Light armor",
         skillChoice={"count": 4, "from": ["acrobatics", "athletics", "deception", "insight", "intimidation", "investigation",
                                            "perception", "performance", "persuasion", "sleight-of-hand", "stealth"]},
         fixedTools=["thieves-tools"], fixedLanguages=["thieves-cant"], extraLanguages=1, expertise=2,
         masteryCount=2, masteryFilter={"martial": True, "meleeOnly": False, "martialProperties": ["finesse", "light"]},
         equipment=equipment(("A", "Leather Armor, 2 Daggers, Shortsword, Shortbow, 20 Arrows, Quiver, Thieves' Tools, Burglar's Pack and 8 GP", 8,
                              [item("leather-armor"), item("dagger", 2), item("shortsword"), item("shortbow"), item("arrows", 20),
                               item("quiver"), item("thieves-tools"), item("burglars-pack")]),
                             ("B", "100 GP", 100)),
         standardArray=array(12, 15, 13, 14, 10, 8)),
    dict(key="sorcerer", name="Sorcerer", hitDie=6, primary=["cha"], saves=["con", "cha"],
         description="A spellcaster who draws on magic from an inborn gift.",
         weapons="Simple weapons", armor="None",
         skillChoice={"count": 2, "from": ["arcana", "deception", "insight", "intimidation", "persuasion", "religion"]},
         equipment=equipment(("A", "Spear, 2 Daggers, Arcane Focus (crystal), Dungeoneer's Pack and 28 GP", 28,
                              [item("spear"), item("dagger", 2), focus("crystal", "Crystal (Arcane Focus)"), item("dungeoneer-pack")]), ("B", "50 GP", 50)),
         standardArray=array(10, 13, 14, 8, 12, 15)),
    dict(key="warlock", name="Warlock", hitDie=8, primary=["cha"], saves=["wis", "cha"],
         description="A wielder of magic granted by a bargain with an otherworldly being.",
         weapons="Simple weapons", armor="Light armor",
         skillChoice={"count": 2, "from": ["arcana", "deception", "history", "intimidation", "investigation", "nature", "religion"]},
         options=[{"key": "eldritch-invocation", "label": "Eldritch Invocation", "count": 1, "options": [
             opt("armor-of-shadows", "Armor of Shadows", "You can cast Mage Armor on yourself without expending a spell slot."),
             opt("eldritch-mind", "Eldritch Mind", "You have Advantage on Constitution saving throws that you make to maintain Concentration."),
             opt("pact-of-the-blade", "Pact of the Blade", "As a Bonus Action, conjure a pact weapon in your hand or bond with a magic weapon you touch."),
             opt("pact-of-the-chain", "Pact of the Chain", "You learn Find Familiar and can cast it as a Magic action without a spell slot; your familiar can take a special form."),
             opt("pact-of-the-tome", "Pact of the Tome", "Conjure a Book of Shadows that gives you three extra cantrips and two level 1 ritual spells."),
         ]}],
         equipment=equipment(("A", "Leather Armor, Sickle, 2 Daggers, Arcane Focus (orb), Book (occult lore), Scholar's Pack and 15 GP", 15,
                              [item("leather-armor"), item("sickle"), item("dagger", 2), focus("orb", "Orb (Arcane Focus)"),
                               item("book", 1, "Book (occult lore)"), item("scholars-pack")]),
                             ("B", "100 GP", 100)),
         standardArray=array(8, 14, 13, 12, 10, 15)),
    dict(key="wizard", name="Wizard", hitDie=6, primary=["int"], saves=["int", "wis"],
         description="A scholarly magic-user who studies arcane lore.",
         weapons="Simple weapons", armor="None",
         skillChoice={"count": 2, "from": ["arcana", "history", "insight", "investigation", "medicine", "religion"]},
         equipment=equipment(("A", "2 Daggers, Arcane Focus (Quarterstaff), Robe, Spellbook, Scholar's Pack and 5 GP", 5,
                              [item("dagger", 2), focus("quarterstaff", "Quarterstaff (Arcane Focus)"), item("robe"), item("spellbook"),
                               item("scholars-pack")]), ("B", "55 GP", 55)),
         standardArray=array(8, 12, 13, 15, 14, 10)),
]

# ---- Backgrounds ---------------------------------------------------------------------------------------------

BACKGROUNDS = [
    dict(key="acolyte", name="Acolyte", abilities=["int", "wis", "cha"],
         feat={"key": "magic-initiate", "label": "Magic Initiate (Cleric)", "fixed": {"spellList": ["cleric"]}},
         skills=["insight", "religion"], tool={"fixed": "calligraphers-supplies"},
         equipment=equipment(("A", "Calligrapher's Supplies, Book (prayers), Holy Symbol, Parchment (10 sheets), Robe and 8 GP", 8,
                              [item("calligraphers-supplies"), item("book", 1, "Book (prayers)"), HOLY_SYMBOL, item("parchment", 10), item("robe")]), ("B", "50 GP", 50))),
    dict(key="criminal", name="Criminal", abilities=["dex", "con", "int"],
         feat={"key": "alert", "label": "Alert"},
         skills=["sleight-of-hand", "stealth"], tool={"fixed": "thieves-tools"},
         equipment=equipment(("A", "2 Daggers, Thieves' Tools, Crowbar, 2 Pouches, Traveler's Clothes and 16 GP", 16,
                              [item("dagger", 2), item("thieves-tools"), item("crowbar"), item("pouch", 2),
                               item("clothes-travelers", 1, "Traveler's Clothes")]), ("B", "50 GP", 50))),
    dict(key="sage", name="Sage", abilities=["con", "int", "wis"],
         feat={"key": "magic-initiate", "label": "Magic Initiate (Wizard)", "fixed": {"spellList": ["wizard"]}},
         skills=["arcana", "history"], tool={"fixed": "calligraphers-supplies"},
         equipment=equipment(("A", "Quarterstaff, Calligrapher's Supplies, Book (history), Parchment (8 sheets), Robe and 8 GP", 8,
                              [item("quarterstaff"), item("calligraphers-supplies"), item("book", 1, "Book (history)"), item("parchment", 8), item("robe")]), ("B", "50 GP", 50))),
    dict(key="soldier", name="Soldier", abilities=["str", "dex", "con"],
         feat={"key": "savage-attacker", "label": "Savage Attacker"},
         skills=["athletics", "intimidation"], tool={"categories": ["gaming"], "label": "a gaming set"},
         equipment=equipment(("A", "Spear, Shortbow, 20 Arrows, the Gaming Set you chose, Healer's Kit, Quiver, Traveler's Clothes and 14 GP", 14,
                              [item("spear"), item("shortbow"), item("arrows", 20), chosen_tool("background"), item("healers-kit"), item("quiver"),
                               item("clothes-travelers", 1, "Traveler's Clothes")]), ("B", "50 GP", 50))),
    dict(key="custom", name="Custom background", custom=True,
         description="Build your own: 3 abilities, an origin feat, 2 skills and a tool. Use this for backgrounds "
                     "from other books, with your GM's OK.",
         equipment=equipment(("B", "50 GP to spend on gear", 50))),
]

# ---- Species -------------------------------------------------------------------------------------------------

def trait(name, description):
    return {"name": name, "description": description}


DRAGONS = [("black", "Black", "Acid"), ("blue", "Blue", "Lightning"), ("brass", "Brass", "Fire"),
           ("bronze", "Bronze", "Lightning"), ("copper", "Copper", "Acid"), ("gold", "Gold", "Fire"),
           ("green", "Green", "Poison"), ("red", "Red", "Fire"), ("silver", "Silver", "Cold"), ("white", "White", "Cold")]

SPECIES = [
    dict(key="dragonborn", name="Dragonborn", sizes=["Medium"], speed=30, darkvision=60,
         traits=[trait("Draconic Ancestry", "Your dragon ancestor sets the damage type of your Breath Weapon and Damage Resistance."),
                 trait("Breath Weapon", "Replace one attack with a 15 ft Cone or 30 ft Line: Dex save, 1d10 damage (half on a success)."),
                 trait("Damage Resistance", "Resistance to your ancestry's damage type."),
                 trait("Darkvision", "60 feet."),
                 trait("Draconic Flight", "From level 5, sprout spectral wings for 10 minutes.")],
         choices=[{"key": "ancestry", "label": "Draconic Ancestry", "count": 1,
                   "options": [opt(k, n, f"{d} damage") for k, n, d in DRAGONS]}]),
    dict(key="dwarf", name="Dwarf", sizes=["Medium"], speed=30, darkvision=120, hpPerLevel=1,
         traits=[trait("Darkvision", "120 feet."),
                 trait("Dwarven Resilience", "Resistance to Poison damage; Advantage on saves against Poisoned."),
                 trait("Dwarven Toughness", "+1 Hit Point maximum, and +1 more every level."),
                 trait("Stonecunning", "Bonus Action: Tremorsense 60 ft for 10 minutes while on stone.")]),
    dict(key="elf", name="Elf", sizes=["Medium"], speed=30, darkvision=60,
         traits=[trait("Elven Lineage", "Drow, High Elf or Wood Elf magic."),
                 trait("Fey Ancestry", "Advantage vs Charmed."),
                 trait("Keen Senses", "Insight, Perception or Survival."),
                 trait("Trance", "Long Rest in 4 hours."),
                 trait("Darkvision", "60 feet.")],
         choices=[{"key": "lineage", "label": "Elven Lineage", "count": 1, "options": [
                      opt("drow", "Drow", "Darkvision 120 ft; you know Dancing Lights."),
                      opt("high-elf", "High Elf", "You know Prestidigitation, and can swap it for another Wizard cantrip after a Long Rest."),
                      {**opt("wood-elf", "Wood Elf", "Speed 35 ft; you know Druidcraft."), "speed": 35}]},
                  ability_choice(),
                  {"key": "keen-senses", "label": "Keen Senses skill", "count": 1, "grants": "skill",
                   "options": [opt("insight", "Insight"), opt("perception", "Perception"), opt("survival", "Survival")]}]),
    dict(key="gnome", name="Gnome", sizes=["Small"], speed=30, darkvision=60,
         traits=[trait("Gnomish Cunning", "Advantage on Intelligence, Wisdom and Charisma saves."),
                 trait("Gnomish Lineage", "Forest Gnome or Rock Gnome magic."),
                 trait("Darkvision", "60 feet.")],
         choices=[{"key": "lineage", "label": "Gnomish Lineage", "count": 1, "options": [
                      opt("forest-gnome", "Forest Gnome", "You know Minor Illusion, and can cast Speak with Animals without a slot."),
                      opt("rock-gnome", "Rock Gnome", "You know Mending and Prestidigitation, and can build tiny clockwork devices.")]},
                  ability_choice()]),
    dict(key="goliath", name="Goliath", sizes=["Medium"], speed=35,
         traits=[trait("Giant Ancestry", "A supernatural boon from your giant ancestors, usable Proficiency Bonus times per Long Rest."),
                 trait("Large Form", "From level 5, become Large for 10 minutes."),
                 trait("Powerful Build", "Advantage to end Grappled; carry as one size larger.")],
         choices=[{"key": "ancestry", "label": "Giant Ancestry", "count": 1, "options": [
                      opt("cloud", "Cloud's Jaunt", "Bonus Action: teleport up to 30 feet."),
                      opt("fire", "Fire's Burn", "On a hit, deal an extra 1d10 Fire damage."),
                      opt("frost", "Frost's Chill", "On a hit, deal an extra 1d6 Cold damage and reduce Speed by 10 ft."),
                      opt("hill", "Hill's Tumble", "On a hit, knock a Large or smaller creature Prone."),
                      opt("stone", "Stone's Endurance", "Reaction: reduce damage by 1d12 + CON modifier."),
                      opt("storm", "Storm's Thunder", "Reaction: deal 1d8 Thunder damage to a creature within 60 ft that hurt you.")]}]),
    dict(key="halfling", name="Halfling", sizes=["Small"], speed=30,
         traits=[trait("Brave", "Advantage vs Frightened."),
                 trait("Halfling Nimbleness", "Move through the space of larger creatures."),
                 trait("Luck", "Reroll a 1 on a D20 Test."),
                 trait("Naturally Stealthy", "Hide behind a creature larger than you.")]),
    dict(key="human", name="Human", sizes=["Medium", "Small"], speed=30,
         traits=[trait("Resourceful", "Heroic Inspiration after every Long Rest."),
                 trait("Skillful", "Proficiency in one skill of your choice."),
                 trait("Versatile", "An origin feat of your choice. Skilled is recommended.")],
         choices=[{"key": "size", "label": "Size", "count": 1, "grants": "size",
                   "options": [opt("Medium", "Medium"), opt("Small", "Small")]},
                  {"key": "skillful", "label": "Skillful: one skill", "count": 1, "grants": "skill", "optionsFrom": ["skill"]},
                  {"key": "versatile", "label": "Versatile: an origin feat", "count": 1, "grants": "feat", "optionsFrom": ["feat:origin"]}]),
    dict(key="orc", name="Orc", sizes=["Medium"], speed=30, darkvision=120,
         traits=[trait("Adrenaline Rush", "Dash as a Bonus Action and gain Temporary Hit Points."),
                 trait("Darkvision", "120 feet."),
                 trait("Relentless Endurance", "Drop to 1 Hit Point instead of 0, once per Long Rest.")]),
    dict(key="tiefling", name="Tiefling", sizes=["Medium", "Small"], speed=30, darkvision=60,
         traits=[trait("Fiendish Legacy", "Abyssal, Chthonic or Infernal magic and resistance."),
                 trait("Otherworldly Presence", "You know Thaumaturgy."),
                 trait("Darkvision", "60 feet.")],
         choices=[{"key": "size", "label": "Size", "count": 1, "grants": "size",
                   "options": [opt("Medium", "Medium"), opt("Small", "Small")]},
                  {"key": "legacy", "label": "Fiendish Legacy", "count": 1, "options": [
                      opt("abyssal", "Abyssal", "Resistance to Poison damage; you know Poison Spray."),
                      opt("chthonic", "Chthonic", "Resistance to Necrotic damage; you know Chill Touch."),
                      opt("infernal", "Infernal", "Resistance to Fire damage; you know Fire Bolt.")]},
                  ability_choice()]),
]


# ---- Output --------------------------------------------------------------------------------------------------

def rows():
    def entry(kind, key, name, sort, data):
        return (kind, key, name, sort, data)

    for i, (k, n) in enumerate(ABILITIES):
        yield entry("ability", k, n, i, {})
    for i, (k, n, a) in enumerate(SKILLS):
        yield entry("skill", k, n, i, {"ability": a})
    for i, (k, n, c) in enumerate(TOOLS):
        yield entry("tool", k, n, i, {"category": c, "equipment": TOOL_EQUIPMENT.get(k, k)})
    for i, (k, n, std) in enumerate(LANGUAGES):
        yield entry("language", k, n, i, {"standard": std})
    for i, (k, n, cat, rng, mastery, props) in enumerate(WEAPONS):
        yield entry("weapon", k, n, i, {"category": cat, "range": rng, "mastery": mastery, "properties": props})
    for i, (k, n) in enumerate(ALIGNMENTS):
        yield entry("alignment", k, n, i, {"evil": k in EVIL})
    for i, (k, n, t, desc, choices) in enumerate(FEATS):
        data = {"type": t, "description": desc}
        if choices:
            data["choices"] = choices
        yield entry("feat", k, n, i, data)
    for i, c in enumerate(CLASSES):
        c = dict(c)
        yield entry("class", c.pop("key"), c.pop("name"), i, c)
    for i, b in enumerate(BACKGROUNDS):
        b = dict(b)
        yield entry("background", b.pop("key"), b.pop("name"), i, b)
    for i, s in enumerate(SPECIES):
        s = dict(s)
        yield entry("species", s.pop("key"), s.pop("name"), i, s)


def check(all_rows):
    keys = {(k, key) for k, key, *_ in all_rows}
    skills = {key for k, key in keys if k == "skill"}
    tools = {key for k, key in keys if k == "tool"}
    feats = {key for k, key in keys if k == "feat"}
    langs = {key for k, key in keys if k == "language"}
    for kind, key, name, _, data in all_rows:
        where = f"{kind} {key}"
        if kind == "class":
            for s in data["skillChoice"]["from"]:
                assert s in skills, f"{where}: unknown skill {s}"
            for t in data.get("fixedTools", []):
                assert t in tools, f"{where}: unknown tool {t}"
            for lang in data.get("fixedLanguages", []):
                assert lang in langs, f"{where}: unknown language {lang}"
            assert set(data["standardArray"].values()) == {15, 14, 13, 12, 10, 8}, f"{where}: standard array"
            assert sorted(data["standardArray"].values()) == [8, 10, 12, 13, 14, 15], f"{where}: standard array"
            for o in data.get("options", []):
                if o.get("grants") == "feat":
                    for x in o["options"]:
                        assert x["key"] in feats, f"{where}: unknown feat {x['key']}"
        if kind == "background" and not data.get("custom"):
            assert len(data["abilities"]) == 3 and len(data["skills"]) == 2, where
            assert data["feat"]["key"] in feats, where
            for s in data["skills"]:
                assert s in skills, f"{where}: unknown skill {s}"
            if "fixed" in data["tool"]:
                assert data["tool"]["fixed"] in tools, where
        if kind == "species":
            for c in data.get("choices", []):
                if c.get("grants") == "skill" and "options" in c:
                    for x in c["options"]:
                        assert x["key"] in skills, f"{where}: unknown skill {x['key']}"
    assert len([1 for k, *_ in all_rows if k == "class"]) == 12
    check_equipment(all_rows)


def reference_equipment_keys():
    """The equipment keys in SQL/SeedSrd521Reference.sql (#204), which the server makes starting items from."""
    import os
    import re
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "SQL", "SeedSrd521Reference.sql")
    pattern = re.compile(r"VALUES \('" + RULES_VERSION + r"', 'equipment', '([^']+)'")
    with open(path, encoding="utf-8") as f:
        return {m.group(1) for line in f for m in [pattern.search(line)] if m}


def check_equipment(all_rows):
    """Every package that hands over gear lists it as items (#228), and every item exists in the reference seed."""
    known = reference_equipment_keys()
    assert known, "no equipment in SQL/SeedSrd521Reference.sql"
    for kind, key, name, _, data in all_rows:
        if kind == "tool":
            assert data["equipment"] in known, f"tool {key}: no equipment entry {data['equipment']}"
        if kind not in ("class", "background"):
            continue
        for p in data["equipment"]:
            where = f"{kind} {key} package {p['key']}"
            items = p.get("items", [])
            gold_only = p["description"].startswith(f"{p['gold']} GP")
            assert items or gold_only, f"{where}: gear but no items"
            for i in items:
                assert i.get("quantity", 0) >= 1, f"{where}: quantity"
                if "key" in i:
                    assert i["key"] in known, f"{where}: unknown equipment {i['key']}"
                elif "chosenTool" in i:
                    if i["chosenTool"] == "class":
                        assert data.get("toolChoice"), f"{where}: no tool choice to take the tool from"
                    else:
                        assert i["chosenTool"] == "background" and "categories" in data.get("tool", {}), where
                else:
                    assert i.get("name") and i.get("description"), f"{where}: placeholder needs a name and description"


def sql_str(s):
    # sqlcmd treats $( as a variable reference; the data has no reason to contain it.
    assert "$(" not in s, s
    return "N'" + s.replace("'", "''") + "'"


def main():
    all_rows = list(rows())
    check(all_rows)
    out = sys.stdout
    if "--json" in sys.argv[1:]:
        entries = [{"kind": k, "key": key, "name": n, "source": SOURCE, "sortOrder": sort, "data": d}
                   for k, key, n, sort, d in all_rows]
        json.dump({"rulesVersion": RULES_VERSION, "revision": f"{SEED_TIME}-{len(entries)}", "entries": entries},
                  out, ensure_ascii=False, indent=1)
        out.write("\n")
        return
    kinds = ", ".join(f"'{k}'" for k in dict.fromkeys(k for k, *_ in all_rows))
    out.write(f"""-- GENERATED by tools/srd/build_level1_seed.py. Don't edit by hand: change the script and re-run it.
--
-- SRD 5.2.1 rules for level 1 character creation (#162): classes, backgrounds, species, origin and Fighting
-- Style feats, skills, tools, languages, weapons (for Weapon Mastery) and alignments. The JSON in DataJson is
-- described in docs/rules-data.md.
--
-- This work includes material from the System Reference Document 5.2.1 ("SRD 5.2.1") by Wizards of the Coast
-- LLC, available at https://www.dndbeyond.com/srd. The SRD 5.2.1 is licensed under the Creative Commons
-- Attribution 4.0 International License, available at https://creativecommons.org/licenses/by/4.0/legalcode.
--
-- Re-runnable: replaces the '{SOURCE}' rows of these kinds in rules version '{RULES_VERSION}' and leaves every other
-- row alone (the reference content from SeedSrd521Reference.sql, homebrew). Needs CreateRulesTables.sql first.
USE DndDb
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;

DELETE FROM dbo.RulesEntry WHERE RulesVersion = '{RULES_VERSION}' AND Source = {sql_str(SOURCE)} AND Kind IN ({kinds});

""")
    for kind, key, name, sort, data in all_rows:
        js = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
        out.write("INSERT INTO dbo.RulesEntry (RulesVersion, Kind, EntryKey, Name, Source, SortOrder, DataJson, UpdateTime) VALUES "
                  f"('{RULES_VERSION}', '{kind}', '{key}', {sql_str(name)}, {sql_str(SOURCE)}, {sort}, {sql_str(js)}, {SEED_TIME});\n")
    out.write("\nCOMMIT;\nGO\n")


if __name__ == "__main__":
    main()
