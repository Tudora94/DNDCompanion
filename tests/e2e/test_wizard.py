"""End-to-end test of the character creation wizard's API (#162): the SRD rules download, creating a character
from a build (character, sheet and build in one go, with an optional campaign code), reading the build back, and
deleting characters and accounts that have builds."""
import os
import json, sys, time, random, urllib.request, urllib.error

BASE = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("DND_API", "http://localhost:5099")
RUN = str(random.randint(10000, 99999))
_t = int(time.time())
VERSION = "srd-5.2.1"


def now():
    global _t
    _t += 1
    return _t


def call(method, path, token=None, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read().decode()
            return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, raw


def user(name):
    u = f"{name}{RUN}"
    call("POST", "/api/Auth/Register", body={"username": u, "firstName": name, "password": "pw", "confirmPassword": "pw", "email": u + "@example.test"})
    _, tok = call("POST", "/api/Auth/Login", body={"UserName": u, "Password": "pw"})
    return tok["user"], tok["token"]


results = []
def check(label, cond, extra=""):
    results.append(bool(cond))
    print(f"{'PASS' if cond else 'FAIL'}  {label}{('   ' + extra) if extra else ''}")


def msg(r):
    return r.get("message", "") if isinstance(r, dict) else str(r)


gm_id, gm = user("gm")
pl_id, pl = user("player")
other_id, other = user("other")

# ---- Rules ---------------------------------------------------------------------------------------------------
s, r = call("GET", f"/api/Rules/GetRules/{pl_id}/{VERSION}", pl)
check("signed-in user downloads the SRD 5.2.1 rules", s == 200 and r["success"] and not r["upToDate"] and r["revision"], msg(r))
entries = r["entries"] if isinstance(r, dict) else []
by_kind = {}
for e in entries:
    by_kind.setdefault(e["kind"], {})[e["key"]] = e
check("12 classes, 5 backgrounds (with custom), 9 species",
      len(by_kind.get("class", {})) == 12 and len(by_kind.get("background", {})) == 5 and len(by_kind.get("species", {})) == 9,
      str({k: len(v) for k, v in by_kind.items()}))
check("18 skills, 38 weapons, origin and Fighting Style feats",
      len(by_kind.get("skill", {})) == 18 and len(by_kind.get("weapon", {})) == 38
      and {"alert", "magic-initiate", "savage-attacker", "skilled", "archery", "defense"} <= set(by_kind.get("feat", {})))
wiz = by_kind.get("class", {}).get("wizard", {})
check("entry data comes back as JSON, not a string",
      isinstance(wiz.get("data"), dict) and wiz["data"]["hitDie"] == 6 and wiz["data"]["saves"] == ["int", "wis"] and wiz["source"] == "SRD 5.2.1")
rogue = by_kind.get("class", {}).get("rogue", {}).get("data", {})
check("rogue: 4 skills, Thieves' Tools, Thieves' Cant, 2 Expertise, 2 masteries",
      rogue.get("skillChoice", {}).get("count") == 4 and rogue.get("fixedTools") == ["thieves-tools"]
      and rogue.get("fixedLanguages") == ["thieves-cant"] and rogue.get("expertise") == 2 and rogue.get("masteryCount") == 2)
elf = by_kind.get("species", {}).get("elf", {}).get("data", {})
check("elf has lineage, spellcasting ability and Keen Senses choices",
      [c["key"] for c in elf.get("choices", [])] == ["lineage", "spellAbility", "keen-senses"])

revision = r["revision"] if isinstance(r, dict) else ""
s, r = call("GET", f"/api/Rules/GetRules/{pl_id}/{VERSION}?revision={revision}", pl)
check("passing the current revision returns no entries", s == 200 and r["upToDate"] and r["entries"] == [] and r["revision"] == revision)
s, r = call("GET", f"/api/Rules/GetRules/{pl_id}/{VERSION}?revision=old", pl)
check("an old revision downloads everything again", s == 200 and not r["upToDate"] and len(r["entries"]) == len(entries))
s, r = call("GET", f"/api/Rules/GetRules/{pl_id}/no-such-rules", pl)
check("unknown rules version is a 404", s == 404)
s, _ = call("GET", f"/api/Rules/GetRules/{pl_id}/{VERSION}")
check("rules need a signed-in user", s == 401)
s, _ = call("GET", f"/api/Rules/GetRules/{pl_id}/{VERSION}", other)
check("rules check the token matches the userId", s == 400)


# ---- Create from build ---------------------------------------------------------------------------------------
def build(**over):
    b = {"rulesVersion": VERSION, "classKey": "wizard", "backgroundKey": "sage", "speciesKey": "elf",
         "classSkills": ["investigation", "medicine"], "classEquipment": "A",
         "abilityMethod": "standard", "baseScores": {"str": 8, "dex": 13, "con": 14, "int": 15, "wis": 12, "cha": 10},
         "abilityBoosts": {"con": 1, "int": 2},
         "speciesChoices": {"lineage": ["high-elf"], "spellAbility": ["int"], "keen-senses": ["perception"]},
         "featChoices": [{"featKey": "magic-initiate", "source": "background", "choices": {"spellList": ["wizard"], "ability": ["int"]}}],
         "languages": ["elvish", "draconic"], "alignment": "neutral-good"}
    b.update(over)
    return b


def request(name="Mira Ashgrove", user_id=None, sheet_over=None, spells=None, **build_over):
    sheet = {"className": "Wizard", "race": "High Elf", "level": 1, "maxHp": 8, "currentHp": 8, "armorClass": 11, "speed": 30,
             "strength": 8, "dexterity": 13, "constitution": 15, "intelligence": 17, "wisdom": 12, "charisma": 10, "gold": 13,
             "notes": "Background: Sage"}
    sheet.update(sheet_over or {})
    req = {"userId": user_id or pl_id, "updateTime": now(), "name": name, "sheet": sheet, "build": build(**build_over)}
    if spells is not None:
        req["spells"] = spells
    return req


s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, request())
check("player creates a character from a build", s == 200 and r["success"] and r["playerId"] > 0 and not r["joinedCampaign"], msg(r))
char = r["playerId"] if isinstance(r, dict) else 0

