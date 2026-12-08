"""End-to-end test of starting equipment from the character creator (#228): when a wizard-made character first joins
a campaign, the items of its class and background packages are made, held by the character and owned by the GM.
Only once: rejoining or moving campaign makes nothing, and nobody else can trigger it."""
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
other_id, other = user("other")


def campaign(name):
    _, c = call("POST", "/api/CampaignNew/CreateCampaign", gm, {"UserId": gm_id, "Name": name + RUN, "UpdateTime": now()})
    _, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", gm, {"CampaignId": c["campaignId"]})
    return c["campaignId"], code["campaignRoomCode"]


def create(name, room_code=None, **over):
    build = {"rulesVersion": VERSION, "classKey": "fighter", "backgroundKey": "soldier", "speciesKey": "human",
             "classSkills": ["athletics", "perception"], "classEquipment": "A", "backgroundTool": "dice-set",
             "backgroundEquipment": "A", "abilityMethod": "standard",
             "baseScores": {"str": 15, "dex": 13, "con": 14, "int": 8, "wis": 12, "cha": 10},
             "abilityBoosts": {"str": 2, "con": 1}, "languages": ["dwarvish", "orc"], "alignment": "neutral-good"}
    build.update(over)
    sheet = {"className": "Fighter", "race": "Human", "level": 1, "maxHp": 12, "currentHp": 12, "armorClass": 16, "speed": 30,
             "strength": 17, "dexterity": 13, "constitution": 15, "intelligence": 8, "wisdom": 12, "charisma": 10, "gold": 18,
             "notes": "Equipment: as chosen"}
    req = {"userId": pl_id, "updateTime": now(), "name": name, "sheet": sheet, "build": build}
    if room_code:
        req["roomCode"] = room_code
    s, r = call("POST", "/api/Player/CreateCharacterFromBuild", pl, req)
    assert s == 200 and r["success"], r
    return r["playerId"], r


def join(uid, tok, char, code):
    return call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": char, "RoomCode": code, "UpdateTime": now()})


def items(char, camp):
    s, r = call("GET", f"/api/Inventory/GetPlayerItems/{pl_id}/{char}/{camp}", pl)
    return r["inventoryItems"] if s == 200 and isinstance(r, dict) else []


def by_name(lst):
    return {i["itemName"]: i for i in lst}


camp, code = campaign("Keep")
camp2, code2 = campaign("Road")

# ---- Join later ----------------------------------------------------------------------------------------------
tarn, _ = create("Tarn")
s, r = join(pl_id, pl, tarn, code)
check("a wizard-made character joins a campaign", s == 200 and r["success"] and r["campaignId"] == camp, msg(r))
got = items(tarn, camp)
names = by_name(got)
expected = {"Chain Mail", "Greatsword", "Flail", "Javelin", "Dungeoneer's Pack",
            "Spear", "Shortbow", "Arrows", "Dice", "Healer's Kit", "Quiver", "Traveler's Clothes"}
check("joining makes the Fighter A and Soldier A items, held by the character", set(names) == expected and len(got) == 12,
      str(sorted(names)))
d = lambda n: names.get(n, {}).get("details", {})
check("weapons get category, damage and properties", d("Greatsword").get("category") == 1 and d("Greatsword").get("damage") == "2d6 slashing"
      and "Heavy" in (d("Greatsword").get("properties") or "") and "Two-Handed" in (d("Greatsword").get("properties") or ""),
      json.dumps(d("Greatsword")))
check("ranged weapons are marked as using ammunition", "Ammunition" in (d("Shortbow").get("properties") or ""))
check("armour gets its category and AC", d("Chain Mail").get("category") == 2 and d("Chain Mail").get("armorClass") == 16)
check("quantities come from the package (8 javelins, 20 arrows)", d("Javelin").get("quantity") == 8 and d("Arrows").get("quantity") == 20)
check("the gaming set the player chose is made (Dice)", d("Dice").get("category") == 5)
check("packs list their contents", "Contains:" in (names.get("Dungeoneer's Pack", {}).get("itemDetail") or ""))
check("each item has the SRD summary line as its description", "AC 16" in names.get("Chain Mail", {}).get("itemDescription", ""))
_, inv = call("GET", f"/api/Inventory/GetCampaignInventory/{gm_id}/{camp}", gm)
held = [i for i in inv["inventoryItems"] if i.get("playerId") == tarn]
check("the GM sees them as the character's items in their campaign", len(held) == 12)

s, r = join(pl_id, pl, tarn, code)
check("joining the same campaign again makes nothing more", s == 200 and len(items(tarn, camp)) == 12, msg(r))
s, r = join(pl_id, pl, tarn, code2)
check("moving to another campaign makes nothing there", s == 200 and r["campaignId"] == camp2 and items(tarn, camp2) == [], msg(r))

# ---- Someone else ----------------------------------------------------------------------------------------------
camp3, code3 = campaign("Other")
wren, _ = create("Wren")
join(other_id, other, wren, code3)
_, inv3 = call("GET", f"/api/Inventory/GetCampaignInventory/{gm_id}/{camp3}", gm)
check("another user can't join someone's character or make its items", inv3["inventoryItems"] == [])
s, r = join(pl_id, pl, wren, code3)
check("the owner then joins and gets them", len(items(wren, camp3)) == 12, msg(r))

# ---- At creation, with a code -----------------------------------------------------------------------------------
_, r = create("Lyra", room_code=code, classKey="bard", backgroundKey="acolyte", classTools=["lute", "flute", "drum"],
              backgroundTool="", classSkills=["performance", "persuasion", "history"])
lyra = r["playerId"]
check("a character created with a campaign code joins it", r["joinedCampaign"] and r["campaignId"] == camp, msg(r))
names = by_name(items(lyra, camp))
check("its items are made at creation (Bard A, Acolyte A)",
      {"Leather Armor", "Dagger", "Lute", "Entertainer's Pack", "Calligrapher's Supplies", "Book (prayers)", "Holy Symbol",
       "Parchment", "Robe"} == set(names), str(sorted(names)))
check("the instrument is the first one the Bard chose", "Lute" in names and "Flute" not in names)
check("a Holy Symbol is a plain item with a description", names.get("Holy Symbol", {}).get("details", {}).get("category") == 5
      and "amulet" in names.get("Holy Symbol", {}).get("itemDescription", ""))
check("parchment comes as 10 sheets", names.get("Parchment", {}).get("details", {}).get("quantity") == 10)

# ---- Nothing to make -------------------------------------------------------------------------------------------
gold, _ = create("Goldie", classEquipment="C", backgroundEquipment="B")
join(pl_id, pl, gold, code)
check("gold-only packages make no items", items(gold, camp) == [])
_, quick = call("POST", "/api/Player/CreatePlayer", pl, {"Name": "Quick", "UserId": pl_id, "UpdateTime": now()})
s, r = join(pl_id, pl, quick["playerId"], code)
check("a name-only character (no build) joins and gets nothing", s == 200 and r["success"] and items(quick["playerId"], camp) == [], msg(r))

# ---- Removing and rejoining -------------------------------------------------------------------------------------
call("POST", "/api/CampaignNew/RemovePlayer", gm, {"CampaignId": camp, "CharacterId": lyra, "UpdateTime": now()})
join(pl_id, pl, lyra, code2)
check("after being removed, joining another campaign makes nothing new", items(lyra, camp2) == [])

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
