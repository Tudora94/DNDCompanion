"""End-to-end test of #222: encounters and NPCs kept in GM tools before they're in a campaign (encounters are copied in,
NPCs moved in), and gold as encounter loot, waiting in the GM's Loot tab once the fight ends."""
import os
import json, sys, random, urllib.request, urllib.error

BASE = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("DND_API", "http://localhost:5099")
RUN = str(random.randint(10000, 99999))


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


def msg(r):
    return r.get("message", "") if isinstance(r, dict) else str(r)


gm_id, gm = user("gm")
a_id, a = user("alice")
o_id, o = user("othergm")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", gm, {"UserId": gm_id, "Name": "Camp" + RUN, "UpdateTime": 1})
camp = c["campaignId"]
_, c = call("POST", "/api/CampaignNew/CreateCampaign", o, {"UserId": o_id, "Name": "Other" + RUN, "UpdateTime": 1})
other_camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", gm, {"CampaignId": camp})
_, ch = call("POST", "/api/Player/CreatePlayer", a, {"Name": "Svalbard", "UserId": a_id, "UpdateTime": 2})
sv = ch["playerId"]
call("PATCH", "/api/Player/AddPlayerToCampaign", a, {"UserId": a_id, "CharacterId": sv, "RoomCode": code["campaignRoomCode"], "UpdateTime": 3})

GOBLINS = [{"Name": "Goblin", "Hp": 7, "ArmorClass": 15, "InitiativeBonus": 2, "Count": 3}]


def save_enc(tok=gm, uid=gm_id, **kw):
    body = {"UserId": uid, "CampaignId": None, "Id": 0, "Name": "", "Notes": "", "Monsters": [], "LootItemIds": [], "LootGold": 0}
    body.update(kw)
    return call("POST", "/api/Prep/SavePreparedEncounter", tok, body)


library = lambda tok=gm, uid=gm_id: call("GET", f"/api/Prep/GetLibraryEncounters/{uid}", tok)
in_campaign = lambda: call("GET", f"/api/Prep/GetPreparedEncounters/{gm_id}/{camp}", gm)[1]["encounters"]

# ---- encounters in GM tools ---------------------------------------------------------------------------------------
s, r = save_enc(Name="Goblin ambush", Notes="On the road", Monsters=GOBLINS, LootGold=120)
ambush = r.get("id") if isinstance(r, dict) else None
check("a GM can prepare an encounter with no campaign", s == 200 and r["success"] and ambush, msg(r))
s, r = library()
mine = next((e for e in r.get("encounters", []) if e["id"] == ambush), None) if s == 200 else None
check("it's listed in GM tools with its monsters and gold",
      mine and mine["campaignId"] is None and mine["lootGold"] == 120 and mine["monsters"][0]["count"] == 3 and mine["notes"] == "On the road", json.dumps(mine))
check("it isn't in any campaign's list", all(e["id"] != ambush for e in in_campaign()))
s, r = library(o, o_id)
check("another GM doesn't see it", s == 200 and all(e["id"] != ambush for e in r["encounters"]))
s, _ = library(o, gm_id)
check("GetLibraryEncounters with another user's token is refused", s == 400, str(s))

s, r = save_enc(Id=ambush, Name="Goblin ambush", Monsters=GOBLINS, LootGold=150)
check("the GM can edit it in GM tools", s == 200 and r["success"] and next(e for e in library()[1]["encounters"] if e["id"] == ambush)["lootGold"] == 150, msg(r))
s, r = save_enc(o, o_id, Id=ambush, Name="Stolen", Monsters=GOBLINS)
check("another GM can't edit it", s == 403, str(s))
s, r = save_enc(Name="Rich", LootGold=2_000_000)
check("gold over 1,000,000 gp is refused", s == 400, msg(r))
s, r = save_enc(Name="Negative", LootGold=-5)
check("negative gold is refused", s == 400, msg(r))
_, it = call("POST", "/api/Inventory/CreateInventoryItem", gm, {"UserId": gm_id, "CampaignId": camp, "ItemName": "Gem", "ItemDescription": "", "ItemDetail": "", "UpdateTime": 5})
s, r = save_enc(Name="With items", LootItemIds=[it["itemId"]])
check("item loot waits until the encounter is in a campaign", s == 400, msg(r))

