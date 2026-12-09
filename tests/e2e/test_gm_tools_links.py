"""End-to-end test of #238: a campaign's copy of an NPC or encounter kept in GM tools remembers its original, so GM
tools lists which campaigns already have one. Deleting or moving the original unlinks the copies, which stay."""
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


def campaign(tok, uid, name):
    _, c = call("POST", "/api/CampaignNew/CreateCampaign", tok, {"UserId": uid, "Name": name + RUN, "UpdateTime": 1})
    return c["campaignId"]


gm_id, gm = user("gm")
o_id, o = user("othergm")
camp = campaign(gm, gm_id, "Lost Mine")
camp2 = campaign(gm, gm_id, "Frostmaw")
other_camp = campaign(o, o_id, "Other")


def copies(entry):
    return [(c["campaignId"], c["campaignName"]) for c in entry.get("inCampaigns", [])] if entry else None


# ---- NPCs ------------------------------------------------------------------------------------------------------------
def save_npc(tok=gm, uid=gm_id, **kw):
    body = {"UserId": uid, "Id": 0, "CampaignId": None, "Name": "", "Role": "", "Location": "", "Faction": "", "Status": 1, "Attitude": 0,
            "MaxHp": 9, "ArmorClass": 10, "InitiativeBonus": 0, "Description": "", "Notes": "", "Sections": []}
    body.update(kw)
    return call("POST", "/api/Gm/SaveNpc", tok, body)


npcs = lambda tok=gm, uid=gm_id: call("GET", f"/api/Gm/GetNpcs/{uid}", tok)[1]["npcs"]
npc = lambda nid: next((x for x in npcs() if x["id"] == nid), None)
copy_npc = lambda tok, uid, nid, cid: call("POST", "/api/Gm/CopyNpc", tok, {"UserId": uid, "NpcId": nid, "ToCampaignId": cid})

_, r = save_npc(Name="Sildar", Status=2, Attitude=1)
sildar = r["id"]
check("a new NPC in GM tools is in no campaign", copies(npc(sildar)) == [], json.dumps(npc(sildar)))

s, r = copy_npc(o, o_id, sildar, other_camp)
check("another GM can't copy it into their campaign", s == 403, str(s))
s, r = copy_npc(gm, gm_id, sildar, camp)
sildar_lm = r.get("id") if isinstance(r, dict) else None
check("the GM adds a copy to a campaign", s == 200 and r["success"] and sildar_lm, msg(r))
check("GM tools lists the campaign that has it", copies(npc(sildar)) == [(camp, "Lost Mine" + RUN)], json.dumps(copies(npc(sildar))))
check("the copy is a fresh one: alive, in the campaign", npc(sildar_lm)["status"] == 1 and npc(sildar_lm)["campaignId"] == camp)
check("the campaign's copy lists no campaigns of its own", copies(npc(sildar_lm)) == [])

# A copy of the campaign's copy still counts for the GM tools original.
s, r = copy_npc(gm, gm_id, sildar_lm, camp2)
sildar_fm = r.get("id") if isinstance(r, dict) else None
check("a copy of a copy is linked to the GM tools original",
      sorted(copies(npc(sildar))) == sorted([(camp, "Lost Mine" + RUN), (camp2, "Frostmaw" + RUN)]), json.dumps(copies(npc(sildar))))
s, r = copy_npc(gm, gm_id, sildar, camp)
check("adding it twice to one campaign lists that campaign once", s == 200 and copies(npc(sildar)).count((camp, "Lost Mine" + RUN)) == 1)
check("another GM sees none of it", all(x["id"] not in (sildar, sildar_lm) for x in npcs(o, o_id)))

s, r = call("DELETE", f"/api/Gm/DeleteNpc/{gm_id}/{sildar}", gm)
check("deleting the GM tools NPC works", s == 200 and r["success"], msg(r))
check("...and the campaigns keep their copies", npc(sildar_lm) is not None and npc(sildar_fm) is not None)

# Moving a GM tools NPC into a campaign makes it a campaign's NPC: its copies stop pointing at it.
_, r = save_npc(Name="Glasstaff")
glass = r["id"]
copy_npc(gm, gm_id, glass, camp2)
check("a second NPC is copied in", copies(npc(glass)) == [(camp2, "Frostmaw" + RUN)])
s, r = call("PATCH", "/api/Gm/MoveNpcToCampaign", gm, {"UserId": gm_id, "NpcId": glass, "CampaignId": camp})
check("moving it into a campaign works", s == 200 and r["success"], msg(r))
check("...and it no longer lists the copies", copies(npc(glass)) == [], json.dumps(copies(npc(glass))))

# ---- encounters ------------------------------------------------------------------------------------------------------
GOBLINS = [{"Name": "Goblin", "Hp": 7, "ArmorClass": 15, "InitiativeBonus": 2, "Count": 3}]
_, r = call("POST", "/api/Prep/SavePreparedEncounter", gm, {"UserId": gm_id, "CampaignId": None, "Id": 0, "Name": "Goblin ambush", "Notes": "",
                                                              "Monsters": GOBLINS, "LootItemIds": [], "LootGold": 10})
ambush = r["id"]
library = lambda tok=gm, uid=gm_id: call("GET", f"/api/Prep/GetLibraryEncounters/{uid}", tok)[1]["encounters"]
enc = lambda: next((e for e in library() if e["id"] == ambush), None)
in_campaign = lambda cid: call("GET", f"/api/Prep/GetPreparedEncounters/{gm_id}/{cid}", gm)[1]["encounters"]
copy_enc = lambda tok, uid, cid: call("POST", "/api/Prep/CopyEncounterToCampaign", tok, {"UserId": uid, "Id": ambush, "CampaignId": cid})

check("a new encounter in GM tools is in no campaign", copies(enc()) == [], json.dumps(enc()))
s, _ = copy_enc(o, o_id, other_camp)
check("another GM can't copy it", s == 403, str(s))
s, r = copy_enc(gm, gm_id, camp)
check("the GM adds a copy to a campaign", s == 200 and r["success"], msg(r))
copy_enc(gm, gm_id, camp2)
check("GM tools lists both campaigns that have it",
      sorted(copies(enc())) == sorted([(camp, "Lost Mine" + RUN), (camp2, "Frostmaw" + RUN)]), json.dumps(copies(enc())))
lm = in_campaign(camp)
check("the campaign's copy lists no campaigns of its own", len(lm) == 1 and copies(lm[0]) == [], json.dumps(lm))
s, r = call("GET", f"/api/Prep/GetLibraryEncounters/{gm_id}", o)
check("another GM can't read the GM's GM tools encounters", s == 400, str(s))

s, r = call("DELETE", f"/api/Prep/DeletePreparedEncounter/{gm_id}/{ambush}", gm)
check("deleting the GM tools encounter works", s == 200 and r["success"], msg(r))
check("...and both campaigns keep their copies", len(in_campaign(camp)) == 1 and len(in_campaign(camp2)) == 1)

print(f"\n{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
