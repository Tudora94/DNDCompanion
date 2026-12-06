"""End-to-end test of live sessions against a running DndServer."""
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
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Camp" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
chars = {}
for uid, tok, nm, mx in [(a_id, a, "Svalbard", 20), (b_id, b, "Mira", 21)]:
    _, ch = call("POST", "/api/Player/CreatePlayer", tok, {"Name": nm, "UserId": uid, "UpdateTime": now()})
    chars[nm] = ch["playerId"]
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": ch["playerId"], "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})
    call("PUT", "/api/Player/UpdateCharacterSheet", tok, {"UserId": uid, "CharacterId": ch["playerId"], "UpdateTime": now(), "ClassName": "Bard", "Race": "", "Level": 3,
         "MaxHp": mx, "CurrentHp": mx, "TempHp": 0, "ArmorClass": 14, "Speed": 30, "Strength": 10, "Dexterity": 10, "Constitution": 10,
         "Intelligence": 10, "Wisdom": 10, "Charisma": 10, "Gold": 0, "Conditions": [], "Notes": ""})
_, ch = call("POST", "/api/Player/CreatePlayer", out, {"Name": "Lurker", "UserId": out_id, "UpdateTime": now()})
lurker = ch["playerId"]
sv, mi = chars["Svalbard"], chars["Mira"]

items = {}
for nm, typ, secret in [("Amulet of Whispers", 1, True), ("Potion of Healing", 0, False), ("Map of the lower crypt", 2, False)]:
    body = {"UserId": dm_id, "CampaignId": camp, "ItemName": nm, "ItemDescription": "", "ItemDetail": "", "ItemType": typ, "UpdateTime": now()}
    if secret:
        body["Sections"] = [{"Title": "Curse", "Body": "SECRET-CURSE", "IsRevealed": False}]
    _, r = call("POST", "/api/Inventory/CreateInventoryItem", dm, body)
    items[nm] = r["itemId"]

live = lambda uid, tok: call("GET", f"/api/Session/GetLiveSession/{uid}/{camp}", tok)
act = lambda path, tok, body: call("POST", "/api/Session/" + path, tok, body)