# ---- copying into a campaign ---------------------------------------------------------------------------------------
copy = lambda tok, uid, eid, cid: call("POST", "/api/Prep/CopyEncounterToCampaign", tok, {"UserId": uid, "Id": eid, "CampaignId": cid})
s, r = copy(gm, gm_id, ambush, other_camp)
check("it can't be copied into someone else's campaign", s == 403, str(s))
s, r = copy(o, o_id, ambush, other_camp)
check("another GM can't copy it into their campaign", s == 403, str(s))
s, r = copy(gm, gm_id, ambush, camp)
camp_ambush = r.get("id") if isinstance(r, dict) else None
copied = next((e for e in in_campaign() if e["id"] == camp_ambush), None)
check("the GM copies it into their campaign", s == 200 and r["success"] and copied and copied["campaignId"] == camp
      and copied["lootGold"] == 150 and copied["monsters"][0]["name"] == "Goblin" and copied["monsters"][0]["count"] == 3, json.dumps(copied))
check("the original stays in GM tools", any(e["id"] == ambush for e in library()[1]["encounters"]))
s, r = copy(gm, gm_id, camp_ambush, camp)
check("a campaign's encounter can't be copied this way", r["success"] is False, msg(r))
s, r = save_enc(Id=camp_ambush, CampaignId=camp, Name="Goblin ambush", Monsters=GOBLINS, LootGold=150, LootItemIds=[it["itemId"]])
check("the copy takes item loot in its campaign", s == 200 and r["success"], msg(r))
s, r = save_enc(Id=camp_ambush, CampaignId=None, Name="Goblin ambush", Monsters=GOBLINS)
check("a campaign's encounter can't be saved as if it were in GM tools", r["success"] is False, msg(r))

# ---- NPCs in GM tools ----------------------------------------------------------------------------------------------
def save_npc(tok=gm, uid=gm_id, **kw):
    body = {"UserId": uid, "Id": 0, "CampaignId": None, "Name": "", "Role": "", "Location": "", "Faction": "", "Status": 1, "Attitude": 0,
            "MaxHp": 9, "ArmorClass": 10, "InitiativeBonus": 0, "Description": "", "Notes": "", "Sections": []}
    body.update(kw)
    return call("POST", "/api/Gm/SaveNpc", tok, body)


npcs = lambda tok=gm, uid=gm_id: call("GET", f"/api/Gm/GetNpcs/{uid}", tok)[1]["npcs"]
s, r = save_npc(Name="Vessa Thorn", ShownName="The cloaked woman", MaxHp=22, Sections=[{"Id": 0, "Title": "Secret", "Body": "Works for the cult"}])
vessa = r.get("id") if isinstance(r, dict) else None
n = next((x for x in npcs() if x["id"] == vessa), None)
check("a GM can make an NPC with no campaign", s == 200 and n and n["campaignId"] is None and n["sections"][0]["title"] == "Secret", msg(r))
check("it's listed before the campaigns' NPCs", npcs()[0]["id"] == vessa if n else False)
check("another GM doesn't see it", all(x["id"] != vessa for x in npcs(o, o_id)))
s, r = save_npc(Id=vessa, Name="Vessa Thorn", ShownName="The cloaked woman", MaxHp=22, CurrentHp=15, Sections=n["sections"] if n else [])
check("the GM can edit it", s == 200 and r["success"] and next(x for x in npcs() if x["id"] == vessa)["currentHp"] == 15, msg(r))
s, _ = save_npc(o, o_id, Id=vessa, Name="Taken")
check("another GM can't edit it", s == 403, str(s))
s, r = call("PATCH", "/api/Gm/IntroduceNpc", gm, {"UserId": gm_id, "NpcId": vessa})
check("an NPC in GM tools can't be introduced: there's no party yet", r["success"] is False, msg(r))
s, r = save_enc(Name="With NPC", Monsters=[{"NpcId": vessa, "Name": "", "Hp": 1, "ArmorClass": 10, "InitiativeBonus": 0, "Count": 1}])
check("an encounter in GM tools can't take an NPC", s == 400, msg(r))
s, r = save_enc(CampaignId=camp, Name="Camp NPC fight", Monsters=[{"NpcId": vessa, "Name": "", "Hp": 1, "ArmorClass": 10, "InitiativeBonus": 0, "Count": 1}])
check("nor can a campaign's encounter until they're moved in", r["success"] is False, msg(r))

