"""End-to-end test of spell slots and rests (#135): each level's slots come from the class's level table (from the build,
or the sheet's class name), players spend them on the sheet or at the table, a long rest in a session gives back HP, Hit
Dice and slots, and a short rest lets players spend Hit Dice on their phones and gives Warlocks their Pact Magic back."""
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
wl_id, wl = user("warlock")
out_id, out = user("outsider")

_, c = call("POST", "/api/CampaignNew/CreateCampaign", gm, {"UserId": gm_id, "Name": "Rest" + RUN, "UpdateTime": now()})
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


def spend(uid, tok, char, level, used):
    return call("POST", "/api/Player/SetSpellSlotsUsed", tok, {"UserId": uid, "CharacterId": char, "Level": level, "Used": used})


wiz = character(pl_id, pl, "Mira")                                   # Wizard 5 by class name: 4, 3, 2
fighter = character(pl_id, pl, "Tarn", ClassName="Fighter", Level=3, MaxHp=28, CurrentHp=10, Constitution=16)
lock = character(wl_id, wl, "Ash", ClassName="Warlock", Level=3, MaxHp=21, CurrentHp=21, Constitution=12)  # 2 level 2, pact

# ---- Slots on the sheet -----------------------------------------------------------------------------------------
sh = get_sheet(pl_id, pl, wiz)
check("a Wizard 5 sheet has 4, 3 and 2 slots, none spent", sh.get("spellSlots") == [4, 3, 2, 0, 0, 0, 0, 0, 0]
      and sh.get("spellSlotsUsed") == [0] * 9 and sh.get("pactMagic") is False, json.dumps({k: sh.get(k) for k in ("spellSlots", "spellSlotsUsed")}))
sh = get_sheet(pl_id, pl, fighter)
check("a Fighter has no slots", sh.get("spellSlots") == [0] * 9)
sh = get_sheet(wl_id, wl, lock)
check("a Warlock 3 has two level 2 Pact Magic slots", sh.get("spellSlots") == [0, 2, 0, 0, 0, 0, 0, 0, 0] and sh.get("pactMagic") is True)

# A character made in the creator gets its class from the build, whatever the sheet's class name says.
build = {"rulesVersion": VERSION, "classKey": "wizard", "backgroundKey": "sage", "speciesKey": "elf",
         "classSkills": ["investigation", "medicine"], "classEquipment": "A",
         "abilityMethod": "standard", "baseScores": {"str": 8, "dex": 13, "con": 14, "int": 15, "wis": 12, "cha": 10},
         "abilityBoosts": {"con": 1, "int": 2},
         "speciesChoices": {"lineage": ["high-elf"], "spellAbility": ["int"], "keen-senses": ["perception"]},
         "featChoices": [{"featKey": "magic-initiate", "source": "background", "choices": {"spellList": ["wizard"], "ability": ["int"]}}],
         "languages": ["elvish", "draconic"], "alignment": "neutral-good"}
built_sheet = {"className": "Spellslinger", "race": "High Elf", "level": 1, "maxHp": 8, "currentHp": 8, "armorClass": 11, "speed": 30,
               "strength": 8, "dexterity": 13, "constitution": 15, "intelligence": 17, "wisdom": 12, "charisma": 10, "gold": 13, "notes": ""}
s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, {"userId": pl_id, "updateTime": now(), "name": "Wren", "sheet": built_sheet, "build": build})
wren = r["playerId"] if isinstance(r, dict) else 0
check("a creator-made Wizard 1 named anything has two level 1 slots (from its build)", get_sheet(pl_id, pl, wren).get("spellSlots") == [2] + [0] * 8, msg(r))

s, r = spend(pl_id, pl, wiz, 1, 3)
check("the player spends three level 1 slots", s == 200 and r["success"], msg(r))
s, r = spend(pl_id, pl, wiz, 3, 9)
check("spending more than the class has keeps it at the maximum", s == 200 and get_sheet(pl_id, pl, wiz)["spellSlotsUsed"] == [3, 0, 2, 0, 0, 0, 0, 0, 0])
s, r = spend(pl_id, pl, wiz, 3, 1)
check("tapping one back gets a slot back", s == 200 and get_sheet(pl_id, pl, wiz)["spellSlotsUsed"][2] == 1)
s, r = spend(pl_id, pl, wiz, 4, 1)
check("a level the class has no slots at is refused", s == 400 and not r["success"], msg(r))
s, r = spend(pl_id, pl, wiz, 10, 1)
check("spell level 10 is refused", s == 400)
s, r = spend(pl_id, pl, wiz, 1, -1)
check("a negative count is refused", s == 400)
s, r = spend(out_id, out, wiz, 1, 0)
check("someone else can't change the slots", s == 403)
s, r = spend(pl_id, gm, wiz, 1, 0)
check("the token has to match the user", s == 400)
s, r = spend(gm_id, gm, wiz, 2, 1)
check("the character's GM can spend a slot for them", s == 200 and get_sheet(pl_id, pl, wiz)["spellSlotsUsed"] == [3, 1, 1, 0, 0, 0, 0, 0, 0], msg(r))