# --- before a session ---
s, r = live(a_id, a)
check("no live session yet", s == 200 and r["session"] is None)
s, r = act("StartSession", a, {"UserId": a_id, "CampaignId": camp, "CharacterIds": [sv]})
check("a player can't start a session", s == 403)
s, r = act("StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv, mi, lurker]})
sid = r["sessionId"]
check("DM starts a session", s == 200 and r["success"] and sid > 0)
s, r = act("StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv]})
check("can't start a second live session", r["success"] is False, r["message"])

s, r = live(dm_id, dm)
check("session is numbered and lists only characters in the campaign", r["session"]["sessionNumber"] == 1 and sorted(x["name"] for x in r["attendees"]) == ["Mira", "Svalbard"])
check("DM gets the log and the loot", r["isDm"] and len(r["events"]) == 1 and sorted(x["name"] for x in r["loot"]) == ["Amulet of Whispers", "Map of the lower crypt", "Potion of Healing"])
check("DM sees the amulet has a secret section", next(x for x in r["loot"] if x["name"] == "Amulet of Whispers")["sectionCount"] == 1)
s, r = live(a_id, a)
check("players get no log or loot", not r["isDm"] and r["events"] == [] and r["loot"] == [])
s, _ = live(out_id, out)
check("outsider can't see the session", s == 403)

# --- HP ---
hp = lambda tok, uid, ch, d: act("AdjustHp", tok, {"UserId": uid, "SessionId": sid, "CharacterId": ch, "Delta": d})
hp_lines = lambda: [e["text"] for e in live(dm_id, dm)[1]["events"] if e["kind"] == 1]
for d in [-5, -5, -1, -1, -1]:
    hp(dm, dm_id, mi, d)
check("quick DM taps merge into one hit", hp_lines() == ["Mira took 13 damage → 8/21"], str(hp_lines()))
hp(dm, dm_id, mi, -1); hp(dm, dm_id, mi, 1)
check("overshoot and correct stays one line", hp_lines() == ["Mira took 13 damage → 8/21"], str(hp_lines()))
s, r = hp(a, a_id, mi, -1)
check("a player can't change someone else's HP", s == 403)
hp(a, a_id, sv, -2)
check("player's own change is logged separately and marked", hp_lines()[0] == "Svalbard took 2 damage (on their phone) → 18/20", str(hp_lines()[:2]))
time.sleep(3.2)
hp(dm, dm_id, mi, -5)
check("a new hit after a pause is a new line", hp_lines()[0] == "Mira took 5 damage → 3/21", str(hp_lines()[:2]))
# knockout then quick correction
time.sleep(3.2)
hp(dm, dm_id, mi, -5)
ev = [e["text"] for e in live(dm_id, dm)[1]["events"]]
check("dropping to 0 adds a line", ev[0] == "Mira dropped to 0 HP." and ev[1] == "Mira took 5 damage → 0/21", str(ev[:2]))
hp(dm, dm_id, mi, 1)
ev = [e["text"] for e in live(dm_id, dm)[1]["events"]]
check("a quick +1 after a knockout joins the hit and removes the 0 HP line", ev[0] == "Mira took 4 damage → 1/21" and "Mira dropped to 0 HP." not in ev[:2], str(ev[:2]))

# simultaneous taps from DM and player don't lose updates: three rounds of 10, healed back in between. They used to
# deadlock now and then and lose a tap (#199).
time.sleep(3.2)
lost = []
for rnd in range(3):
    before = next(x for x in live(dm_id, dm)[1]["attendees"] if x["name"] == "Svalbard")["currentHp"]
    taps = []  # (status, response) of each tap, so a lost one shows why
    tap = lambda tok, uid: taps.append(hp(tok, uid, sv, -1))
    ts = [threading.Thread(target=tap, args=(dm, dm_id)) for _ in range(5)] + [threading.Thread(target=tap, args=(a, a_id)) for _ in range(5)]
    [t.start() for t in ts]; [t.join() for t in ts]
    after = next(x for x in live(dm_id, dm)[1]["attendees"] if x["name"] == "Svalbard")["currentHp"]
    refused = [(st, r) for st, r in taps if st != 200 or not (isinstance(r, dict) and r.get("success"))]
    if before - after != 10: lost.append(f"round {rnd + 1}: {before} -> {after}; refused taps: {refused}")
    if rnd < 2: hp(dm, dm_id, sv, 10); time.sleep(3.2)
check("10 simultaneous taps from DM and player all count (3 rounds)", not lost, "; ".join(lost))

# --- conditions ---
cond = lambda tok, uid, ch, c, on: act("SetCondition", tok, {"UserId": uid, "SessionId": sid, "CharacterId": ch, "Condition": c, "On": on})
cond(dm, dm_id, mi, "Poisoned", True); cond(dm, dm_id, mi, "Prone", True); cond(dm, dm_id, mi, "Prone", False)
m = next(x for x in live(a_id, a)[1]["attendees"] if x["name"] == "Mira")
check("DM adds and removes conditions; players see them", m["conditions"] == ["Poisoned"])
s, _ = cond(a, a_id, mi, "Stunned", True)
check("a player can't set conditions on someone else", s == 403)
s, r = cond(a, a_id, sv, "Prone", True)
check("a player can set their own conditions", r["success"])
_, sheet = call("GET", f"/api/Player/GetCharacterSheet/{b_id}/{mi}", b)
check("changes land on the character sheet", sheet["sheet"]["conditions"] == ["Poisoned"] and sheet["sheet"]["currentHp"] == 1)

# --- items ---
s, r = act("GiveItem", a, {"UserId": a_id, "SessionId": sid, "ItemId": items["Amulet of Whispers"], "CharacterId": sv})
check("a player can't hand out loot", s == 403)
s, r = act("GiveItem", dm, {"UserId": dm_id, "SessionId": sid, "ItemId": items["Amulet of Whispers"], "CharacterId": sv})
check("DM gives the amulet to Svalbard", r["success"])
s, r = act("GiveItem", dm, {"UserId": dm_id, "SessionId": sid, "ItemId": items["Amulet of Whispers"], "CharacterId": mi})
check("the same item can't be given twice", r["success"] is False)
s, r = act("GiveItem", dm, {"UserId": dm_id, "SessionId": sid, "ItemId": items["Potion of Healing"], "CharacterId": lurker})
check("can't give to someone not at the table", r["success"] is False)
_, r = live(a_id, a)
note = next((n for n in r["notices"] if "Amulet" in n["title"]), None)
check("Svalbard gets a pop-up that doesn't mention secrets", note is not None and note["title"] == "You received: Amulet of Whispers" and note["body"] == "Quest item" and "secret" not in json.dumps(r).lower(), json.dumps(note))
mine = next(x for x in r["attendees"] if x["name"] == "Svalbard")
check("Svalbard's items list includes it, with no section count", any(i["name"] == "Amulet of Whispers" and i["sectionCount"] == 0 for i in mine["items"]))
check("players only see their own items", next(x for x in r["attendees"] if x["name"] == "Mira")["items"] == [])
dm_view = {x["name"]: x for x in live(dm_id, dm)[1]["attendees"]}
held = dm_view["Svalbard"]["items"]
check("the DM sees what each attendee holds, with secrets still hidden (#147)", [(i["name"], i["sectionCount"]) for i in held] == [("Amulet of Whispers", 1)], str(held))
check("...including for characters the DM doesn't own", dm_view["Mira"]["items"] == [])
s, r = act("MarkNoticesSeen", a, {"UserId": a_id, "SessionId": sid, "NoticeIds": [note["id"]]})
check("pop-up can be dismissed", r["success"] and live(a_id, a)[1]["notices"] == [])

s, r = act("GiveItemToAll", dm, {"UserId": dm_id, "SessionId": sid, "ItemId": items["Map of the lower crypt"]})
check("DM gives the map to everyone", r["success"])
_, r = live(dm_id, dm)
check("each attendee got their own copy and the loot list emptied of it", "Map of the lower crypt" not in [x["name"] for x in r["loot"]])
_, ai = call("GET", f"/api/Inventory/GetPlayerItems/{a_id}/{sv}/{camp}", a)
_, bi = call("GET", f"/api/Inventory/GetPlayerItems/{b_id}/{mi}/{camp}", b)
check("both players hold a map (and only Svalbard the amulet)", "Map of the lower crypt" in [i["itemName"] for i in ai["inventoryItems"]] and [i["itemName"] for i in bi["inventoryItems"]] == ["Map of the lower crypt"])
check("Mira got a pop-up for the map", any(n["title"] == "You received: Map of the lower crypt" for n in live(b_id, b)[1]["notices"]))

# --- long rest ---
s, r = act("LongRest", a, {"UserId": a_id, "SessionId": sid})
check("a player can't call a long rest", s == 403)
act("LongRest", dm, {"UserId": dm_id, "SessionId": sid})
at = {x["name"]: x for x in live(dm_id, dm)[1]["attendees"]}
check("long rest restores everyone's HP", at["Mira"]["currentHp"] == 21 and at["Svalbard"]["currentHp"] == 20)

# --- ending ---
s, r = act("EndSession", a, {"UserId": a_id, "SessionId": sid})
check("a player can't end the session", s == 403)
s, r = act("EndSession", dm, {"UserId": dm_id, "SessionId": sid})
check("DM ends the session and gets a recap draft", r["success"] and r["recapTitle"] == f"Session 1: Camp{RUN}", r["recapTitle"])
print("      recap:\n        " + r["recapBody"].replace("\n", "\n        "))
check("recap has the story, not every HP tap", "Mira dropped to 0 HP." not in r["recapBody"] and "damage" not in r["recapBody"] and "Svalbard received the Amulet of Whispers." in r["recapBody"] and "long rest" in r["recapBody"])
check("no live session afterwards", live(dm_id, dm)[1]["session"] is None)
s, r = hp(dm, dm_id, mi, -1)
check("changes are refused once the session has ended", s == 400)
s, r = act("StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv]})
check("the next session is number 2", r["success"] and live(dm_id, dm)[1]["session"]["sessionNumber"] == 2)
act("EndSession", dm, {"UserId": dm_id, "SessionId": r["sessionId"]})

# --- deleting ---
s, r = call("DELETE", f"/api/Player/DeleteCharacter/userId/{b_id}/characterId/{mi}/updateTime/{now()}", b)
_, mine = call("GET", f"/api/Player/GetPlayers/{b_id}", b)
check("a character who attended sessions can still be deleted", mi not in [x["id"] for x in mine["players"]])
s, r = call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)
check("a campaign with items and sessions can be deleted", isinstance(r, dict) and r["success"] is True, str(r))

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
