"""End-to-end test of GM tools (#176 sections 3 and 4): NPCs, the monster library, and using both in prepared encounters and fights."""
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


dm_id, dm = user("dm")
a_id, a = user("alice")
o_id, o = user("otherdm")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Camp" + RUN, "UpdateTime": 1})
camp = c["campaignId"]
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Second" + RUN, "UpdateTime": 1})
camp2 = c["campaignId"]
_, c = call("POST", "/api/CampaignNew/CreateCampaign", o, {"UserId": o_id, "Name": "Other" + RUN, "UpdateTime": 1})
other_camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
_, ch = call("POST", "/api/Player/CreatePlayer", a, {"Name": "Svalbard", "UserId": a_id, "UpdateTime": 2})
sv = ch["playerId"]
call("PATCH", "/api/Player/AddPlayerToCampaign", a, {"UserId": a_id, "CharacterId": sv, "RoomCode": code["campaignRoomCode"], "UpdateTime": 3})

def save_npc(tok=dm, uid=dm_id, **kw):
    body = {"UserId": uid, "Id": 0, "CampaignId": camp, "Name": "", "Role": "", "Location": "", "Faction": "", "Status": 1, "Attitude": 0,
            "MaxHp": 9, "ArmorClass": 10, "InitiativeBonus": 0, "Description": "", "Notes": "", "Sections": []}
    body.update(kw)
    return call("POST", "/api/Gm/SaveNpc", tok, body)

npcs = lambda tok=dm, uid=dm_id: call("GET", f"/api/Gm/GetNpcs/{uid}", tok)[1]["npcs"]
npc = lambda nid: next(n for n in npcs() if n["id"] == nid)
known = lambda tok=a, uid=a_id, cid=camp: call("GET", f"/api/Gm/GetKnownNpcs/{uid}/{cid}", tok)

# --- NPCs ---
s, r = save_npc(a, a_id, Name="Mother Ysolde")
check("a player can't create NPCs", s == 403)
s, r = save_npc(o, o_id, Name="Mother Ysolde")
check("another GM can't add NPCs to this campaign", s == 403)
s, r = save_npc(Name=" ")
check("an NPC needs a name", s == 400)
s, r = save_npc(Name="Ysolde", MaxHp=9, CurrentHp=12)
check("current HP can't be over max", s == 400)
s, r = save_npc(Name="Mother Ysolde", ShownName="The innkeeper", Role="Innkeeper", Location="The Gilded Stag", Attitude=1, MaxHp=9,
                Description="Runs the Gilded Stag. Kind and nervous.", Notes="Wrings her apron when the crypt comes up.",
                Sections=[{"Id": 0, "Title": "Her brother", "Body": "He is the drowned priest."}, {"Id": 0, "Title": "Debt", "Body": "She owes the guild."}])
ys = r["id"]
n = npc(ys)
check("a new NPC starts at full HP, alive, not yet met", n["currentHp"] == 9 and n["status"] == 1 and n["introduced"] is False, str(n))
check("a cover name hides the real one", n["shownName"] == "The innkeeper" and n["nameRevealed"] is False)
check("NPCs are listed with their campaign", n["campaignId"] == camp and n["campaignName"] == "Camp" + RUN)
check("secret sections start hidden", [x["isRevealed"] for x in n["sections"]] == [False, False])
check("other GMs don't see them", all(x["id"] != ys for x in npcs(o, o_id)))

s, r = known()
check("players see no NPCs before they're introduced", s == 200 and r["npcs"] == [], str(r))
s, r = known(o, o_id)
check("non-members can't see the campaign's NPCs", s == 403)

s, r = call("PATCH", "/api/Gm/IntroduceNpc", a, {"UserId": a_id, "NpcId": ys})
check("a player can't introduce NPCs", s == 403)
call("PATCH", "/api/Gm/IntroduceNpc", dm, {"UserId": dm_id, "NpcId": ys})
kn = known()[1]["npcs"]
check("once introduced, players see the cover name and description only", len(kn) == 1 and kn[0]["name"] == "The innkeeper"
      and kn[0]["description"].startswith("Runs the Gilded Stag") and kn[0]["sections"] == [], str(kn))
