"""End-to-end test of item details, unidentified names, charges, giving and the GM's library (#176 section 2)."""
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


gm_id, gm = user("gm")
a_id, a = user("alice")
b_id, b = user("bob")
o_id, o = user("outsider")

_, c, _ = call("POST", "/api/CampaignNew/CreateCampaign", gm, {"UserId": gm_id, "Name": "Camp" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, code, _ = call("POST", "/api/CampaignNew/GenerateCampaignCode", gm, {"CampaignId": camp})


def character(uid, tok, name):
    _, ch, _ = call("POST", "/api/Player/CreatePlayer", tok, {"Name": name, "UserId": uid, "UpdateTime": now()})
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": ch["playerId"], "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})
    return ch["playerId"]


sv = character(a_id, a, "Svalbard")
mi = character(b_id, b, "Mira")
_, ch, _ = call("POST", "/api/Player/CreatePlayer", o, {"Name": "Lurker", "UserId": o_id, "UpdateTime": now()})
lurker = ch["playerId"]  # not in the campaign

DETAILS = {"ShownName": "Tarnished ring", "NameRevealed": False, "Category": 3, "Rarity": 3, "Attunement": True, "Quantity": 1,
           "MaxCharges": 3, "Charges": 3, "ChargeRecovery": 1, "UseEffect": 0}


def create(name, details=None, **extra):
    body = {"UserId": gm_id, "CampaignId": camp, "ItemName": name, "ItemDescription": "flavour", "ItemDetail": "rules", "UpdateTime": now()}
    if details is not None:
        body["Details"] = details
    body.update(extra)
    s, r, _ = call("POST", "/api/Inventory/CreateInventoryItem", gm, body)
    return r["itemId"] if s == 200 and r["success"] else None


def give(item, char):
    call("PATCH", "/api/Inventory/AddItemToPlayer", gm, {"UserId": gm_id, "ItemId": item, "PlayerId": char, "CampaignId": camp, "UpdateTime": now()})


def gm_item(item):
    _, r, _ = call("GET", f"/api/Inventory/GetCampaignInventory/{gm_id}/{camp}", gm)
    return next((i for i in r["inventoryItems"] if i["id"] == item), None)


def player_items(uid, tok, char):
    _, r, raw = call("GET", f"/api/Inventory/GetPlayerItems/{uid}/{char}/{camp}", tok)
    return r["inventoryItems"], raw


# --- details round-trip ---
ring = create("Ring of Spell Storing", DETAILS)
check("create with details", ring is not None)
g = gm_item(ring)
d = g["details"]
check("the GM gets every detail back", d["shownName"] == "Tarnished ring" and d["nameRevealed"] is False and d["category"] == 3
      and d["rarity"] == 3 and d["attunement"] is True and d["maxCharges"] == 3 and d["charges"] == 3 and d["chargeRecovery"] == 1, json.dumps(d))

old = create("Rope")
check("an old-style create (no details) gets the defaults", gm_item(old)["details"]["quantity"] == 1 and gm_item(old)["details"]["nameRevealed"] is True)

s, r, _ = call("PUT", "/api/Inventory/UpdateInventoryItem", gm, {"UserId": gm_id, "ItemId": ring, "ItemName": "Ring of Spell Storing",
               "ItemDescription": "new flavour", "ItemDetail": "rules", "UpdateTime": now()})
check("an old-style update (no details) keeps the details", r["success"] and gm_item(ring)["details"]["rarity"] == 3 and gm_item(ring)["itemDescription"] == "new flavour")

bad = create("Odd thing", {"Category": 99, "Rarity": -1, "Quantity": 0, "MaxCharges": 2, "Charges": 50, "ChargeRecovery": 7})
d = gm_item(bad)["details"]
check("out-of-range values are cleaned", d["category"] is None and d["rarity"] is None and d["quantity"] == 1 and d["charges"] == 2 and d["chargeRecovery"] == 0, json.dumps(d))

