#!/usr/bin/env python3
"""Generates SQL/SeedSrd521Reference.sql: the SRD 5.2.1 reference content the app looks things up in (#204):
monsters, spells, conditions, equipment, magic items and each class's level table (with spell slots).

    git clone https://github.com/5e-bits/5e-database.git /tmp/5e-database
    git -C /tmp/5e-database checkout <PINNED_COMMIT below>
    python3 -I tools/srd/build_reference_seed.py /tmp/5e-database > SQL/SeedSrd521Reference.sql

The data comes from the open 5e-bits/5e-database project's 2024 (SRD 5.2.1) files at a pinned commit. Each
file's SHA-256 is checked, so re-running gives the same SQL; to move to a newer commit, update PINNED_COMMIT and
the hashes together, check the differences, and bump SEED_TIME.

Only the fields the app needs are kept, in the shapes described in docs/rules-data.md ("Reference kinds"). The
level 1 character creation rules are a separate seed (build_level1_seed.py); each seed replaces only its own kinds.

SRD 5.2.1 is (c) Wizards of the Coast LLC, licensed CC-BY-4.0. 5e-bits/5e-database is MIT-licensed.
"""
import hashlib
import json
import os
import sys
from fractions import Fraction

RULES_VERSION = "srd-5.2.1"
SOURCE = "SRD 5.2.1"
SEED_TIME = 1796515200  # bump on every change, so apps that cached a kind download it again

PINNED_COMMIT = "a6212beb4b278917c2cff41c2b04c4ef4f3e0d6f"
FILES = {
    "5e-SRD-Monsters.json": "34ec39f2b384a5e1ed11ac6d9e17601a19579ed67fd1775d21588d186714346f",
    "5e-SRD-Spells.json": "16aa8e47a84c6b21ccc101c1ee7ab5b8a026da940985bc826b6b58aa1fe0b6bc",
    "5e-SRD-Conditions.json": "8c1d49897efa0f8cfd366f36f8cee62ed10b1bff051d3c6ce5827dfbb02a737a",
    "5e-SRD-Equipment.json": "4219c83f945f2c1a9a0029ee1bd8ff492d70d1eefd8d42546630ef6b5eef4f22",
    "5e-SRD-Magic-Items.json": "c97abb7d570656f9329007f17d5bb4fddbe0d65d62abd141f66c1ff3b9c39d2f",
    "5e-SRD-Levels.json": "963a7b1c597e51f2d6e22068940344193fbb78bf2f0a81274777dec06b3a3fb1",
}

# The kinds this seed owns. GetRules leaves them out (the wizard doesn't need them); the app fetches them by kind.
KINDS = ["monster", "spell", "condition", "equipment", "magic-item", "class-level"]

ABILITIES = ["str", "dex", "con", "int", "wis", "cha"]
ABILITY_FIELDS = dict(zip(ABILITIES, ["strength", "dexterity", "constitution", "intelligence", "wisdom", "charisma"]))


def load(root):
    data = {}
    for name, digest in FILES.items():
        path = os.path.join(root, "src", "2024", "en", name)
        with open(path, "rb") as f:
            raw = f.read()
        actual = hashlib.sha256(raw).hexdigest()
        if actual != digest:
            sys.exit(f"{name} doesn't match the pinned data (sha256 {actual}). Check out commit {PINNED_COMMIT}.")
        data[name] = json.loads(raw)
    return data


def modifier(score):
    return (score - 10) // 2


def signed(n):
    return f"+{n}" if n >= 0 else str(n)


def cr_text(cr):
    return str(Fraction(cr).limit_denominator(8)) if cr < 1 else str(int(cr))


def usage_text(usage):
    if not usage:
        return None
    kind = usage.get("type")
    if kind == "per day":
        return f"{usage['times']}/Day"
    if kind == "recharge on roll":
        low = usage.get("min_value", 6)
        return "Recharge 6" if low >= 6 else f"Recharge {low}–6"
    if kind == "recharge after rest":
        rests = usage.get("rest_types") or []
        return "Recharges after a " + " or ".join(r.capitalize() for r in rests) + " Rest" if rests else "Recharges after a rest"
    return None