check("players never get GM notes, attitude, HP or the real name", "Mother Ysolde" not in json.dumps(kn) and "apron" not in json.dumps(kn)
      and "attitude" not in kn[0] and "notes" not in kn[0] and "currentHp" not in kn[0])

sec = n["sections"][0]["id"]
s, r = call("PATCH", "/api/Gm/SetNpcSectionRevealed", a, {"UserId": a_id, "SectionId": sec, "IsRevealed": True})
check("a player can't reveal NPC secrets", s == 403)
call("PATCH", "/api/Gm/SetNpcSectionRevealed", dm, {"UserId": dm_id, "SectionId": sec, "IsRevealed": True})
kn = known()[1]["npcs"][0]
check("revealed secrets reach players one at a time", [x["title"] for x in kn["sections"]] == ["Her brother"] and "guild" not in json.dumps(kn))
call("PATCH", "/api/Gm/RevealNpcName", dm, {"UserId": dm_id, "NpcId": ys})
check("after the reveal players see the real name", known()[1]["npcs"][0]["name"] == "Mother Ysolde")

# editing keeps reveal state and section ids
n = npc(ys)
s, r = save_npc(Id=ys, Name="Mother Ysolde", ShownName="The innkeeper", Role="Innkeeper", MaxHp=10, Description="Runs the Gilded Stag.",
                Sections=[n["sections"][0], {"Id": 0, "Title": "Third", "Body": "x"}])
n = npc(ys)
check("editing keeps revealed sections, adds new hidden ones and drops removed ones",
      [(x["title"], x["isRevealed"]) for x in n["sections"]] == [("Her brother", True), ("Third", False)], str(n["sections"]))
check("editing doesn't hide a revealed name again", n["nameRevealed"] is True)
check("raising max HP keeps current HP", n["maxHp"] == 10 and n["currentHp"] == 9)

# --- monsters ---
mon = lambda tok=dm, uid=dm_id, **kw: call("POST", "/api/Gm/SaveMonster", tok, {"UserId": uid, "Id": 0, "Name": "", "Hp": 1, "ArmorClass": 10, "InitiativeBonus": 0, "Abilities": "", "Attacks": [], **kw})
monsters = lambda tok=dm, uid=dm_id: call("GET", f"/api/Gm/GetMonsters/{uid}", tok)[1]["monsters"]
s, r = mon(Name="Ash wight", Hp=0)
check("monster HP is validated", s == 400)
s, r = mon(Name="Ash wight", ShownName="Ash-covered corpse", Hp=45, HpDice="6d8 + 18", ArmorClass=14, InitiativeBonus=2, Cr="3",
           Attacks=[{"Name": "Life drain", "ToHit": 4, "Damage": "1d6 + 2 necrotic"}, {"Name": "Longsword", "ToHit": 4, "Damage": "1d8 + 2 slashing"}],
           Abilities="Life drain lowers the target's HP maximum.")
wight = r["id"]
m = next(x for x in monsters() if x["id"] == wight)
check("a monster keeps its stats and attacks in order", m["hp"] == 45 and m["hpDice"] == "6d8 + 18" and m["cr"] == "3"
      and [x["name"] for x in m["attacks"]] == ["Life drain", "Longsword"] and m["attacks"][0]["toHit"] == 4, str(m))
check("a monster you made isn't marked as an SRD copy", m["srdKey"] is None, str(m))

# SRD copies (#266): marked with the SRD monster they came from, which stays through edits
s, r = mon(Name="Goblin Warrior", Hp=10, ArmorClass=15, InitiativeBonus=2, SrdKey="goblin-warrior")
check("an SRD monster can be copied into the library", r["success"], str(r))
gob = r["id"]
check("the copy is marked with its SRD monster", next(x for x in monsters() if x["id"] == gob)["srdKey"] == "goblin-warrior")
mon(Id=gob, Name="Goblin Warrior", Hp=12, ArmorClass=15, InitiativeBonus=2)
g = next(x for x in monsters() if x["id"] == gob)
check("editing a copy keeps it marked as SRD", g["srdKey"] == "goblin-warrior" and g["hp"] == 12, str(g))
s, r = mon(Name="Nothing", Hp=5, SrdKey="no-such-monster")
check("a copy of an SRD monster that doesn't exist is refused", r["success"] is False)
s, r = mon(Name="Odd", Hp=5, SrdKey="Bad Key!")
check("a malformed SRD key is refused", s == 400)
call("DELETE", f"/api/Gm/DeleteMonster/{dm_id}/{gob}", dm)
check("other GMs don't see your monsters", monsters(o, o_id) == [])
s, r = mon(o, o_id, Id=wight, Name="Stolen", Hp=5)
check("another GM can't edit your monster", r["success"] is False)
s, r = call("DELETE", f"/api/Gm/DeleteMonster/{o_id}/{wight}", o)
check("another GM can't delete your monster", r["success"] is False and any(x["id"] == wight for x in monsters()))

