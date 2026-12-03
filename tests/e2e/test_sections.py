"""End-to-end test of revealable item sections against a running DndServer."""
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
            return r.status, (json.loads(raw) if raw else None), raw
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        try:
            return e.code, json.loads(raw), raw
        except Exception:
            return e.code, raw, raw


def user(name):
    u = f"{name}{RUN}"
    call("POST", "/api/Auth/Register", body={"username": u, "firstName": name, "password": "pw", "confirmPassword": "pw", "email": u + "@example.test"})
    _, tok, _ = call("POST", "/api/Auth/Login", body={"UserName": u, "Password": "pw"})
    return tok["user"], tok["token"]


results = []
def check(label, cond, extra=""):
    results.append(bool(cond))
    print(f"{'PASS' if cond else 'FAIL'}  {label}{('   ' + extra) if extra else ''}")


dm_id, dm = user("dm")
pl_id, pl = user("player")

_, c, _ = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Camp" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, code, _ = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
_, ch, _ = call("POST", "/api/Player/CreatePlayer", pl, {"Name": "Svalbard", "UserId": pl_id, "UpdateTime": now()})
char = ch["playerId"]
call("PATCH", "/api/Player/AddPlayerToCampaign", pl, {"UserId": pl_id, "CharacterId": char, "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})

# Old-style create (what the current app sends) still works
s, old, _ = call("POST", "/api/Inventory/CreateInventoryItem", dm, {"UserId": dm_id, "CampaignId": camp, "ItemName": "Rope", "ItemDescription": "50ft", "ItemDetail": "", "UpdateTime": now()})
check("old-style create (no type/sections) still works", s == 200 and old["success"])

# New create: an amulet with one visible section and one secret one
s, made, _ = call("POST", "/api/Inventory/CreateInventoryItem", dm, {
    "UserId": dm_id, "CampaignId": camp, "ItemName": "Amulet of Whispers", "ItemDescription": "A tarnished silver amulet",
    "ItemDetail": "", "ItemType": 1, "UpdateTime": now(),
    "Sections": [{"Title": "Effect", "Body": "+1 to Wisdom saves", "IsRevealed": True},
                 {"Title": "Curse", "Body": "SECRET-CURSE-TEXT: you cannot remove it", "IsRevealed": False}]})
item = made["itemId"]
check("create item with type and sections", s == 200 and made["success"])
call("PATCH", "/api/Inventory/AddItemToPlayer", dm, {"UserId": dm_id, "ItemId": item, "PlayerId": char, "CampaignId": camp, "UpdateTime": now()})


def gm_item():
    _, r, _ = call("GET", f"/api/Inventory/GetCampaignInventory/{dm_id}/{camp}", dm)
    return next(i for i in r["inventoryItems"] if i["id"] == item)


def player_item():
    _, r, raw = call("GET", f"/api/Inventory/GetPlayerItems/{pl_id}/{char}/{camp}", pl)
    return next(i for i in r["inventoryItems"] if i["id"] == item), raw


g = gm_item()
check("DM sees both sections, hidden one flagged", [x["isRevealed"] for x in g["sections"]] == [True, False] and g["hiddenSectionCount"] == 0)
check("item type returned", g["itemType"] == 1)

p, raw = player_item()
check("player sees only the revealed section", [x["title"] for x in p["sections"]] == ["Effect"])
check("player gets no hint that hidden sections exist (count is 0)", p["hiddenSectionCount"] == 0)
check("secret text is not anywhere in the player's response", "SECRET-CURSE-TEXT" not in raw)

curse = next(x for x in g["sections"] if x["title"] == "Curse")
before = p["updateTime"]

# Player can't reveal it themselves
_, r, _ = call("PATCH", "/api/Inventory/SetSectionRevealed", pl, {"UserId": pl_id, "SectionId": curse["id"], "IsRevealed": True, "UpdateTime": now()})
check("player cannot reveal a section", r["success"] is False)
_, r, _ = call("POST", "/api/Inventory/AddItemSection", pl, {"UserId": pl_id, "ItemId": item, "Title": "x", "Body": "y", "UpdateTime": now()})
check("player cannot add a section", r["success"] is False)
_, r, _ = call("PATCH", "/api/Inventory/SetSectionRevealed", pl, {"UserId": dm_id, "SectionId": curse["id"], "IsRevealed": True, "UpdateTime": now()})
check("player cannot reveal by sending the DM's userId", r == "Invalid user" or (isinstance(r, dict) and r.get("success") is False))
p, _ = player_item()
check("...and it is still hidden", [x["title"] for x in p["sections"]] == ["Effect"])

# DM reveals the curse
_, r, _ = call("PATCH", "/api/Inventory/SetSectionRevealed", dm, {"UserId": dm_id, "SectionId": curse["id"], "IsRevealed": True, "UpdateTime": now()})
check("DM reveals the curse", r["success"])
p, raw = player_item()
check("player now sees the curse", "SECRET-CURSE-TEXT" in raw and p["hiddenSectionCount"] == 0)
check("item updateTime moved so the app re-syncs it", p["updateTime"] != before, f"{before} -> {p['updateTime']}")

# DM adds, edits and deletes a section
_, r, _ = call("POST", "/api/Inventory/AddItemSection", dm, {"UserId": dm_id, "ItemId": item, "Title": "True name", "Body": "Mirethal", "UpdateTime": now()})
new_id = r["sectionId"]
check("DM adds a hidden section", r["success"] and new_id > 0)
g = gm_item()
check("new section goes to the end", [x["title"] for x in g["sections"]] == ["Effect", "Curse", "True name"])
p, _ = player_item()
check("player doesn't see the new hidden section, or any hint of it", [x["title"] for x in p["sections"]] == ["Effect", "Curse"] and p["hiddenSectionCount"] == 0)
_, r, _ = call("PUT", "/api/Inventory/UpdateItemSection", dm, {"UserId": dm_id, "SectionId": new_id, "Title": "True name", "Body": "Mirethal the Bound", "UpdateTime": now()})
check("DM edits a section", r["success"] and gm_item()["sections"][2]["body"] == "Mirethal the Bound")
_, r, _ = call("PATCH", "/api/Inventory/SetSectionRevealed", dm, {"UserId": dm_id, "SectionId": curse["id"], "IsRevealed": False, "UpdateTime": now()})
check("DM can hide a section again", r["success"] and [x["title"] for x in player_item()[0]["sections"]] == ["Effect"] and player_item()[0]["hiddenSectionCount"] == 0)
_, r, _ = call("DELETE", f"/api/Inventory/DeleteItemSection/{dm_id}/{new_id}/{now()}", dm)
check("DM deletes a section", r["success"] and len(gm_item()["sections"]) == 2)
_, r, _ = call("DELETE", f"/api/Inventory/DeleteItemSection/{pl_id}/{curse['id']}/{now()}", pl)
check("player cannot delete a section", r["success"] is False and len(gm_item()["sections"]) == 2)

# DM viewing the player's items through GetPlayerItems still sees everything
_, r, _ = call("GET", f"/api/Inventory/GetPlayerItems/{dm_id}/{char}/{camp}", dm)
gi = next(i for i in r["inventoryItems"] if i["id"] == item)
check("DM via GetPlayerItems sees hidden sections too", len(gi["sections"]) == 2 and gi["hiddenSectionCount"] == 0)

# Updating an item without ItemType keeps its type
call("PUT", "/api/Inventory/UpdateInventoryItem", dm, {"UserId": dm_id, "ItemId": item, "ItemName": "Amulet of Whispers", "ItemDescription": "Tarnished", "ItemDetail": "", "UpdateTime": now()})
check("update without ItemType keeps the type", gm_item()["itemType"] == 1)

# Deleting an item with sections works
_, r, _ = call("DELETE", f"/api/Inventory/DeleteInventoryItem/{dm_id}/{item}", dm)
check("delete item that has sections", r["success"])

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