def feature(a):
    """A trait or action: name, the rules text, and for attacks the bonus and damage the tracker can use."""
    out = {"name": a["name"], "desc": a.get("desc", "")}
    usage = usage_text(a.get("usage"))
    if usage:
        out["usage"] = usage
    if "attack_bonus" in a:
        out["attackBonus"] = a["attack_bonus"]
    damage = [f"{d['damage_dice']} {d['damage_type']['name'].lower()}" for d in a.get("damage", []) if "damage_dice" in d and "damage_type" in d]
    if damage:
        out["damage"] = damage
    return out


def speed_text(speed):
    parts = []
    if "walk" in speed:
        parts.append(speed["walk"])
    for k in ("burrow", "climb", "fly", "swim"):
        if k in speed:
            parts.append(f"{k.capitalize() if not parts else k} {speed[k]}" + (" (hover)" if k == "fly" and speed.get("hover") else ""))
    return ", ".join(parts)


def monster(m):
    ac = m["armor_class"][0]
    scores = {a: m[f] for a, f in ABILITY_FIELDS.items()}
    saves, skills = {}, {}
    for p in m.get("proficiencies", []):
        idx, name = p["proficiency"]["index"], p["proficiency"]["name"]
        if idx.startswith("saving-throw-"):
            saves[idx.rsplit("-", 1)[1]] = p["value"]
        elif idx.startswith("skill-"):
            skills[name.split(": ", 1)[1]] = p["value"]
    senses = m["senses"]
    sense_text = ", ".join(f"{k.capitalize()} {v}" for k, v in senses.items() if k != "passive_perception")
    cr = cr_text(m["challenge_rating"])
    out = {
        "line": f"CR {cr} · {m['size']} {m['type']} · {m['hit_points']} HP · AC {ac['value']}",
        "size": m["size"], "type": m["type"], "alignment": m["alignment"],
        "ac": ac["value"], "hp": m["hit_points"], "hpDice": m.get("hit_points_roll") or m["hit_dice"],
        "speed": speed_text(m["speed"]),
        "abilities": scores,
        "initiativeBonus": modifier(scores["dex"]),
        "cr": cr, "xp": m.get("xp", 0), "proficiencyBonus": m.get("proficiency_bonus", 2),
        "passivePerception": senses.get("passive_perception", 10 + modifier(scores["wis"])),
        "languages": m.get("languages", ""),
    }
    if ac.get("armor"):
        out["acNote"] = ", ".join(x["name"] for x in ac["armor"])
    for key, value in [("saves", saves), ("skills", skills)]:
        if value:
            out[key] = value
    for key, field in [("vulnerabilities", "damage_vulnerabilities"), ("resistances", "damage_resistances"), ("immunities", "damage_immunities")]:
        if m.get(field):
            out[key] = m[field]
    if m.get("condition_immunities"):
        out["conditionImmunities"] = [c["name"] for c in m["condition_immunities"]]
    if sense_text:
        out["senses"] = sense_text
    for key, field in [("traits", "special_abilities"), ("actions", "actions"), ("bonusActions", "bonus_actions"),
                       ("reactions", "reactions"), ("legendaryActions", "legendary_actions")]:
        if m.get(field):
            out[key] = [feature(a) for a in m[field]]
    if m.get("gear"):
        out["gear"] = m["gear"]
    return out


def spell(s):
    level, school = s["level"], s["school"]["name"]
    classes = [c["index"] for c in s["classes"]]
    kind = f"{school} cantrip" if level == 0 else f"Level {level} {school.lower()}"
    components = ", ".join(s["components"]) + (f" ({s['material']})" if s.get("material") else "")
    out = {
        "line": kind + " · " + ", ".join(c["name"] for c in s["classes"]),
        "level": level, "school": school, "classes": classes,
        "castingTime": s["casting_time"], "ritual": s["ritual"], "range": s["range"], "components": components,
        "duration": s["duration"], "concentration": s["concentration"], "description": s["description"],
    }
    if s.get("higher_level"):
        out["higherLevel"] = s["higher_level"]
    if s.get("attack_type"):
        out["attackType"] = s["attack_type"]
    damage_type = (s.get("damage") or {}).get("damage_type")
    if damage_type:
        out["damageType"] = damage_type["name"]
    return out