# --- unidentified names ---
give(ring, sv)
items, raw = player_items(a_id, a, sv)
mine = next(i for i in items if i["id"] == ring)
check("the player sees the shown name", mine["itemName"] == "Tarnished ring", mine["itemName"])
check("...with no rarity, and the real name never leaves the server", mine["details"]["rarity"] is None and "Spell Storing" not in raw and mine["details"]["shownName"] is None)
s, r, _ = call("PATCH", "/api/Inventory/SetNameRevealed", a, {"UserId": a_id, "ItemId": ring, "IsRevealed": True, "UpdateTime": now()})
check("a player can't reveal the name", s == 403)
s, r, _ = call("PATCH", "/api/Inventory/SetNameRevealed", gm, {"UserId": gm_id, "ItemId": ring, "IsRevealed": True, "UpdateTime": now()})
items, _ = player_items(a_id, a, sv)
mine = next(i for i in items if i["id"] == ring)
check("after the GM reveals it, the player sees the real name and rarity", r["success"] and mine["itemName"] == "Ring of Spell Storing" and mine["details"]["rarity"] == 3)

# unidentified names in a live session: pop-up and holder list use the shown name
cloak = create("Cloak of Elvenkind", {"ShownName": "Grey cloak", "NameRevealed": False})
_, r = call("POST", "/api/Session/StartSession", gm, {"UserId": gm_id, "CampaignId": camp, "CharacterIds": [sv, mi]})[:2]
sid = r["sessionId"]
call("POST", "/api/Session/GiveItem", gm, {"UserId": gm_id, "SessionId": sid, "ItemId": cloak, "CharacterId": sv})
_, r, raw = call("GET", f"/api/Session/GetLiveSession/{a_id}/{camp}", a)
check("the live pop-up uses the shown name", any(n["title"] == "You received: Grey cloak" for n in r["notices"]) and "Elvenkind" not in raw)
_, r, _ = call("GET", f"/api/Session/GetLiveSession/{gm_id}/{camp}", gm)
held = [i["name"] for x in r["attendees"] if x["name"] == "Svalbard" for i in x["items"]]
check("the GM's live view shows the real name", "Cloak of Elvenkind" in held, str(held))
call("POST", "/api/Session/EndSession", gm, {"UserId": gm_id, "SessionId": sid})

# --- charges ---
use = lambda uid, tok: call("PATCH", "/api/Inventory/UseCharge", tok, {"UserId": uid, "ItemId": ring, "UpdateTime": now()})[1]
r = use(a_id, a)
check("the holder uses a charge", r["success"] and r["charges"] == 2)
r = use(b_id, b)
check("another player can't use it", r["success"] is False)
use(gm_id, gm); use(a_id, a)
r = use(a_id, a)
check("no charges left: refused", r["success"] is False and gm_item(ring)["details"]["charges"] == 0)
r = call("PATCH", "/api/Inventory/RefillCharges", a, {"UserId": a_id, "ItemId": ring, "UpdateTime": now()})[1]
check("a player can't refill", r["success"] is False)
r = call("PATCH", "/api/Inventory/RefillCharges", gm, {"UserId": gm_id, "ItemId": ring, "UpdateTime": now()})[1]
check("the GM refills", r["success"] and r["charges"] == 3)

# --- giving away ---
gift = lambda uid, tok, to: call("PATCH", "/api/Inventory/GiveItemToCharacter", tok, {"UserId": uid, "ItemId": ring, "ToCharacterId": to, "UpdateTime": now()})[0]
check("a player can't give away someone else's item", gift(b_id, b, mi) == 403)
check("...or give to a character outside the campaign", gift(a_id, a, lurker) == 403)
check("the holder gives it to Mira", gift(a_id, a, mi) == 200 and gm_item(ring)["playerId"] == mi)
check("...and it's now in Mira's items", any(i["id"] == ring for i in player_items(b_id, b, mi)[0]))
check("...not Svalbard's", not any(i["id"] == ring for i in player_items(a_id, a, sv)[0]))

# --- library ---
lib_only = call("POST", "/api/Inventory/CreateInventoryItem", gm, {"UserId": gm_id, "CampaignId": None, "ItemName": "Bag of Holding" + RUN,
                "ItemDescription": "", "ItemDetail": "", "UpdateTime": now(), "Details": {"Category": 3, "Rarity": 2},
                "Sections": [{"Title": "Secret", "Body": "Don't put it in another bag", "IsRevealed": True}]})[1]["itemId"]