move = lambda tok, uid, nid, cid: call("PATCH", "/api/Gm/MoveNpcToCampaign", tok, {"UserId": uid, "NpcId": nid, "CampaignId": cid})
s, _ = move(gm, gm_id, vessa, other_camp)
check("it can't be moved into someone else's campaign", s == 403, str(s))
s, _ = move(o, o_id, vessa, other_camp)
check("another GM can't move it", s == 403, str(s))
s, r = move(gm, gm_id, vessa, camp)
n = next((x for x in npcs() if x["id"] == vessa), None)
check("the GM moves it into their campaign, HP and secrets included",
      s == 200 and r["success"] and n["campaignId"] == camp and n["campaignName"] == "Camp" + RUN and n["currentHp"] == 15 and len(n["sections"]) == 1, msg(r))
check("...so it's no longer in GM tools", sum(1 for x in npcs() if x["id"] == vessa) == 1 and n["campaignId"] is not None)
s, r = move(gm, gm_id, vessa, camp)
check("an NPC already in a campaign can't be moved again", r["success"] is False, msg(r))
_, r = call("GET", f"/api/Gm/GetKnownNpcs/{a_id}/{camp}", a)
check("players haven't met them yet", all(x["id"] != vessa for x in r["npcs"]))
s, r = call("PATCH", "/api/Gm/IntroduceNpc", gm, {"UserId": gm_id, "NpcId": vessa})
check("once in the campaign they can be introduced", r["success"], msg(r))
s, r = save_enc(CampaignId=camp, Name="Camp NPC fight", Monsters=[{"NpcId": vessa, "Name": "", "Hp": 1, "ArmorClass": 10, "InitiativeBonus": 0, "Count": 1}])
check("...and join the campaign's encounters", r["success"], msg(r))

doomed = save_npc(Name="Doomed")[1]["id"]
s, _ = call("DELETE", f"/api/Gm/DeleteNpc/{o_id}/{doomed}", o)
check("another GM can't delete an NPC in GM tools", s == 403, str(s))
s, r = call("DELETE", f"/api/Gm/DeleteNpc/{gm_id}/{doomed}", gm)
check("the GM deletes one", r["success"] and all(x["id"] != doomed for x in npcs()), msg(r))

# ---- gold loot after a fight -----------------------------------------------------------------------------------------
_, r = call("POST", "/api/Session/StartSession", gm, {"UserId": gm_id, "CampaignId": camp, "CharacterIds": [sv]})
sid = r["sessionId"]
act = lambda path, tok, uid, **body: call("POST", "/api/Session/" + path, tok, {"UserId": uid, "SessionId": sid, **body})
live = lambda tok=gm, uid=gm_id: call("GET", f"/api/Session/GetLiveSession/{uid}/{camp}", tok)[1]