def money(cost):
    return f"{cost['quantity']} {cost['unit']}" if cost else ""


def range_text(r):
    return f"{r['normal']}/{r['long']} ft." if r.get("long") else f"{r['normal']} ft."


def equipment(e):
    categories = [c["name"] for c in e["equipment_categories"]]
    out = {"categories": categories, "cost": money(e.get("cost")), "weight": e.get("weight", 0)}
    bits = [categories[0]]
    if e.get("description"):
        out["description"] = e["description"]
    if e.get("damage"):
        dmg = f"{e['damage']['damage_dice']} {e['damage']['damage_type']['name'].lower()}"
        out["damage"] = dmg
        bits.append(dmg)
        if e.get("two_handed_damage"):
            out["twoHandedDamage"] = f"{e['two_handed_damage']['damage_dice']} {e['two_handed_damage']['damage_type']['name'].lower()}"
        if e.get("range"):
            out["range"] = range_text(e["range"])
        if e.get("throw_range"):
            out["throwRange"] = range_text(e["throw_range"])
        out["properties"] = [p["name"] for p in e.get("properties", [])]
        if e.get("mastery"):
            out["mastery"] = e["mastery"]["name"]
    if e.get("armor_class"):
        a = e["armor_class"]
        out["armorClass"] = {"base": a["base"], "dexBonus": a.get("dex_bonus", False), **({"maxBonus": a["max_bonus"]} if a.get("max_bonus") is not None else {})}
        out["stealthDisadvantage"] = e.get("stealth_disadvantage", False)
        if e.get("str_minimum"):
            out["strengthMinimum"] = e["str_minimum"]
        if "shield" in e["index"]:
            bits.append(f"+{a['base']} AC")
        else:
            dex = " + Dex" + (f" (max {a['max_bonus']})" if a.get("max_bonus") is not None else "") if a.get("dex_bonus") else ""
            bits.append(f"AC {a['base']}{dex}")
    if e.get("contents"):
        out["contents"] = [{"key": c["item"]["index"], "name": c["item"]["name"], "quantity": c["quantity"]} for c in e["contents"]]
    if e.get("quantity"):
        out["quantity"] = e["quantity"]
    if out["cost"]:
        bits.append(out["cost"])
    out["line"] = " · ".join(bits)
    return out


def magic_item(i):
    rarity = i["rarity"]["name"]
    out = {
        "line": f"{i['equipment_category']['name']} · {rarity}" + (" · attunement" if i["attunement"] else ""),
        "category": i["equipment_category"]["name"], "rarity": rarity, "attunement": bool(i["attunement"]),
        "description": i["desc"],
    }
    if i.get("variants"):
        out["variants"] = [v["index"] for v in i["variants"]]
    if i.get("variant"):
        out["variant"] = True
    if i.get("limited-to"):
        out["attunementBy"] = i["limited-to"]
    return out


def class_level(lv):
    out = {"class": lv["class"]["index"], "level": lv["level"], "proficiencyBonus": lv["prof_bonus"],
           "features": [f["name"] for f in lv.get("features", [])]}
    sc = lv.get("spellcasting")
    if sc:
        out["spellcasting"] = {
            "cantrips": sc.get("cantrips_known", 0),
            "prepared": sc.get("prepared_spells", 0),
            "slots": [sc.get(f"spell_slots_level_{n}", 0) for n in range(1, 10)],
        }
        if lv["class"]["index"] == "warlock":
            out["spellcasting"]["pactMagic"] = True  # slots come back on a Short Rest
    if lv.get("class_specific"):
        out["classSpecific"] = lv["class_specific"]
    return out