both = create("Potion of Healing", {"Category": 4, "UseEffect": 1, "UseRoll": "2d4+2"}, SaveToLibrary=True)
s, r, _ = call("GET", f"/api/Inventory/GetLibrary/{gm_id}", gm)
lib = {i["itemName"]: i for i in r["items"]}
check("the library has both items", s == 200 and "Bag of Holding" + RUN in lib and "Potion of Healing" in lib, str(list(lib)))
check("library items don't show in the campaign", gm_item(lib_only) is None and gm_item(lib["Potion of Healing"]["id"]) is None)
check("'Also save to my library' links the campaign item", gm_item(both)["libraryItemId"] == lib["Potion of Healing"]["id"])
check("'Used in' names the campaign", lib["Potion of Healing"]["usedIn"] == ["Camp" + RUN] and lib["Bag of Holding" + RUN]["usedIn"] == [])
check("a library item's sections start hidden", lib["Bag of Holding" + RUN]["sections"][0]["isRevealed"] is False)

add = lambda uid, tok: call("POST", "/api/Inventory/AddLibraryItemToCampaign", tok, {"UserId": uid, "LibraryItemId": lib_only, "CampaignId": camp, "UpdateTime": now()})
s, r, _ = add(o_id, o)
check("someone else can't add it to the campaign", s == 403)
s, r, _ = add(gm_id, gm)
copy = gm_item(r["itemId"])
check("Add to campaign puts a copy in Unassigned", r["success"] and copy is not None and copy["playerId"] is None and copy["details"]["rarity"] == 2 and copy["sections"][0]["isRevealed"] is False)
s, r, _ = call("GET", f"/api/Inventory/GetLibrary/{gm_id}", o)
check("another user can't read the GM's library", s == 400)

# --- magic bonus (#221) ---
sword = create("Flame Tongue", {"ShownName": "Warm longsword", "NameRevealed": False, "Category": 1, "Damage": "1d8 slashing", "MagicBonus": 2})
check("a weapon keeps its magic bonus", gm_item(sword)["details"]["magicBonus"] == 2, json.dumps(gm_item(sword)["details"]))
check("an item without one gets 0", gm_item(old)["details"]["magicBonus"] == 0)
check("a bonus over +3 is cut to +3", gm_item(create("Too good", {"MagicBonus": 9}))["details"]["magicBonus"] == 3)
s, r, _ = call("PUT", "/api/Inventory/UpdateInventoryItem", gm, {"UserId": gm_id, "ItemId": sword, "ItemName": "Flame Tongue", "ItemDescription": "",
               "ItemDetail": "", "UpdateTime": now(), "Details": {"ShownName": "Warm longsword", "NameRevealed": False, "Category": 0,
               "Damage": "1d8 slashing", "MagicBonus": 1}})
check("an update changes the bonus", r["success"] and gm_item(sword)["details"]["magicBonus"] == 1)
give(sword, sv)
mine = next(i for i in player_items(a_id, a, sv)[0] if i["id"] == sword)
check("a player doesn't see the bonus while the item is unidentified", mine["details"]["magicBonus"] == 0)
call("PATCH", "/api/Inventory/SetNameRevealed", gm, {"UserId": gm_id, "ItemId": sword, "IsRevealed": True, "UpdateTime": now()})
mine = next(i for i in player_items(a_id, a, sv)[0] if i["id"] == sword)
check("...and does once the GM reveals it", mine["details"]["magicBonus"] == 1)
lib_sword = call("POST", "/api/Inventory/CreateInventoryItem", gm, {"UserId": gm_id, "CampaignId": None, "ItemName": "Dagger +3" + RUN,
                 "ItemDescription": "", "ItemDetail": "", "UpdateTime": now(), "Details": {"Category": 1, "MagicBonus": 3}})[1]["itemId"]
r = call("POST", "/api/Inventory/AddLibraryItemToCampaign", gm, {"UserId": gm_id, "LibraryItemId": lib_sword, "CampaignId": camp, "UpdateTime": now()})[1]
check("a library weapon's bonus comes with it into a campaign", gm_item(r["itemId"])["details"]["magicBonus"] == 3)

print(f"\n{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