s, r = act("StartEncounter", gm, gm_id, PreparedEncounterId=ambush)
check("an encounter still in GM tools can't be started in a campaign", r["success"] is False, msg(r))
act("StartEncounter", gm, gm_id, PreparedEncounterId=camp_ambush)
check("no gold waits while the fight is on", live()["encounterGold"] == [])
act("EndCombat", gm, gm_id)
g = live()["encounterGold"]
check("once it ends, its gold waits in the GM's Loot tab", len(g) == 1 and g[0]["gold"] == 150 and g[0]["name"] == "Goblin ambush", json.dumps(g))
eid = g[0]["encounterId"] if g else 0
pl = live(a, a_id)
check("players don't get it", pl.get("encounterGold") in (None, []), json.dumps(pl.get("encounterGold")))
_, sheet = call("GET", f"/api/Player/GetCharacterSheet/{a_id}/{sv}", a)
before = sheet.get("sheet", {}).get("gold", 0) if isinstance(sheet, dict) and sheet.get("sheet") else 0
s, r = act("SkipEncounterGold", a, a_id, EncounterId=eid)
check("a player can't skip it", s == 403 or r.get("success") is False, str(s))
s, r = act("GiveCoins", gm, gm_id, Gold=140, CharacterIds=[sv], ToPartyFund=False, FromEncounterId=eid)
check("the GM gives it out (the amount can be changed)", s == 200 and r["success"], msg(r))
check("...which clears it from the Loot tab", live()["encounterGold"] == [])
_, sheet = call("GET", f"/api/Player/GetCharacterSheet/{a_id}/{sv}", a)
after = sheet.get("sheet", {}).get("gold", 0) if isinstance(sheet, dict) and sheet.get("sheet") else None
check("...and the character got the gold", after == before + 140, f"{before} -> {after}")
s, r = act("GiveCoins", gm, gm_id, Gold=150, CharacterIds=[sv], ToPartyFund=False, FromEncounterId=eid)
check("the same gold can't be given twice", r["success"] is False, msg(r))

act("StartEncounter", gm, gm_id, PreparedEncounterId=camp_ambush)
act("EndCombat", gm, gm_id)
g = live()["encounterGold"]
check("running the encounter again brings its gold again", len(g) == 1 and g[0]["gold"] == 150)
s, r = act("SkipEncounterGold", gm, gm_id, EncounterId=g[0]["encounterId"] if g else 0)
check("the GM can skip it, handing nothing out", r["success"] and live()["encounterGold"] == [], msg(r))
_, sheet = call("GET", f"/api/Player/GetCharacterSheet/{a_id}/{sv}", a)
check("...and nobody got gold", (sheet.get("sheet", {}) or {}).get("gold") == after)
s, r = act("SkipEncounterGold", gm, gm_id, EncounterId=g[0]["encounterId"] if g else 0)
check("skipping twice is refused", r["success"] is False, msg(r))
act("StartEncounter", gm, gm_id, Monsters=GOBLINS)
act("EndCombat", gm, gm_id)
check("a fight that wasn't prepared has no gold waiting", live()["encounterGold"] == [])
call("POST", "/api/Session/EndSession", gm, {"UserId": gm_id, "SessionId": sid})

# ---- deleting ----------------------------------------------------------------------------------------------------------
s, _ = call("DELETE", f"/api/Prep/DeletePreparedEncounter/{o_id}/{ambush}", o)
check("another GM can't delete an encounter in GM tools", s == 403, str(s))
s, r = call("DELETE", f"/api/Prep/DeletePreparedEncounter/{gm_id}/{ambush}", gm)
check("the GM deletes it from GM tools", r["success"] and all(e["id"] != ambush for e in library()[1]["encounters"]), msg(r))
check("...and the campaign's copy stays", any(e["id"] == camp_ambush for e in in_campaign()))

# Deleting the account takes what's kept in GM tools with it.
d_id, d = user("leaving")
save_enc(d, d_id, Name="Leaver's fight", Monsters=GOBLINS, LootGold=5)
save_npc(d, d_id, Name="Leaver's NPC")
s, r = call("DELETE", f"/api/Auth/DeleteAccount/{d_id}", d)
check("an account with encounters and NPCs in GM tools can be deleted", s == 200, f"{s} {msg(r)}")

print(f"\n{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
