"""End-to-end test of campaign management and level up (#184): rename, award a level, level up, remove a player, archive."""
import os
import json, sys, time, random, threading, urllib.request, urllib.error

BASE = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("DND_API", "http://localhost:5099")
RUN = str(random.randint(10000, 99999))
_t = int(time.time())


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
    call("POST", "/api/Auth/Register", body={"username": u, "firstName": name.capitalize(), "password": "pw", "confirmPassword": "pw", "email": u + "@example.test"})
    _, tok = call("POST", "/api/Auth/Login", body={"UserName": u, "Password": "pw"})
    return tok["user"], tok["token"]


results = []
def check(label, cond, extra=""):
    results.append(bool(cond))
    print(f"{'PASS' if cond else 'FAIL'}  {label}{('   ' + extra) if extra else ''}")



dm_id, dm = user("dm")
a_id, a = user("alice")
b_id, b = user("bob")
out_id, out = user("outsider")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Manage" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, c2 = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Second" + RUN, "UpdateTime": now()})
camp2 = c2["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})


def character(tok, uid, name):
    _, ch = call("POST", "/api/Player/CreatePlayer", tok, {"Name": name, "UserId": uid, "UpdateTime": now()})
    cid = ch["playerId"]
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": cid, "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})
    return cid


def sheet(tok, uid, cid, **over):
    base = {"UserId": uid, "CharacterId": cid, "UpdateTime": now(), "ClassName": "Wizard", "Race": "Elf", "Level": 3,
            "MaxHp": 20, "CurrentHp": 14, "TempHp": 0, "ArmorClass": 12, "Speed": 30, "Strength": 8, "Dexterity": 14,
            "Constitution": 13, "Intelligence": 17, "Wisdom": 12, "Charisma": 10, "Gold": 0, "Conditions": [], "Notes": ""}
    base.update(over)
    return call("PUT", "/api/Player/UpdateCharacterSheet", tok, base)


thalia = character(a, a_id, "Thalia")
wren = character(b, b_id, "Wren")
sheet(a, a_id, thalia)
sheet(b, b_id, wren, ClassName="Rogue", Level=20)

players = lambda: {p["id"]: p for p in call("GET", f"/api/CampaignNew/GetPlayers/{camp}", dm)[1]}
get_sheet = lambda tok, uid, cid: call("GET", f"/api/Player/GetCharacterSheet/{uid}/{cid}", tok)[1]["sheet"]
campaigns = lambda: {x["campaignId"]: x for x in call("GET", f"/api/CampaignNew/GetCampaigns/{dm_id}", dm)[1]}
post = lambda tok, path, body: call("POST", "/api/CampaignNew/" + path, tok, {"UpdateTime": now(), **body})
level_up = lambda tok, uid, cid, **body: call("POST", "/api/Player/LevelUp", tok, {"UserId": uid, "CharacterId": cid, "UpdateTime": now(), **body})

# --- rename ---
s, r = post(a, "RenameCampaign", {"CampaignId": camp, "Name": "Hijacked"})
check("a player can't rename the campaign", s == 403, str(r))
s, r = post(dm, "RenameCampaign", {"CampaignId": camp, "Name": "   "})
check("a blank name is refused", s == 400, str(r))
s, r = post(dm, "RenameCampaign", {"CampaignId": camp, "Name": "Second" + RUN})
check("a name the GM already uses is refused", s == 400 and "already" in r["message"], str(r))
s, r = post(dm, "RenameCampaign", {"CampaignId": camp, "Name": "  Crypt " + RUN + "  "})
check("the GM renames it (trimmed)", s == 200 and r["success"] and campaigns()[camp]["name"] == "Crypt " + RUN, str(campaigns().get(camp)))

# --- award a level ---
s, r = post(a, "AwardLevel", {"CampaignId": camp, "CharacterIds": [thalia]})
check("a player can't award levels", s == 403, str(r))
s, r = post(dm, "AwardLevel", {"CampaignId": camp, "CharacterIds": []})
check("awarding to nobody is refused", s == 400, str(r))
s, r = post(dm, "AwardLevel", {"CampaignId": camp, "CharacterIds": [thalia, wren]})
check("a level 20 character makes the whole award fail", s == 400 and not players()[thalia]["levelUpPending"], str(r))
_, oc = call("POST", "/api/Player/CreatePlayer", out, {"Name": "Stranger", "UserId": out_id, "UpdateTime": now()})
s, r = post(dm, "AwardLevel", {"CampaignId": camp, "CharacterIds": [oc["playerId"]]})
check("a character outside the campaign can't be awarded a level", s == 400, str(r))

s, r = level_up(a, a_id, thalia, HpMethod="average")
check("no level up before the GM awards one", s == 400, str(r))
s, r = post(dm, "AwardLevel", {"CampaignId": camp, "CharacterIds": [thalia]})
check("the GM awards Thalia a level", s == 200 and r["success"], str(r))
check("the party list shows it waiting", players()[thalia]["levelUpPending"] is True and players()[wren]["levelUpPending"] is False)
sh = get_sheet(a, a_id, thalia)
check("Thalia's sheet shows it waiting, with a d6 Hit Die", sh["levelUpPending"] is True and sh["hitDie"] == 6, str(sh))

