"""End-to-end test of step 3: prepared encounters, loot bundles, campaign-wide handouts and reveal pop-ups."""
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
b_id, b = user("bob")
o_id, o = user("otherdm")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Camp" + RUN, "UpdateTime": 1})
camp = c["campaignId"]
_, c2 = call("POST", "/api/CampaignNew/CreateCampaign", o, {"UserId": o_id, "Name": "Other" + RUN, "UpdateTime": 1})
other_camp = c2["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
chars = {}
for uid, tok, nm in [(a_id, a, "Svalbard"), (b_id, b, "Mira")]:
    _, ch = call("POST", "/api/Player/CreatePlayer", tok, {"Name": nm, "UserId": uid, "UpdateTime": 2})
    chars[nm] = ch["playerId"]
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": ch["playerId"], "RoomCode": code["campaignRoomCode"], "UpdateTime": 3})
sv, mi = chars["Svalbard"], chars["Mira"]

def item(name, typ=0, secret=None, campaign=None, tok=dm, uid=dm_id):
    body = {"UserId": uid, "CampaignId": campaign or camp, "ItemName": name, "ItemDescription": "", "ItemDetail": "", "ItemType": typ, "UpdateTime": 5}
    if secret:
        body["Sections"] = [{"Title": secret, "Body": "SECRET", "IsRevealed": False}]
    return call("POST", "/api/Inventory/CreateInventoryItem", tok, body)[1]["itemId"]

amulet = item("Amulet of Whispers", 1, "Curse")
gold = item("Pouch of 30 gp")
note = item("Letter from the priest", 2)
foreign = item("Someone else's sword", campaign=other_camp, tok=o, uid=o_id)

prep = lambda tok, uid, **kw: call("POST", "/api/Prep/SavePreparedEncounter", tok, {"UserId": uid, "CampaignId": camp, "Id": 0, "Name": "", "Notes": "", "Monsters": [], "LootItemIds": [], **kw})
crypt_monsters = [{"Name": "Skeleton", "Hp": 13, "ArmorClass": 13, "InitiativeBonus": 2, "Count": 2}, {"Name": "Drowned Priest", "Hp": 27, "ArmorClass": 12, "InitiativeBonus": 0, "Count": 1}]

# --- preparing ---
s, r = prep(a, a_id, Name="Crypt", Monsters=crypt_monsters)
check("a player can't prepare encounters", s == 403)
s, r = prep(dm, dm_id, Name=" ", Monsters=crypt_monsters)
check("an encounter needs a name", s == 400)
s, r = prep(dm, dm_id, Name="Crypt", Monsters=[{"Name": "Rat", "Hp": 0, "ArmorClass": 10, "InitiativeBonus": 0, "Count": 1}])
check("monsters are validated", s == 400, r.get("message", "") if isinstance(r, dict) else str(r))
s, r = prep(dm, dm_id, Name="Drowned Crypt", Notes="Flooded, knee-deep water", Monsters=crypt_monsters, LootItemIds=[foreign])
check("loot from another campaign is refused", r["success"] is False, r["message"])
s, r = prep(dm, dm_id, Name="Drowned Crypt", Notes="Flooded, knee-deep water", Monsters=crypt_monsters, LootItemIds=[amulet, gold])
crypt = r["id"]
check("DM prepares the Drowned Crypt with monsters and loot", r["success"] and crypt > 0)
s, r = call("GET", f"/api/Prep/GetPreparedEncounters/{dm_id}/{camp}", dm)
e = r["encounters"][0]
check("it lists with its monsters, notes and loot", e["name"] == "Drowned Crypt" and e["notes"] == "Flooded, knee-deep water" and [m["name"] for m in e["monsters"]] == ["Skeleton", "Drowned Priest"] and sorted(l["name"] for l in e["loot"]) == ["Amulet of Whispers", "Pouch of 30 gp"])
s, _ = call("GET", f"/api/Prep/GetPreparedEncounters/{a_id}/{camp}", a)
check("players can't see prepared encounters", s == 403)
s, r = prep(dm, dm_id, Id=crypt, Name="Drowned Crypt", Notes="Flooded", Monsters=crypt_monsters[:1], LootItemIds=[amulet])
e = call("GET", f"/api/Prep/GetPreparedEncounters/{dm_id}/{camp}", dm)[1]["encounters"][0]
check("editing replaces monsters and loot", [m["name"] for m in e["monsters"]] == ["Skeleton"] and [l["name"] for l in e["loot"]] == ["Amulet of Whispers"])
prep(dm, dm_id, Id=crypt, Name="Drowned Crypt", Notes="Flooded, knee-deep water", Monsters=crypt_monsters, LootItemIds=[amulet, gold])
s, r = prep(o, o_id, Id=crypt, Name="Hijack", CampaignId=other_camp)
check("another DM can't edit it through their own campaign", r["success"] is False)

# --- running it ---
_, r = call("POST", "/api/Session/StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv, mi]})
sid = r["sessionId"]
act = lambda path, tok, uid, **body: call("POST", "/api/Session/" + path, tok, {"UserId": uid, "SessionId": sid, **body})
live = lambda uid, tok: call("GET", f"/api/Session/GetLiveSession/{uid}/{camp}", tok)[1]

loot = live(dm_id, dm)["loot"]
check("session loot shows which encounter it's for, grouped first", [(x["name"], x["preparedFor"]) for x in loot] == [("Amulet of Whispers", "Drowned Crypt"), ("Pouch of 30 gp", "Drowned Crypt"), ("Letter from the priest", None)], str([(x["name"], x["preparedFor"]) for x in loot]))
check("players never see loot labels", live(a_id, a)["loot"] == [])

_, other_prep = prep(o, o_id, Name="Not yours", CampaignId=other_camp, Monsters=crypt_monsters)
s, r = act("StartEncounter", dm, dm_id, PreparedEncounterId=other_prep["id"], Monsters=[])
check("can't run another campaign's prepared encounter", r["success"] is False)
s, r = act("StartEncounter", dm, dm_id, PreparedEncounterId=crypt, Monsters=[{"Name": "Giant Rat", "Hp": 7, "ArmorClass": 12, "InitiativeBonus": 2, "Count": 1}])
names = sorted(x["name"] for x in live(dm_id, dm)["encounter"]["combatants"])
check("starting from it adds its monsters, plus any extras", r["success"] and names == ["Drowned Priest", "Giant Rat", "Mira", "Skeleton 1", "Skeleton 2", "Svalbard"], str(names))
check("the log names the encounter", any(ev["text"] == "Combat started: Drowned Crypt. Roll initiative!" for ev in live(dm_id, dm)["events"]))
act("BeginCombat", dm, dm_id)
act("EndCombat", dm, dm_id)
e = call("GET", f"/api/Prep/GetPreparedEncounters/{dm_id}/{camp}", dm)[1]["encounters"][0]
check("it counts how often it's been run", e["timesRun"] == 1)

act("GiveItem", dm, dm_id, ItemId=amulet, CharacterId=sv)
e = call("GET", f"/api/Prep/GetPreparedEncounters/{dm_id}/{camp}", dm)[1]["encounters"][0]
check("handing loot out removes it from the encounter's loot", [l["name"] for l in e["loot"]] == ["Pouch of 30 gp"])

# --- reveal pop-ups ---
for n in live(a_id, a)["notices"]:
    act("MarkNoticesSeen", a, a_id, NoticeIds=[n["id"]])
_, inv = call("GET", f"/api/Inventory/GetCampaignInventory/{dm_id}/{camp}", dm)
section = next(i for i in inv["inventoryItems"] if i["id"] == amulet)["sections"][0]["id"]
call("PATCH", "/api/Inventory/SetSectionRevealed", dm, {"UserId": dm_id, "SectionId": section, "IsRevealed": True, "UpdateTime": 10})
notes = live(a_id, a)["notices"]
check("revealing a section pops up on the holder's phone", [(n["title"], n["body"]) for n in notes] == [("Something new about Amulet of Whispers", "Curse")], str(notes))
check("...and is in the log and recap", any(ev["text"] == "Revealed to Svalbard: Amulet of Whispers (Curse)." for ev in live(dm_id, dm)["events"]))
check("Mira gets no pop-up for Svalbard's item", live(b_id, b)["notices"] == [])
act("MarkNoticesSeen", a, a_id, NoticeIds=[notes[0]["id"]])
call("PATCH", "/api/Inventory/SetSectionRevealed", dm, {"UserId": dm_id, "SectionId": section, "IsRevealed": True, "UpdateTime": 11})
check("re-saving an already revealed section doesn't pop up again", live(a_id, a)["notices"] == [])

# --- give to the whole campaign ---
s, r = call("POST", "/api/Inventory/GiveItemToCampaign", a, {"UserId": a_id, "CampaignId": camp, "ItemId": note})
check("a player can't give to the whole campaign", s == 403)
s, r = call("POST", "/api/Inventory/GiveItemToCampaign", dm, {"UserId": dm_id, "CampaignId": camp, "ItemId": note})
check("DM gives the letter to everyone in the campaign", r["success"])
ai = [i["itemName"] for i in call("GET", f"/api/Inventory/GetPlayerItems/{a_id}/{sv}/{camp}", a)[1]["inventoryItems"]]
bi = [i["itemName"] for i in call("GET", f"/api/Inventory/GetPlayerItems/{b_id}/{mi}/{camp}", b)[1]["inventoryItems"]]
check("both characters hold their own letter", "Letter from the priest" in ai and bi == ["Letter from the priest"])
check("attendees get a pop-up during a live session", any(n["title"] == "You received: Letter from the priest" for n in live(b_id, b)["notices"]))
s, r = call("POST", "/api/Inventory/GiveItemToCampaign", dm, {"UserId": dm_id, "CampaignId": camp, "ItemId": note})
check("the same item can't be handed out twice", r["success"] is False)

_, r = call("POST", "/api/Session/EndSession", dm, {"UserId": dm_id, "SessionId": sid})
print("      recap:\n        " + r["recapBody"].replace("\n", "\n        "))
check("the recap names the fight and the reveal", "Fought the Drowned Crypt encounter for 1 round." in r["recapBody"] and "Revealed to Svalbard: Amulet of Whispers (Curse)." in r["recapBody"])

letter2 = item("Wanted poster", 2)
s, r = call("POST", "/api/Inventory/GiveItemToCampaign", dm, {"UserId": dm_id, "CampaignId": camp, "ItemId": letter2})
check("giving to everyone works between sessions too", r["success"] and "Wanted poster" in [i["itemName"] for i in call("GET", f"/api/Inventory/GetPlayerItems/{b_id}/{mi}/{camp}", b)[1]["inventoryItems"]])

# --- deleting ---
s, r = call("DELETE", f"/api/Prep/DeletePreparedEncounter/{o_id}/{crypt}", o)
check("another DM can't delete it", s == 403)
s, r = call("DELETE", f"/api/Prep/DeletePreparedEncounter/{dm_id}/{crypt}", dm)
check("DM deletes it (it has been run, and still has loot)", r["success"])
loot = [i for i in call("GET", f"/api/Inventory/GetCampaignInventory/{dm_id}/{camp}", dm)[1]["inventoryItems"] if i["itemName"] == "Pouch of 30 gp"]
check("its loot goes back to plain loot", len(loot) == 1 and loot[0]["playerId"] is None)
prep(dm, dm_id, Name="Ambush", Monsters=crypt_monsters, LootItemIds=[gold])
s, r = call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)
check("a campaign with prepared encounters can be deleted", isinstance(r, dict) and r["success"] is True, str(r))

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