s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet_body(pl_id, wiz, Notes="Edited"))
check("saving the sheet without slots keeps the slots spent", s == 200 and get_sheet(pl_id, pl, wiz)["spellSlotsUsed"] == [3, 1, 1, 0, 0, 0, 0, 0, 0])
s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet_body(pl_id, wiz, SpellSlotsUsed=[1, 2]))
check("a sheet save with the wrong number of levels is refused", s == 400)
s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet_body(pl_id, wiz, SpellSlotsUsed=[0, 0, 10, 0, 0, 0, 0, 0, 0]))
check("a sheet save with 10 spent at a level is refused", s == 400)
s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet_body(pl_id, wiz, SpellSlotsUsed=[0] * 9, HitDiceSpent=0))
check("the sheet's own long rest sends all zeros, giving every slot back", s == 200 and get_sheet(pl_id, pl, wiz)["spellSlotsUsed"] == [0] * 9)
spend(pl_id, pl, wiz, 1, 4)
spend(pl_id, pl, wiz, 2, 3)
call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet_body(pl_id, wiz, CurrentHp=12, HitDiceSpent=2))
spend(wl_id, wl, lock, 2, 2)
call("PUT", "/api/Player/UpdateCharacterSheet", wl, sheet_body(wl_id, lock, ClassName="Warlock", Level=3, MaxHp=21, CurrentHp=9, Constitution=12, HitDiceSpent=1))

# ---- At the table -----------------------------------------------------------------------------------------------
act = lambda path, tok, body: call("POST", "/api/Session/" + path, tok, body)
live = lambda uid, tok: call("GET", f"/api/Session/GetLiveSession/{uid}/{camp}", tok)[1]
s, r = act("StartSession", gm, {"UserId": gm_id, "CampaignId": camp, "CharacterIds": [wiz, fighter, lock]})
sid = r["sessionId"]
att = {a["characterId"]: a for a in live(pl_id, pl)["attendees"]}
w = att.get(wiz, {})
check("the live session shows each attendee's slots, Hit Die and Hit Dice spent",
      w.get("spellSlots") == [4, 3, 2, 0, 0, 0, 0, 0, 0] and w.get("spellSlotsUsed") == [4, 3, 0, 0, 0, 0, 0, 0, 0]
      and w.get("hitDie") == 6 and w.get("hitDiceSpent") == 2 and w.get("constitution") == 14, json.dumps(w))
check("a Fighter's Hit Die is a d10 and a Warlock's slots are Pact Magic", att.get(fighter, {}).get("hitDie") == 10 and att.get(lock, {}).get("pactMagic") is True)
check("no short rest yet", live(pl_id, pl)["session"]["shortRest"] is False)

body = lambda uid, char, dice, rolled: {"UserId": uid, "SessionId": sid, "CharacterId": char, "Dice": dice, "Rolled": rolled}
s, r = act("SpendHitDice", pl, body(pl_id, fighter, 1, 6))
check("Hit Dice can't be spent until the GM calls a short rest", s == 200 and not r["success"] and "short rest" in msg(r), msg(r))
s, r = act("ShortRest", pl, {"UserId": pl_id, "SessionId": sid})
check("only the GM can call a short rest", s == 403)
s, r = act("ShortRest", gm, {"UserId": gm_id, "SessionId": sid})
check("the GM calls a short rest", s == 200 and r["success"], msg(r))
st = live(wl_id, wl)
check("everyone sees the short rest", st["session"]["shortRest"] is True and live(pl_id, pl)["session"]["shortRest"] is True)
check("each player is told to spend Hit Dice", any(n["title"] == "Short rest" and "Hit Dice" in n["body"] for n in st["notices"]))
check("the Warlock is told their Pact Magic is back", any("Pact Magic" in n["body"] for n in st["notices"]))
check("the Warlock's Pact Magic slots are back", get_sheet(wl_id, wl, lock)["spellSlotsUsed"] == [0] * 9)
check("the Wizard's slots aren't", get_sheet(pl_id, pl, wiz)["spellSlotsUsed"] == [4, 3, 0, 0, 0, 0, 0, 0, 0])
s, r = act("ShortRest", gm, {"UserId": gm_id, "SessionId": sid})
check("a second short rest while one is running is refused", s == 200 and not r["success"], msg(r))