# --- take it: level 3 -> 4 gives an Ability Score Improvement ---
s, r = level_up(b, b_id, thalia, HpMethod="average")
check("someone else can't take Thalia's level", s == 403, str(r))
s, r = level_up(a, a_id, thalia, HpMethod="roll", HpRoll=7)
check("a roll above the Hit Die is refused", s == 400, str(r))
s, r = level_up(a, a_id, thalia, HpMethod="average")
check("level 4 needs the improvement's points spent", s == 400 and "Improvement" in r["message"], str(r))
s, r = level_up(a, a_id, thalia, HpMethod="average", Increases={"int": 3})
check("one score can go up by 2 at most", s == 400, str(r))
# New spells come with the level (#277)
call("POST", "/api/Player/SetCharacterSpells", a, {"userId": a_id, "characterId": thalia,
     "spells": [{"key": "fire-bolt", "prepared": True}, {"key": "magic-missile", "prepared": True}]})
ok_points = {"int": 1, "con": 1}
for label, spells in [
    ("a spell Thalia already has", [{"key": "magic-missile", "prepared": True}]),
    ("a spell that isn't in the rules", [{"key": "wish-of-wishes", "prepared": True}]),
    ("the same new spell twice", [{"key": "shield", "prepared": True}, {"key": "shield", "prepared": False}]),
    ("more than 20 new spells", [{"key": f"s{i}", "prepared": True} for i in range(21)]),
]:
    s, r = level_up(a, a_id, thalia, HpMethod="average", Increases=ok_points, NewSpells=spells)
    check(f"level up refuses {label}, and nothing is taken", s == 400 and get_sheet(a, a_id, thalia)["level"] == 3, str(r))
s, r = level_up(a, a_id, thalia, HpMethod="average", Increases=ok_points,
                NewSpells=[{"key": "light", "prepared": True}, {"key": "shield", "prepared": False}])
res = r.get("result") or {}
sp = get_sheet(a, a_id, thalia)["spells"]
check("the new spells join Thalia's spells with the level", [(x["key"], x["prepared"]) for x in sp] ==
      [("fire-bolt", True), ("light", True), ("magic-missile", True), ("shield", False)], str(sp))
# average d6 = 4, CON 13 -> 14 raises the modifier from +1 to +2: 4 + 1 for the level, + 1 for each of the 4 levels
check("Thalia takes level 4: +9 HP, INT 18, CON 14", s == 200 and res.get("level") == 4 and res.get("hpGain") == 9
      and res.get("maxHp") == 29 and res.get("currentHp") == 23 and res.get("intelligence") == 18 and res.get("constitution") == 14, str(r))
sh = get_sheet(a, a_id, thalia)
check("the sheet has the new level and no level waiting", sh["level"] == 4 and sh["maxHp"] == 29 and sh["levelUpPending"] is False, str(sh))
s, r = level_up(a, a_id, thalia, HpMethod="average")
check("the level can't be taken twice", s == 400, str(r))

post(dm, "AwardLevel", {"CampaignId": camp, "CharacterIds": [thalia]})
s, r = level_up(a, a_id, thalia, HpMethod="average", Increases={"str": 2})
check("level 5 gives no improvement points", s == 400, str(r))
s, r = level_up(a, a_id, thalia, HpMethod="roll", HpRoll=1)
check("a roll of 1 still gives at least 1 HP with the CON bonus", s == 200 and r["result"]["hpGain"] == 3 and r["result"]["level"] == 5, str(r))
check("a level with no new spells keeps the spells", len(get_sheet(a, a_id, thalia)["spells"]) == 4)

# --- remove a player ---
post(dm, "AwardLevel", {"CampaignId": camp, "CharacterIds": [thalia]})
s, r = post(a, "RemovePlayer", {"CampaignId": camp, "CharacterId": wren})
check("a player can't remove others", s == 403, str(r))
s, r = post(dm, "RemovePlayer", {"CampaignId": camp, "CharacterId": oc["playerId"]})
check("removing a character who isn't in the campaign is refused", s == 400, str(r))
s, r = post(dm, "RemovePlayer", {"CampaignId": camp, "CharacterId": thalia})
check("the GM removes Thalia", s == 200 and r["success"] and thalia not in players() and wren in players(), str(r))
sh = get_sheet(a, a_id, thalia)
check("Thalia stays Alice's, with her sheet, and the waiting level is dropped", sh["level"] == 5 and sh["levelUpPending"] is False, str(sh))

# --- archive and restore ---
_, r = call("POST", "/api/Session/StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [wren]})
live = r["sessionId"]
s, r = post(a, "ArchiveCampaign", {"CampaignId": camp, "Archived": True})
check("a player can't archive the campaign", s == 403, str(r))
s, r = post(dm, "ArchiveCampaign", {"CampaignId": camp, "Archived": True})
check("the GM archives it", s == 200 and r["success"] and campaigns()[camp]["archived"] is True and campaigns()[camp2]["archived"] is False, str(r))
s, r = call("GET", f"/api/CampaignNew/GetCampaignCode/{camp}", dm)
check("archiving drops the invite code", s == 200 and not r.get("campaignRoomCode"), str(r))
_, r = call("GET", f"/api/Session/GetSessionHistory/{dm_id}/{camp}", dm)
check("archiving ends the live session", r["liveSessionNumber"] is None and len(r["sessions"]) == 1, str(r))
s, r = call("POST", "/api/Session/StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [wren]})
check("an archived campaign can't start a session", s != 200 or not r.get("success"), str(r))
s, r = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
check("an archived campaign can't make a code", s != 200 or not (r or {}).get("campaignRoomCode"), str(r))
s, r = post(dm, "AwardLevel", {"CampaignId": camp, "CharacterIds": [wren]})
check("an archived campaign can't award levels", s == 400, str(r))
s, r = post(dm, "ArchiveCampaign", {"CampaignId": camp, "Archived": False})
check("the GM restores it", s == 200 and campaigns()[camp]["archived"] is False, str(r))
s, r = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
check("a restored campaign can make a code again", s == 200 and r.get("campaignRoomCode"), str(r))

print(f"\n{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