# NPC using a monster's stats
s, r = save_npc(Name="Brother Caddoc", StatMonsterId=wight, MaxHp=45, ArmorClass=14, InitiativeBonus=2)
cad = r["id"]
check("an NPC can use your monster's stats", npc(cad)["statMonsterName"] == "Ash wight")
_, om = mon(o, o_id, Name="Their goblin", Hp=7)
s, r = save_npc(Name="Spy", StatMonsterId=om["id"])
check("an NPC can't use another GM's monster", r["success"] is False)

# --- prepared encounters with NPCs and library monsters ---
prep = lambda **kw: call("POST", "/api/Prep/SavePreparedEncounter", dm, {"UserId": dm_id, "CampaignId": camp, "Id": 0, "Name": "Crypt", "Notes": "", "Monsters": [], "LootItemIds": [], **kw})
s, r = prep(Monsters=[{"NpcId": ys}, {"NpcId": ys}])
check("an NPC can only be in an encounter once", r["success"] is False)
_, other_npc = save_npc(o, o_id, CampaignId=other_camp, Name="Their NPC")
s, r = prep(Monsters=[{"NpcId": other_npc["id"]}])
check("NPCs from other campaigns are refused", r["success"] is False)
s, r = prep(Monsters=[{"MonsterId": om["id"], "Count": 1}])
check("other GMs' monsters are refused", r["success"] is False)
s, r = prep(Monsters=[{"NpcId": cad}, {"MonsterId": wight, "Count": 2}, {"Name": "Rat", "ShownName": "Something small", "Hp": 3, "ArmorClass": 10, "InitiativeBonus": 0, "Count": 1}])
crypt = r["id"]
check("an encounter can mix NPCs, library monsters and custom ones", r["success"], str(r))
pe = call("GET", f"/api/Prep/GetPreparedEncounters/{dm_id}/{camp}", dm)[1]["encounters"][0]
ms = pe["monsters"]
check("the prepared encounter shows current stats and links", ms[0]["npcId"] == cad and ms[0]["hp"] == 45 and ms[1]["monsterId"] == wight
      and ms[1]["shownName"] == "Ash-covered corpse" and ms[2]["shownName"] == "Something small", str(ms))
m = next(x for x in monsters() if x["id"] == wight)
check("a monster lists the encounters it's in", m["usedIn"] == ["Crypt (Camp" + RUN + ")"], str(m["usedIn"]))
check("an NPC lists the encounters they're in", npc(cad)["usedIn"] == ["Crypt"])

# Brother Caddoc is hurt before the fight: he comes in on his current HP
save_npc(Id=cad, Name="Brother Caddoc", ShownName="Hooded figure", StatMonsterId=wight, MaxHp=45, CurrentHp=30, ArmorClass=14, InitiativeBonus=2)
mon(Id=wight, Name="Ash wight", ShownName="Ash-covered corpse", Hp=50, ArmorClass=15, InitiativeBonus=2, Attacks=[])