_, mine = call("GET", f"/api/Player/GetPlayers/{pl_id}", pl)
check("it's in the player's character list", any(x["id"] == char and x["name"] == "Mira Ashgrove" for x in mine["players"]))
s, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
sh = r["sheet"] if isinstance(r, dict) else {}
check("its sheet is filled in, at full HP", sh.get("exists") and sh["className"] == "Wizard" and sh["race"] == "High Elf"
      and sh["intelligence"] == 17 and sh["maxHp"] == 8 and sh["currentHp"] == 8 and sh["armorClass"] == 11 and sh["gold"] == 13)
s, r = call("GET", f"/api/Player/GetCharacterBuild/{pl_id}/{char}", pl)
b = r.get("build") if isinstance(r, dict) else None
check("the build comes back with every choice", s == 200 and r["exists"] and b["classKey"] == "wizard" and b["backgroundKey"] == "sage"
      and b["speciesKey"] == "elf" and b["build"]["speciesChoices"]["lineage"] == ["high-elf"]
      and b["build"]["featChoices"][0]["choices"]["spellList"] == ["wizard"], msg(r))

check("a character made without spells has none", sh.get("spells") == [], json.dumps(sh.get("spells")))

# Spells chosen in the creator (#275)
picked = [{"key": "prestidigitation", "prepared": True}, {"key": "fire-bolt", "prepared": True},
          {"key": "magic-missile", "prepared": True}, {"key": "shield", "prepared": False}]
s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, request(name="Ilsa", spells=picked))
check("a character can start with spells", s == 200 and r["success"], msg(r))
ilsa = r["playerId"] if isinstance(r, dict) else 0
s, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{ilsa}", pl)
sp = (r.get("sheet") or {}).get("spells") or [] if isinstance(r, dict) else []
check("they're on its sheet, sorted, with their prepared flags",
      [(x["key"], x["level"], x["prepared"]) for x in sp] ==
      [("fire-bolt", 0, True), ("prestidigitation", 0, True), ("magic-missile", 1, True), ("shield", 1, False)], json.dumps(sp))
s, r = call("POST", "/api/Player/SetCharacterSpells", pl, {"userId": pl_id, "characterId": ilsa, "spells": [{"key": "shield", "prepared": True}]})
check("and can be changed afterwards like any spells", s == 200 and r["success"], msg(r))

