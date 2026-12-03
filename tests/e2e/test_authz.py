"""End-to-end authorization check against a running DndServer.

Users: dm (owns campaign), player (has a character in it), outsider (no relation).
Prints one line per check: expected allow/deny vs actual HTTP status.
"""
import os
import json, sys, time, urllib.request, urllib.error, random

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
            txt = r.read().decode()
            return r.status, (json.loads(txt) if txt else None)
    except urllib.error.HTTPError as e:
        txt = e.read().decode()
        try:
            return e.code, json.loads(txt)
        except Exception:
            return e.code, txt


def now():
    return int(time.time() * 1000) + random.randint(0, 999)


def user(name):
    u = f"{name}{RUN}"
    call("POST", "/api/Auth/Register", body={"username": u, "firstName": name, "password": "pw", "confirmPassword": "pw", "email": u + "@example.test"})
    _, tok = call("POST", "/api/Auth/Login", body={"UserName": u, "Password": "pw"})
    return tok["user"], tok["token"]


dm_id, dm = user("dm")
pl_id, pl = user("player")
out_id, out = user("outsider")

_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Camp" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
code = code["campaignRoomCode"] if isinstance(code, dict) else None

_, ch = call("POST", "/api/Player/CreatePlayer", pl, {"Name": "Svalbard", "UserId": pl_id, "UpdateTime": now()})
pl_char = ch["playerId"]
_, och = call("POST", "/api/Player/CreatePlayer", out, {"Name": "Lurker", "UserId": out_id, "UpdateTime": now()})
out_char = och["playerId"]
if code:
    call("PATCH", "/api/Player/AddPlayerToCampaign", pl, {"UserId": pl_id, "CharacterId": pl_char, "RoomCode": code, "UpdateTime": now()})

attrs = lambda: {"CampaignID": camp, "CampaignName": "Camp" + RUN, "Sources": {}, "AdvancementType": True}

results = []
def check(label, expect_allow, status):
    ok = (200 <= status < 300) == expect_allow
    results.append(ok)
    print(f"{'PASS' if ok else 'FAIL'}  {label:<58} expect {'allow' if expect_allow else 'deny ':<5}  got {status}")

for who, tok, uid, member, owner in [("outsider", out, out_id, False, False), ("player", pl, pl_id, True, False)]:
    check(f"{who}: GetCampaign", member, call("GET", f"/api/CampaignNew/GetCampaign/{camp}", tok)[0])
    check(f"{who}: GetPlayers (campaign)", member, call("GET", f"/api/CampaignNew/GetPlayers/{camp}", tok)[0])
    check(f"{who}: SetCampaignAttributes", owner, call("POST", "/api/CampaignNew/SetCampaignAttributes", tok, attrs())[0])
    check(f"{who}: GenerateCampaignCode", owner, call("POST", "/api/CampaignNew/GenerateCampaignCode", tok, {"CampaignId": camp})[0])
    check(f"{who}: CreateInventoryItem in DM's campaign", owner, call("POST", "/api/Inventory/CreateInventoryItem", tok, {"UserId": uid, "CampaignId": camp, "ItemName": "Fake", "UpdateTime": now()})[0])
    check(f"{who}: GetPlayerItems for player's character", who == "player", call("GET", f"/api/Inventory/GetPlayerItems/{uid}/{pl_char}/{camp}", tok)[0])
    check(f"{who}: DeleteCampaign", owner, call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{uid}/campaignId/{camp}", tok)[0])

# DM side
check("dm: GetCampaign", True, call("GET", f"/api/CampaignNew/GetCampaign/{camp}", dm)[0])
s, players = call("GET", f"/api/CampaignNew/GetPlayers/{camp}", dm)
check("dm: GetPlayers (campaign)", True, s)
check("dm: SetCampaignAttributes", True, call("POST", "/api/CampaignNew/SetCampaignAttributes", dm, attrs())[0])
check("dm: GenerateCampaignCode", True, call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})[0])
s, item = call("POST", "/api/Inventory/CreateInventoryItem", dm, {"UserId": dm_id, "CampaignId": camp, "ItemName": "Sword", "UpdateTime": now()})
check("dm: CreateInventoryItem", True, s)
item_id = item.get("itemId") if isinstance(item, dict) else 0
check("dm: AddItemToPlayer -> character not in campaign", False, call("PATCH", "/api/Inventory/AddItemToPlayer", dm, {"UserId": dm_id, "ItemId": item_id, "PlayerId": out_char, "CampaignId": camp, "UpdateTime": now()})[0])
check("dm: AddItemToPlayer -> player's character", True, call("PATCH", "/api/Inventory/AddItemToPlayer", dm, {"UserId": dm_id, "ItemId": item_id, "PlayerId": pl_char, "CampaignId": camp, "UpdateTime": now()})[0])
s, items = call("GET", f"/api/Inventory/GetPlayerItems/{dm_id}/{pl_char}/{camp}", dm)
check("dm: GetPlayerItems for player's character", True, s)
s, items = call("GET", f"/api/Inventory/GetPlayerItems/{pl_id}/{pl_char}/{camp}", pl)
print(f"      player sees items: {[i['itemName'] for i in (items or {}).get('inventoryItems') or []]}")
print(f"      dm sees players:  {[p.get('charachterName') for p in players] if isinstance(players, list) else players}")
check("dm: DeleteCampaign", True, call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)[0])

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