def entries(data):
    """(kind, key, name, sortOrder, dataJson) for every reference entry."""
    rows = []
    for i, m in enumerate(sorted(data["5e-SRD-Monsters.json"], key=lambda m: m["name"])):
        rows.append(("monster", m["index"], m["name"], i, monster(m)))
    for i, s in enumerate(sorted(data["5e-SRD-Spells.json"], key=lambda s: (s["level"], s["name"]))):
        rows.append(("spell", s["index"], s["name"], i, spell(s)))
    for i, c in enumerate(sorted(data["5e-SRD-Conditions.json"], key=lambda c: c["name"])):
        rows.append(("condition", c["index"], c["name"], i, {"description": c["description"]}))
    for i, e in enumerate(sorted(data["5e-SRD-Equipment.json"], key=lambda e: e["name"])):
        rows.append(("equipment", e["index"], e["name"], i, equipment(e)))
    for i, it in enumerate(sorted(data["5e-SRD-Magic-Items.json"], key=lambda x: x["name"])):
        rows.append(("magic-item", it["index"], it["name"], i, magic_item(it)))
    levels = [lv for lv in data["5e-SRD-Levels.json"] if "subclass" not in lv]
    for lv in sorted(levels, key=lambda lv: (lv["class"]["index"], lv["level"])):
        rows.append(("class-level", lv["index"], lv["name"], lv["level"], class_level(lv)))
    keys = [(k, key) for k, key, *_ in rows]
    assert len(keys) == len(set(keys)), "duplicate keys"
    return rows


def sql_str(s):
    # sqlcmd treats $( as a variable reference.
    assert "$(" not in s, s
    return "N'" + s.replace("'", "''") + "'"


def sql_long(s, max_bytes=2000):
    """A string literal that keeps every line of the script short. sqlcmd splits input lines longer than 4096 bytes,
    which would put a line break inside the JSON, so long values are written as pieces on their own lines, joined
    as nvarchar(max) (joining plain N'' literals would cut the result at 4000 characters)."""
    pieces, piece = [], ""
    for ch in s:
        if len((piece + ch).replace("'", "''").encode()) > max_bytes:
            pieces.append(piece)
            piece = ""
        piece += ch
    pieces.append(piece)
    if len(pieces) == 1:
        return sql_str(s)
    return "CAST(" + sql_str(pieces[0]) + " AS nvarchar(max))" + "".join("\n  + " + sql_str(p) for p in pieces[1:])


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    rows = entries(load(sys.argv[1]))
    kinds = ", ".join(f"'{k}'" for k in KINDS)
    counts = ", ".join(f"{sum(1 for r in rows if r[0] == k)} {k}" for k in KINDS)
    out = [f"""-- GENERATED by tools/srd/build_reference_seed.py from 5e-bits/5e-database commit {PINNED_COMMIT}.
-- Don't edit by hand: change the script and re-run it.
--
-- SRD 5.2.1 reference content (#204): {counts}.
-- The JSON in DataJson is described in docs/rules-data.md ("Reference kinds").
--
-- This work includes material from the System Reference Document 5.2.1 ("SRD 5.2.1") by Wizards of the Coast
-- LLC, available at https://www.dndbeyond.com/srd. The SRD 5.2.1 is licensed under the Creative Commons
-- Attribution 4.0 International License, available at https://creativecommons.org/licenses/by/4.0/legalcode.
--
-- Re-runnable: replaces the '{SOURCE}' rows of these kinds in rules version '{RULES_VERSION}' and leaves every other
-- row alone (the level 1 rules, homebrew). Needs CreateRulesTables.sql first.
USE DndDb
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;

DELETE FROM dbo.RulesEntry WHERE RulesVersion = '{RULES_VERSION}' AND Source = {sql_str(SOURCE)} AND Kind IN ({kinds});
"""]
    for kind, key, name, order, data in rows:
        js = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
        out.append(
            "INSERT INTO dbo.RulesEntry (RulesVersion, Kind, EntryKey, Name, Source, SortOrder, DataJson, UpdateTime) VALUES "
            f"('{RULES_VERSION}', '{kind}', '{key}', {sql_str(name)}, {sql_str(SOURCE)}, {order}, {sql_long(js)}, {SEED_TIME});"
        )
    out.append("\nCOMMIT;\nGO\n")
    sys.stdout.write("\n".join(out))


if __name__ == "__main__":
    main()