s, r = act("SpendHitDice", pl, body(pl_id, fighter, 2, 13))
sh = get_sheet(pl_id, pl, fighter)
check("the player spends 2d10 that rolled 13: +3 Constitution each heals 19, up to the maximum of 28", s == 200 and r["success"] and sh["currentHp"] == 28 and sh["hitDiceSpent"] == 2, msg(r) + json.dumps({"hp": sh.get("currentHp")}))
s, r = act("SpendHitDice", pl, body(pl_id, fighter, 2, 10))
check("they can't spend more Hit Dice than they have left", s == 200 and not r["success"] and "1 Hit Die" in msg(r), msg(r))
s, r = act("SpendHitDice", pl, body(pl_id, wiz, 1, 7))
check("a roll above the die is refused (1d6 can't roll 7)", s == 200 and not r["success"] and "between 1 and 6" in msg(r), msg(r))
s, r = act("SpendHitDice", pl, body(pl_id, wiz, 3, 2))
check("a roll below the number of dice is refused", s == 200 and not r["success"])
s, r = act("SpendHitDice", pl, body(pl_id, wiz, 0, 0))
check("spending no dice is refused", s == 400 or (s == 200 and not r["success"]))
s, r = act("SpendHitDice", pl, body(pl_id, wiz, 2, 5))
check("the Wizard spends 2d6 that rolled 5: +2 each, 9 HP", s == 200 and r["success"] and get_sheet(pl_id, pl, wiz)["currentHp"] == 21, msg(r))
s, r = act("SpendHitDice", pl, body(pl_id, lock, 1, 4))
check("a player can't spend someone else's Hit Dice", s == 403)
s, r = act("SpendHitDice", gm, body(gm_id, lock, 1, 4))
check("the GM can enter a roll for a player", s == 200 and r["success"] and get_sheet(wl_id, wl, lock)["currentHp"] == 14, msg(r))
st = live(gm_id, gm)
check("the GM's log shows who spent Hit Dice", any("spent a Hit Die and healed 5" in e["text"] for e in st["events"]), json.dumps([e["text"] for e in st["events"]][:5]))
_, out_live = call("GET", f"/api/Session/GetLiveSession/{out_id}/{camp}", out)
check("someone outside the campaign can't see the session", not isinstance(out_live, dict) or out_live.get("session") is None)

s, r = act("EndShortRest", pl, {"UserId": pl_id, "SessionId": sid})
check("only the GM can end the short rest", s == 403)
s, r = act("EndShortRest", gm, {"UserId": gm_id, "SessionId": sid})
check("the GM ends the short rest", s == 200 and r["success"] and live(pl_id, pl)["session"]["shortRest"] is False, msg(r))
s, r = act("SpendHitDice", pl, body(pl_id, wiz, 1, 3))
check("Hit Dice can't be spent once it's over", s == 200 and not r["success"])
s, r = act("EndShortRest", gm, {"UserId": gm_id, "SessionId": sid})
check("ending a short rest that isn't running says so", s == 200 and not r["success"])

# ---- Long rest ----------------------------------------------------------------------------------------------------
act("ShortRest", gm, {"UserId": gm_id, "SessionId": sid})
s, r = act("LongRest", gm, {"UserId": gm_id, "SessionId": sid})
check("the GM calls a long rest", s == 200 and r["success"], msg(r))
w, f = get_sheet(pl_id, pl, wiz), get_sheet(pl_id, pl, fighter)
check("a long rest gives back full HP, every Hit Die and every spell slot",
      w["currentHp"] == 30 and w["hitDiceSpent"] == 0 and w["spellSlotsUsed"] == [0] * 9 and f["hitDiceSpent"] == 0 and f["currentHp"] == 28)
st = live(pl_id, pl)
check("and ends the short rest", st["session"]["shortRest"] is False)
check("players are told about HP, Hit Dice and spell slots", any(n["title"] == "Long rest" and "spell slots" in n["body"] for n in st["notices"]))

# Spending slots at the table uses the same endpoint, and the live session shows the change.
spend(pl_id, pl, wiz, 3, 1)
w = {a["characterId"]: a for a in live(gm_id, gm)["attendees"]}[wiz]
check("a slot spent at the table shows in the live session", w["spellSlotsUsed"] == [0, 0, 1, 0, 0, 0, 0, 0, 0])

passed = sum(results)
print(f"\n{passed}/{len(results)} passed")
sys.exit(0 if passed == len(results) else 1)
