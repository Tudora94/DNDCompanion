"""End-to-end test of character sheets against a running DndServer."""
import os
import json, sys, time, random, urllib.request, urllib.error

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
    call("POST", "/api/Auth/Register", body={"username": u, "firstName": name, "password": "pw", "confirmPassword": "pw", "email": u + "@example.test"})
    _, tok = call("POST", "/api/Auth/Login", body={"UserName": u, "Password": "pw"})
    return tok["user"], tok["token"]


results = []
def check(label, cond, extra=""):
    results.append(bool(cond))
    print(f"{'PASS' if cond else 'FAIL'}  {label}{('   ' + extra) if extra else ''}")


dm_id, dm = user("dm")
pl_id, pl = user("player")
other_dm_id, other_dm = user("otherdm")

_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Camp" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
_, ch = call("POST", "/api/Player/CreatePlayer", pl, {"Name": "Svalbard", "UserId": pl_id, "UpdateTime": now()})
char = ch["playerId"]
_, c2 = call("POST", "/api/CampaignNew/CreateCampaign", other_dm, {"UserId": other_dm_id, "Name": "Other" + RUN, "UpdateTime": now()})


def sheet(**over):
    base = {"UserId": pl_id, "CharacterId": char, "UpdateTime": now(), "ClassName": "Bard", "Race": "Half Elf", "Level": 3,
            "MaxHp": 20, "CurrentHp": 20, "TempHp": 0, "ArmorClass": 14, "Speed": 30, "Strength": 8, "Dexterity": 14,
            "Constitution": 12, "Intelligence": 10, "Wisdom": 13, "Charisma": 17, "Gold": 42, "Conditions": [], "Notes": "Owes Bob 5gp"}
    base.update(over)
    return base


# Before anything is saved
s, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
check("new character returns a default sheet", s == 200 and r["success"] and r["sheet"]["exists"] is False and r["sheet"]["level"] == 1)

s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet())
check("player saves their sheet", s == 200 and r["success"], r.get("message", "") if isinstance(r, dict) else r)
s, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
sh = r["sheet"]
check("saved values come back", sh["exists"] and sh["className"] == "Bard" and sh["charisma"] == 17 and sh["gold"] == 42 and sh["notes"] == "Owes Bob 5gp")

s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(CurrentHp=7, Conditions=["Poisoned", "Prone", "Poisoned"]))
_, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
check("update replaces values; duplicate conditions removed", r["sheet"]["currentHp"] == 7 and r["sheet"]["conditions"] == ["Poisoned", "Prone"])

# #185: Hit Dice, other coins, proficiencies, and the class's Hit Die
check("sheet returns a Hit Die (8 when the class isn't known)", sh["hitDie"] == 8 and sh["hitDiceSpent"] == 0 and sh["proficiencies"] is None)
s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(CurrentHp=7, HitDiceSpent=2, Copper=34, Silver=120, Electrum=1, Platinum=2,
                                                                Proficiencies=["save:dex", "save:cha", "skill:performance", "expertise:persuasion"]))
check("saves Hit Dice spent, coins and proficiencies", s == 200 and r["success"], str(r))
_, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
sh = r["sheet"]
check("they come back", sh["hitDiceSpent"] == 2 and sh["copper"] == 34 and sh["silver"] == 120 and sh["electrum"] == 1 and sh["platinum"] == 2
      and sh["proficiencies"] == ["save:dex", "save:cha", "skill:performance", "expertise:persuasion"])
call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(CurrentHp=7))
_, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
sh = r["sheet"]
check("an older app that doesn't send them keeps them", sh["hitDiceSpent"] == 2 and sh["silver"] == 120 and len(sh["proficiencies"]) == 4)
call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(CurrentHp=7, Proficiencies=[]))
_, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
check("an empty list clears the hand-set proficiencies", r["sheet"]["proficiencies"] == [])
call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(CurrentHp=7, ClassName="Wizard"))
_, r = call("GET", f"/api/Player/GetCharacterSheet/{pl_id}/{char}", pl)
check("a class named like an SRD class gets its Hit Die", r["sheet"]["hitDie"] == 6, str(r["sheet"]["hitDie"]))
call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(CurrentHp=7, Conditions=["Poisoned", "Prone"]))  # as the checks below expect