_, r = call("POST", "/api/Session/StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv]})
sid = r["sessionId"]
act = lambda path, tok, uid, **body: call("POST", "/api/Session/" + path, tok, {"UserId": uid, "SessionId": sid, **body})
enc = lambda uid=dm_id, tok=dm: call("GET", f"/api/Session/GetLiveSession/{uid}/{camp}", tok)[1]["encounter"]
s, r = act("StartEncounter", dm, dm_id, PreparedEncounterId=crypt)
check("the fight starts from the prepared encounter", r["success"], str(r))
e = enc()
by = {x["name"]: x for x in e["combatants"]}
check("cover names are what everyone sees in the turn order", sorted(by) == ["Ash-covered corpse 1", "Ash-covered corpse 2", "Hooded figure", "Something small", "Svalbard"], str(sorted(by)))
check("the GM also gets the real names", by["Hooded figure"]["realName"] == "Brother Caddoc" and by["Ash-covered corpse 2"]["realName"] == "Ash wight 2"
      and by["Something small"]["realName"] == "Rat" and by["Svalbard"]["realName"] is None)
check("the NPC comes in on their current HP", by["Hooded figure"]["hp"] == 30 and by["Hooded figure"]["maxHp"] == 45 and by["Hooded figure"]["npcId"] == cad)
check("library monsters use their current stats", by["Ash-covered corpse 1"]["maxHp"] == 50 and by["Ash-covered corpse 1"]["armorClass"] == 15)
pe = enc(a_id, a)
check("players never get real names or NPC links", "Brother Caddoc" not in json.dumps(pe) and "Ash wight" not in json.dumps(pe)
      and all(x.get("realName") is None and x.get("npcId") is None for x in pe["combatants"]))

s, r = act("AddMonsters", dm, dm_id, Monsters=[{"NpcId": cad}])
check("an NPC can't join the same fight twice", len(enc()["combatants"]) == 5)
s, r = act("AddMonsters", dm, dm_id, Monsters=[{"NpcId": ys}])
check("another NPC can join mid-fight (name revealed, so no cover)", any(x["name"] == "Mother Ysolde" and x["realName"] is None for x in enc()["combatants"]))

act("AdjustMonsterHp", dm, dm_id, CombatantId=by["Hooded figure"]["id"], Delta=-12)
act("EndCombat", dm, dm_id)
check("the NPC keeps the HP they end the fight on", npc(cad)["currentHp"] == 18, str(npc(cad)["currentHp"]))
check("an untouched NPC keeps theirs too", npc(ys)["currentHp"] == 9)
call("POST", "/api/Session/EndSession", dm, {"UserId": dm_id, "SessionId": sid})

s, r = call("PATCH", "/api/Gm/HealNpc", dm, {"UserId": dm_id, "NpcId": cad})
check("Heal to full", npc(cad)["currentHp"] == 45)

# --- copying and deleting ---
s, r = call("POST", "/api/Gm/CopyNpc", dm, {"UserId": dm_id, "NpcId": ys, "ToCampaignId": other_camp})
check("you can't copy an NPC into someone else's campaign", s == 403)
s, r = call("POST", "/api/Gm/CopyNpc", dm, {"UserId": dm_id, "NpcId": ys, "ToCampaignId": camp2})
copy = npc(r["id"])
check("a copy is someone the new party hasn't met, with secrets hidden",
      copy["campaignId"] == camp2 and copy["introduced"] is False and copy["nameRevealed"] is False and copy["currentHp"] == copy["maxHp"]
      and [x["isRevealed"] for x in copy["sections"]] == [False, False], str(copy))
check("the copy isn't known to the first campaign's players", [x["id"] for x in known()[1]["npcs"]] == [ys])

s, r = call("DELETE", f"/api/Gm/DeleteNpc/{a_id}/{cad}", a)
check("a player can't delete NPCs", s == 403)
call("DELETE", f"/api/Gm/DeleteNpc/{dm_id}/{cad}", dm)
pe = call("GET", f"/api/Prep/GetPreparedEncounters/{dm_id}/{camp}", dm)[1]["encounters"][0]
check("deleting an NPC takes them out of encounters", all(x.get("npcId") != cad for x in pe["monsters"]) and len(pe["monsters"]) == 2)
s, r = call("DELETE", f"/api/Gm/DeleteMonster/{dm_id}/{wight}", dm)
pe = call("GET", f"/api/Prep/GetPreparedEncounters/{dm_id}/{camp}", dm)[1]["encounters"][0]
check("deleting a monster takes it out of encounters", r["success"] and [x["name"] for x in pe["monsters"]] == ["Rat"], str(pe["monsters"]))

_, r = call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)
check("a campaign with NPCs can be deleted", isinstance(r, dict) and r["success"] is True, str(r))
check("its NPCs go with it", all(x["campaignId"] != camp for x in npcs()))

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