# Validation
for label, kwargs in [
    ("a spell that isn't in the rules", {"spells": [{"key": "fireball-of-doom", "prepared": True}]}),
    ("an item key as a spell", {"spells": [{"key": "longsword", "prepared": True}]}),
    ("the same spell twice", {"spells": [{"key": "shield", "prepared": True}, {"key": "shield", "prepared": False}]}),
    ("a spell with no key", {"spells": [{"key": "", "prepared": True}]}),
    ("more than 100 spells", {"spells": [{"key": f"s{i}", "prepared": True} for i in range(101)]}),
    ("a blank name", {"name": "  "}),
    ("level 2", {"sheet_over": {"level": 2}}),
    ("strength 31", {"sheet_over": {"strength": 31}}),
    ("a build with no class", {"classKey": ""}),
    ("an unknown class", {"classKey": "artificer"}),
    ("an unknown background", {"backgroundKey": "noble"}),
    ("an unknown species", {"speciesKey": "kenku"}),
    ("an unknown rules version", {"rulesVersion": "srd-9"}),
    ("a build that's too long", {"notes": "x" * 33000}),
]:
    s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, request(**kwargs))
    check(f"rejects {label}", s == 400 and not r["success"], msg(r))
req = request()
req["build"] = "wizard"
s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, req)
check("rejects a build that isn't an object", s == 400)
_, after = call("GET", f"/api/Player/GetPlayers/{pl_id}", pl)
check("rejected requests create no characters", len(after["players"]) == len(mine["players"]) + 1)

s, r = call("POST", "/api/Player/CreateCharacterFromBuild", other, request())
check("can't create a character for someone else", s == 400)

# Campaign code
_, c = call("POST", "/api/CampaignNew/CreateCampaign", gm, {"UserId": gm_id, "Name": "Ash" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", gm, {"CampaignId": camp})
req = request(name="Tarn", classKey="fighter", backgroundKey="soldier", speciesKey="human")
req["roomCode"] = code["campaignRoomCode"]
s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, req)
check("a campaign code joins the campaign straight away", s == 200 and r["success"] and r["joinedCampaign"] and r["campaignId"] == camp, msg(r))
tarn = r["playerId"] if isinstance(r, dict) else 0
_, players = call("GET", f"/api/CampaignNew/GetPlayers/{camp}", gm)
check("the GM sees the new character with its sheet", any(p["id"] == tarn and p["hasSheet"] for p in players))
s, r = call("GET", f"/api/Player/GetCharacterBuild/{gm_id}/{tarn}", gm)
check("the GM can read the build of a character in their campaign", s == 200 and r["exists"] and r["build"]["classKey"] == "fighter")

req = request(name="Wren")
req["roomCode"] = "ZZZZZZ"
s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, req)
check("a bad campaign code still creates the character, not joined", s == 200 and r["success"] and r["playerId"] > 0 and not r["joinedCampaign"], msg(r))
wren = r["playerId"] if isinstance(r, dict) else 0

# Build access
s, _ = call("GET", f"/api/Player/GetCharacterBuild/{gm_id}/{char}", gm)
check("a GM can't read the build of a character outside their campaign", s == 403)
s, _ = call("GET", f"/api/Player/GetCharacterBuild/{other_id}/{tarn}", other)
check("another user can't read a build", s == 403)
s, _ = call("GET", f"/api/Player/GetCharacterBuild/{other_id}/{tarn}", pl)
check("the token must match the userId", s == 400)
_, quick = call("POST", "/api/Player/CreatePlayer", pl, {"Name": "Quick", "UserId": pl_id, "UpdateTime": now()})
s, r = call("GET", f"/api/Player/GetCharacterBuild/{pl_id}/{quick['playerId']}", pl)
check("a name-only character has no build", s == 200 and r["success"] and not r["exists"] and r["build"] is None)

# Deleting
s, r = call("DELETE", f"/api/Player/DeleteCharacter/userId/{pl_id}/characterId/{wren}/updateTime/{now()}", pl)
_, mine = call("GET", f"/api/Player/GetPlayers/{pl_id}", pl)
check("owner deletes a character that has a build", r["success"] and wren not in [x["id"] for x in mine["players"]], msg(r))
s, r = call("GET", f"/api/Player/GetCharacterBuild/{pl_id}/{wren}", pl)
check("its build is gone", s == 403)
s, r = call("DELETE", f"/api/Auth/DeleteAccount/{pl_id}", pl)
check("deleting an account with wizard-made characters works", s == 200 and r["success"], msg(r))
_, players = call("GET", f"/api/CampaignNew/GetPlayers/{camp}", gm)
check("their characters leave the GM's campaign", all(p["id"] != tarn for p in players))

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