# Validation
for label, over in [("level 21", {"Level": 21}), ("level 0", {"Level": 0}), ("strength 31", {"Strength": 31}),
                    ("negative HP", {"CurrentHp": -1}), ("negative gold", {"Gold": -5}), ("comma in condition", {"Conditions": ["a,b"]}),
                    ("more Hit Dice spent than the level", {"HitDiceSpent": 4}), ("negative silver", {"Silver": -1}),
                    ("an unknown proficiency", {"Proficiencies": ["skill:Arcana; DROP"]})]:
    s, r = call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(**over))
    check(f"rejects {label}", s == 400, r.get("message", "") if isinstance(r, dict) else r)

# DM access: not in campaign yet -> DM can't see it
s, _ = call("GET", f"/api/Player/GetCharacterSheet/{dm_id}/{char}", dm)
check("DM can't read a sheet before the character joins their campaign", s == 403)

call("PATCH", "/api/Player/AddPlayerToCampaign", pl, {"UserId": pl_id, "CharacterId": char, "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})
s, r = call("GET", f"/api/Player/GetCharacterSheet/{dm_id}/{char}", dm)
check("DM reads the sheet once the character has joined", s == 200 and r["sheet"]["currentHp"] == 7)
s, r = call("PUT", "/api/Player/UpdateCharacterSheet", dm, sheet(UserId=dm_id, CurrentHp=1))
check("DM can't edit a player's sheet", s == 403)
s, _ = call("GET", f"/api/Player/GetCharacterSheet/{other_dm_id}/{char}", other_dm)
check("another DM can't read it", s == 403)
s, _ = call("PUT", "/api/Player/UpdateCharacterSheet", other_dm, sheet(UserId=other_dm_id))
check("another user can't edit it", s == 403)
s, _ = call("PUT", "/api/Player/UpdateCharacterSheet", other_dm, sheet(UserId=pl_id))
check("can't edit by sending the owner's userId", s == 400)

# Party summary on the DM's campaign player list
s, players = call("GET", f"/api/CampaignNew/GetPlayers/{camp}", dm)
p = next(x for x in players if x["id"] == char)
check("campaign player list includes the sheet summary",
      p["hasSheet"] and p["level"] == 3 and p["className"] == "Bard" and p["currentHp"] == 7 and p["maxHp"] == 20 and p["armorClass"] == 14 and p["conditions"] == ["Poisoned", "Prone"])
before = p["updateTime"]
call("PUT", "/api/Player/UpdateCharacterSheet", pl, sheet(CurrentHp=12))
_, players = call("GET", f"/api/CampaignNew/GetPlayers/{camp}", dm)
p = next(x for x in players if x["id"] == char)
check("saving the sheet moves the character's updateTime so the DM's list re-syncs", p["updateTime"] != before and p["currentHp"] == 12)

# Characters without a sheet still list
_, ch2 = call("POST", "/api/Player/CreatePlayer", pl, {"Name": "Second", "UserId": pl_id, "UpdateTime": now()})
call("PATCH", "/api/Player/AddPlayerToCampaign", pl, {"UserId": pl_id, "CharacterId": ch2["playerId"], "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})
_, players = call("GET", f"/api/CampaignNew/GetPlayers/{camp}", dm)
p2 = next((x for x in players if x["id"] == ch2["playerId"]), None)
check("character with no sheet still appears, hasSheet false", p2 is not None and p2["hasSheet"] is False)

# Deleting: another user can't strip items or delete; owner can delete a character that has a sheet
_, item = call("POST", "/api/Inventory/CreateInventoryItem", dm, {"UserId": dm_id, "CampaignId": camp, "ItemName": "Lute", "UpdateTime": now()})
call("PATCH", "/api/Inventory/AddItemToPlayer", dm, {"UserId": dm_id, "ItemId": item["itemId"], "PlayerId": char, "CampaignId": camp, "UpdateTime": now()})
call("DELETE", f"/api/Player/DeleteCharacter/userId/{other_dm_id}/characterId/{char}/updateTime/{now()}", other_dm)
_, items = call("GET", f"/api/Inventory/GetPlayerItems/{pl_id}/{char}/{camp}", pl)
check("another user's delete attempt doesn't strip the character's items", [i["itemName"] for i in items["inventoryItems"]] == ["Lute"])
s, r = call("DELETE", f"/api/Player/DeleteCharacter/userId/{pl_id}/characterId/{char}/updateTime/{now()}", pl)
_, mine = call("GET", f"/api/Player/GetPlayers/{pl_id}", pl)
check("owner deletes a character that has a sheet", char not in [x["id"] for x in mine["players"]])

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
