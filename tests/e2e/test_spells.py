"""End-to-end test of a character's spells (#136): the sheet returns the class's cantrip and prepared-spell counts and
the chosen spells with their names and levels; SetCharacterSpells replaces them (owner or GM), only with SRD spells."""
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
out_id, out = user("outsider")

_, c = call("POST", "/api/CampaignNew/CreateCampaign", gm, {"UserId": gm_id, "Name": "Spells" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", gm, {"CampaignId": camp})
code = code["campaignRoomCode"]


def sheet_body(uid, char, **over):
    base = {"UserId": uid, "CharacterId": char, "UpdateTime": now(), "ClassName": "Wizard", "Race": "", "Level": 5,
            "MaxHp": 30, "CurrentHp": 30, "TempHp": 0, "ArmorClass": 12, "Speed": 30, "Strength": 10, "Dexterity": 14,
            "Constitution": 14, "Intelligence": 17, "Wisdom": 10, "Charisma": 10, "Gold": 0, "Conditions": [], "Notes": ""}
    base.update(over)
    return base


def character(uid, tok, name, **sheet):
    _, ch = call("POST", "/api/Player/CreatePlayer", tok, {"Name": name, "UserId": uid, "UpdateTime": now()})
    char = ch["playerId"]
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": char, "RoomCode": code, "UpdateTime": now()})
    s, r = call("PUT", "/api/Player/UpdateCharacterSheet", tok, sheet_body(uid, char, **sheet))
    assert s == 200 and r["success"], r
    return char


def get_sheet(uid, tok, char):
    s, r = call("GET", f"/api/Player/GetCharacterSheet/{uid}/{char}", tok)
    return r["sheet"] if s == 200 and isinstance(r, dict) else {}


def set_spells(uid, tok, char, spells):
    return call("POST", "/api/Player/SetCharacterSpells", tok, {"UserId": uid, "CharacterId": char,
                                                                 "Spells": [{"Key": k, "Prepared": p} for k, p in spells]})


wiz = character(pl_id, pl, "Mira")                                   # Wizard 5 by class name
fighter = character(pl_id, pl, "Tarn", ClassName="Fighter", Level=3)
_, ch = call("POST", "/api/Player/CreatePlayer", pl, {"Name": "No sheet", "UserId": pl_id, "UpdateTime": now()})
blank = ch["playerId"]

# ---- What the class gives -----------------------------------------------------------------------------------------
sh = get_sheet(pl_id, pl, wiz)
check("a new sheet has no spells", sh.get("spells") == [], json.dumps(sh.get("spells")))
check("a Wizard 5 knows 4 cantrips and prepares 9 spells, from the wizard level table",
      sh.get("spellcastingClass") == "wizard" and sh.get("cantripsKnown") == 4 and sh.get("preparedSpells") == 9,
      json.dumps({k: sh.get(k) for k in ("spellcastingClass", "cantripsKnown", "preparedSpells")}))
sh = get_sheet(pl_id, pl, fighter)
check("a Fighter has no spellcasting", sh.get("cantripsKnown") == 0 and sh.get("preparedSpells") == 0 and sh.get("spellcastingClass") == "fighter")

# ---- Choosing spells ----------------------------------------------------------------------------------------------
s, r = set_spells(pl_id, pl, wiz, [("fireball", True), ("fire-bolt", False), ("magic-missile", True), ("polymorph", False)])
check("the owner can set their spells", s == 200 and r["success"], msg(r))
sp = get_sheet(pl_id, pl, wiz)["spells"]
check("the sheet lists them with names and levels, cantrips first, then by level and name",
      [(x["key"], x["name"], x["level"]) for x in sp] == [("fire-bolt", "Fire Bolt", 0), ("magic-missile", "Magic Missile", 1),
                                                          ("fireball", "Fireball", 3), ("polymorph", "Polymorph", 4)], json.dumps(sp))
check("a cantrip always counts as known; other spells keep their prepared flag",
      {x["key"]: x["prepared"] for x in sp} == {"fire-bolt": True, "magic-missile": True, "fireball": True, "polymorph": False})

s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet_body(pl_id, wiz, Notes="Edited"))
check("saving the sheet keeps the spells", s == 200 and len(get_sheet(pl_id, pl, wiz)["spells"]) == 4)

s, r = set_spells(pl_id, pl, wiz, [("fireball", True), ("not-a-spell", True)])
check("a key that isn't a spell is refused, and nothing changes", s == 400 and "not-a-spell" in msg(r) and len(get_sheet(pl_id, pl, wiz)["spells"]) == 4, msg(r))
s, r = set_spells(pl_id, pl, wiz, [("longsword", True)])
check("an item's key isn't a spell", s == 400)
s, r = set_spells(pl_id, pl, wiz, [("fireball", True), ("fireball", False)])
check("the same spell twice is refused", s == 400)
s, r = set_spells(pl_id, pl, wiz, [(f"spell-{i}", True) for i in range(101)])
check("more than 100 spells is refused", s == 400)
s, r = set_spells(pl_id, pl, wiz, [("", True)])
check("an empty key is refused", s == 400)
s, r = set_spells(out_id, out, wiz, [("fireball", True)])
check("someone else can't change them", s == 403)
s, r = set_spells(pl_id, gm, wiz, [("fireball", True)])
check("the token has to match the user", s == 400)
s, r = set_spells(gm_id, gm, wiz, [("fireball", False), ("shield", True)])
sp = get_sheet(pl_id, pl, wiz)["spells"]
check("the character's GM can change them", s == 200 and [(x["key"], x["prepared"]) for x in sp] == [("shield", True), ("fireball", False)], json.dumps(sp))
s, r = set_spells(pl_id, pl, blank, [("fireball", True)])
check("a character with no sheet yet is told to fill it in", s == 400 and "sheet" in msg(r), msg(r))
s, r = set_spells(pl_id, pl, wiz, [])
check("an empty list clears them", s == 200 and get_sheet(pl_id, pl, wiz)["spells"] == [])

before = get_sheet(pl_id, pl, fighter)["updateTime"]
s, r = set_spells(pl_id, pl, fighter, [("cure-wounds", True)])
check("any character can have spells (a feat, say), and the sheet's time moves on so other phones re-sync",
      s == 200 and get_sheet(pl_id, pl, fighter)["updateTime"] > before)

passed = sum(results)
print(f"\n{passed}/{len(results)} passed")
sys.exit(0 if passed == len(results) else 1)
