"""End-to-end test of the live table (#176 sections 5-7): presence, undo, NPCs at the table, roll requests, death saves,
timed conditions, the new combat controls, using and giving items, coins and the recap."""
import os
import json, sys, time, random, urllib.request, urllib.error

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


now = lambda: int(time.time())
dm_id, dm = user("dm")
a_id, a = user("alice")
b_id, b = user("bob")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Table" + RUN, "UpdateTime": 1})
camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
chars = {}
for uid, tok, nm, wis in [(a_id, a, "Svalbard", 14), (b_id, b, "Mira", 8)]:
    _, ch = call("POST", "/api/Player/CreatePlayer", tok, {"Name": nm, "UserId": uid, "UpdateTime": 2})
    chars[nm] = ch["playerId"]
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": ch["playerId"], "RoomCode": code["campaignRoomCode"], "UpdateTime": 3})
    call("PUT", "/api/Player/UpdateCharacterSheet", tok, {"UserId": uid, "CharacterId": ch["playerId"], "UpdateTime": 4, "ClassName": "Bard", "Race": "", "Level": 5,
         "MaxHp": 20, "CurrentHp": 20, "TempHp": 0, "ArmorClass": 14, "Speed": 30, "Strength": 10, "Dexterity": 12, "Constitution": 10,
         "Intelligence": 10, "Wisdom": wis, "Charisma": 10, "Gold": 5, "Conditions": [], "Notes": ""})
sv, mi = chars["Svalbard"], chars["Mira"]
_, r = call("POST", "/api/Session/StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv, mi]})
sid = r["sessionId"]

act = lambda path, tok, uid, **body: call("POST", "/api/Session/" + path, tok, {"UserId": uid, "SessionId": sid, **body})
live = lambda uid=dm_id, tok=dm: call("GET", f"/api/Session/GetLiveSession/{uid}/{camp}", tok)[1]
att = lambda st, cid: next(x for x in st["attendees"] if x["characterId"] == cid)
sheet = lambda tok, uid, cid: call("GET", f"/api/Player/GetCharacterSheet/{uid}/{cid}", tok)[1]["sheet"]

# ---------- presence ----------
live(a_id, a)
st = live()
check("a player whose app is polling shows as online", att(st, sv)["online"] is True)
check("one who hasn't opened the session shows offline", att(st, mi)["online"] is False)

# ---------- undo ----------
s, r = act("AdjustHp", dm, dm_id, CharacterId=sv, Delta=-6)
check("a GM change offers an undo", r["success"] and r["undoEventId"] and r["undoText"] == "Svalbard took 6 damage → 14/20", str(r))
first_undo = r["undoEventId"]
s, r2 = act("AdjustHp", a, a_id, CharacterId=sv, Delta=-1)
check("players aren't offered undo", r2["success"] and r2.get("undoEventId") is None)
s, r3 = act("SetCondition", dm, dm_id, CharacterId=sv, Condition="Prone", On=True)
check("conditions can be undone too", r3["undoEventId"] and r3["undoText"] == "Svalbard is now prone")
s, r = act("Undo", dm, dm_id, EventId=first_undo)
check("only the latest change can be undone", r["success"] is False)
s, r = act("Undo", a, a_id, EventId=r3["undoEventId"])
check("players can't undo", s == 403)
s, r = act("Undo", dm, dm_id, EventId=r3["undoEventId"])
st = live()
check("undo takes the condition back off", r["success"] and att(st, sv)["conditions"] == [], str(att(st, sv)["conditions"]))
check("the log says it was undone, and the entry is gone", st["events"][0]["text"] == "Undone: Svalbard is now prone." and not any(e["text"] == "Svalbard is now prone." for e in st["events"]))
act("AdjustHp", dm, dm_id, CharacterId=sv, Delta=6)

# ---------- death saves ----------
time.sleep(3.2)
s, r = act("AdjustHp", dm, dm_id, CharacterId=mi, Delta=-40)
check("dropping to 0 offers undo as 'is down'", r["undoText"] == "Mira is down", str(r.get("undoText")))
s, r = act("DeathSave", b, b_id, CharacterId=mi, Roll=12)
check("10 or more is a success", r["success"] and att(live(), mi)["deathSuccesses"] == 1)
s, r = act("DeathSave", a, a_id, CharacterId=mi, Roll=12)
check("someone else's player can't roll their death save", s == 403)
act("DeathSave", b, b_id, CharacterId=mi, Roll=1)
check("a 1 counts as two failures", att(live(), mi)["deathFailures"] == 2)
s, r = act("DeathSave", b, b_id, CharacterId=mi, Roll=25)
check("a death save must be 1-20", r["success"] is False)
act("DeathSave", b, b_id, CharacterId=mi, Roll=4)
st = live()
check("a third failure means they've died", att(st, mi)["deathFailures"] == 3 and "has died" in st["events"][0]["text"])
s, r = act("DeathSave", b, b_id, CharacterId=mi, Roll=15)
check("no more saves once they've died", r["success"] is False)
act("AdjustHp", dm, dm_id, CharacterId=mi, Delta=5)
check("healing clears death saves", att(live(), mi)["deathFailures"] == 0)
time.sleep(3.2)
act("AdjustHp", dm, dm_id, CharacterId=mi, Delta=-40)
act("DeathSave", b, b_id, CharacterId=mi, Roll=20)
st = live()
check("a natural 20 brings them back on 1 HP", att(st, mi)["currentHp"] == 1 and att(st, mi)["deathSuccesses"] == 0)
act("AdjustHp", dm, dm_id, CharacterId=mi, Delta=19)

# ---------- roll requests ----------
s, r = act("RequestRoll", a, a_id, Kind=2, Ability="WIS", Dc=13)
check("players can't ask for rolls", s == 403)
s, r = act("RequestRoll", dm, dm_id, Kind=2, Ability="XYZ", Dc=13)
check("the ability is checked", s == 400)
s, r = act("RequestRoll", dm, dm_id, Kind=2, Ability="wis", Dc=13)
check("the GM asks the party for a Wisdom save", r["success"])
q = live()["rollRequest"]
check("the GM sees the DC and a row per character, all still rolling", q["dc"] == 13 and q["everyone"] and [x["total"] for x in q["results"]] == [None, None] and q["ability"] == "WIS")
pq = live(a_id, a)["rollRequest"]
check("a player sees the request without the DC, and only their own row", pq["dc"] == 0 and [x["characterId"] for x in pq["results"]] == [sv])
check("their bonus is the Wisdom modifier (+2)", pq["results"][0]["bonus"] == 2, str(pq["results"][0]))
s, r = act("SendRoll", a, a_id, RequestId=q["id"], CharacterId=mi, Total=19)
check("a player can't send someone else's roll", s == 403)
act("SendRoll", a, a_id, RequestId=q["id"], CharacterId=sv, Total=15)
act("SendRoll", b, b_id, RequestId=q["id"], CharacterId=mi, Total=9)
q = live()["rollRequest"]
res = {x["characterId"]: x for x in q["results"]}
check("the GM sees pass and fail", res[sv]["passed"] is True and res[mi]["passed"] is False)
check("players never see pass or fail", live(a_id, a)["rollRequest"]["results"][0]["passed"] is None)
act("RequestRoll", dm, dm_id, CharacterId=mi, Kind=1, Ability="STR", Dc=10)
check("asking one character: only they get it", live(a_id, a)["rollRequest"] is None and live(b_id, b)["rollRequest"]["everyone"] is False)
act("CloseRoll", dm, dm_id)
check("Done closes it", live()["rollRequest"] is None and live(b_id, b)["rollRequest"] is None)

# ---------- NPCs at the table ----------
def save_npc(**kw):
    body = {"UserId": dm_id, "Id": 0, "CampaignId": camp, "Name": "", "Role": "", "Location": "", "Faction": "", "Status": 1, "Attitude": 0,
            "MaxHp": 9, "ArmorClass": 10, "InitiativeBonus": 0, "Description": "", "Notes": "", "Sections": []}
    body.update(kw)
    return call("POST", "/api/Gm/SaveNpc", dm, body)[1]["id"]

npc_id = save_npc(Name="Sister Venn", ShownName="The hooded pilgrim", Description="A quiet pilgrim.", Notes="GM-ONLY",
                  Sections=[{"Id": 0, "Title": "Who she serves", "Body": "The Ashen Choir.", "IsRevealed": False}])
npcs = lambda: call("GET", f"/api/Gm/GetNpcs/{dm_id}", dm)[1]["npcs"]
npc = lambda: next(n for n in npcs() if n["id"] == npc_id)
section_id = npc()["sections"][0]["id"]
s, r = act("NpcAction", dm, dm_id, NpcId=npc_id, Action=3, SectionId=section_id)
check("secrets wait until they're introduced", r["success"] is False)
s, r = act("NpcAction", a, a_id, NpcId=npc_id, Action=1)
check("players can't introduce NPCs", s == 403)
s, r = act("NpcAction", dm, dm_id, NpcId=npc_id, Action=1)
notices = live(a_id, a)["notices"]
check("introducing shows every player a 'someone new' pop-up under the name they know", r["success"] and notices[-1]["title"] == "The hooded pilgrim" and notices[-1]["kind"] == 3 and notices[-1]["body"] == "A quiet pilgrim.")
check("...and Mira gets it too", any(n["kind"] == 3 for n in live(b_id, b)["notices"]))
check("the GM notes never reach players", "GM-ONLY" not in json.dumps(live(a_id, a)))
s, r = act("Undo", dm, dm_id, EventId=r["undoEventId"])
check("an introduction can be undone, taking back unseen pop-ups", r["success"] and npc()["introduced"] is False and not any(n["kind"] == 3 for n in live(a_id, a)["notices"]))
act("NpcAction", dm, dm_id, NpcId=npc_id, Action=1)
s, r = act("NpcAction", dm, dm_id, NpcId=npc_id, Action=3, SectionId=section_id)
n = live(a_id, a)["notices"][-1]
check("revealing a secret pops up for everyone", r["success"] and n["kind"] == 2 and n["title"] == "Something new about The hooded pilgrim" and "Ashen Choir" in n["body"])
s, r = act("NpcAction", dm, dm_id, NpcId=npc_id, Action=2)
n = live(a_id, a)["notices"][-1]
check("revealing the real name", r["success"] and n["title"] == "The hooded pilgrim is Sister Venn" and npc()["nameRevealed"] is True)
kn = call("GET", f"/api/Gm/GetKnownNpcs/{a_id}/{camp}", a)[1]["npcs"]
check("the party's journal now has her, by name, with the secret", kn[0]["name"] == "Sister Venn" and kn[0]["sections"][0]["body"] == "The Ashen Choir.")
st = live(a_id, a)
act("MarkNoticesSeen", a, a_id, NoticeIds=[x["id"] for x in st["notices"]])

# ---------- combat ----------
s, r = call("POST", "/api/Gm/SaveMonster", dm, {"UserId": dm_id, "Id": 0, "Name": "Ash wight", "ShownName": "Ash-covered corpse", "Hp": 45, "HpDice": "6d8+18",
            "ArmorClass": 14, "InitiativeBonus": 1, "Abilities": "Ash cloud.", "Attacks": [{"Name": "Life drain", "ToHit": 4, "Damage": "1d6+2"}]})
wight_id = r["id"]
caddoc = save_npc(Name="Brother Caddoc", MaxHp=9, CurrentHp=4, ArmorClass=10)
s, r = act("StartEncounter", dm, dm_id, Monsters=[{"MonsterId": wight_id, "Count": 1}, {"NpcId": caddoc, "Count": 1}, {"Name": "Ghoul", "Hp": 22, "ArmorClass": 12, "InitiativeBonus": 2, "Count": 2}])
e = live()["encounter"]
by = lambda e, n: next(x for x in e["combatants"] if x["name"] == n or x.get("realName") == n)
w = by(e, "Ash wight")
check("the GM sees the monster's attacks and abilities", w["attacks"] == [{"name": "Life drain", "toHit": 4, "damage": "1d6+2"}] and w["abilities"] == "Ash cloud.")
pe = live(a_id, a)["encounter"]
check("players get no attacks, abilities or real name", all(x["attacks"] == [] and x["abilities"] is None and x["realName"] is None for x in pe["combatants"]) and "Ash wight" not in json.dumps(pe))
act("RollForMonsters", dm, dm_id)
act("SetInitiative", a, a_id, CombatantId=by(e, "Svalbard")["id"], Initiative=30)
act("SetInitiative", dm, dm_id, CombatantId=by(e, "Mira")["id"], Initiative=29)
s, r = act("BeginCombat", dm, dm_id, RollHp=True)
e = live()["encounter"]
w = by(e, "Ash wight")
c_ = by(e, "Brother Caddoc")
check("rolled HP comes from the monster's HP dice (6d8+18)", 24 <= w["hp"] <= 66 and w["hp"] == w["maxHp"], str(w["hp"]))
check("an NPC keeps their own HP", c_["hp"] == 4 and c_["maxHp"] == 9)
check("custom monsters without dice keep their HP", by(e, "Ghoul 1")["hp"] == 22)
check("Svalbard goes first", e["currentCombatantId"] == by(e, "Svalbard")["id"])

# timed condition on the current combatant: gone at the end of their turn
s, r = act("SetCondition", dm, dm_id, CharacterId=sv, Condition="Frightened", On=True, Rounds=1)
e = live()["encounter"]
check("a timed condition shows its rounds", by(e, "Svalbard")["conditionRounds"] == {"Frightened": 1} and r["undoText"] == "Svalbard is now frightened for 1 round", str(r.get("undoText")))
act("SetMonsterCondition", dm, dm_id, CombatantId=by(e, "Ghoul 1")["id"], Condition="Prone", On=True, Rounds=0)
act("NextTurn", dm, dm_id)
st = live()
check("it runs out at the end of their turn", att(st, sv)["conditions"] == [] and by(st["encounter"], "Svalbard")["conditionRounds"] == {})
check("'until removed' stays", by(st["encounter"], "Ghoul 1")["conditions"] == ["Prone"])
check("it's Mira's turn", st["encounter"]["currentCombatantId"] == by(e, "Mira")["id"])
s, r = act("PreviousTurn", dm, dm_id)
check("Previous goes back to Svalbard", r["success"] and live()["encounter"]["currentCombatantId"] == by(e, "Svalbard")["id"])
s, r = act("PreviousTurn", dm, dm_id)
check("...but not before the first turn", r["success"] is False)

# show the real name
s, r = act("RevealCombatantName", dm, dm_id, CombatantId=w["id"])
pe = live(a_id, a)["encounter"]
check("Show real name: players now see the Ash wight", r["success"] and any(x["name"] == "Ash wight" for x in pe["combatants"]))
act("Undo", dm, dm_id, EventId=r["undoEventId"])
check("...and it can be undone", any(x["name"] == "Ash-covered corpse" for x in live(a_id, a)["encounter"]["combatants"]))

# an NPC at 0 HP
s, r = act("SetFate", dm, dm_id, CombatantId=c_["id"], Fate=3)
check("a fate needs them at 0 HP", r["success"] is False)
act("AdjustMonsterHp", dm, dm_id, CombatantId=c_["id"], Delta=-10)
s, r = act("SetFate", dm, dm_id, CombatantId=by(e, "Ghoul 2")["id"], Fate=1)
check("only NPCs have a fate", r["success"] is False)
s, r = act("SetFate", dm, dm_id, CombatantId=c_["id"], Fate=3)
e2 = live()["encounter"]
check("Fled: they get away on 1 HP, marked as fled", r["success"] and by(e2, "Brother Caddoc")["fate"] == 3 and by(e2, "Brother Caddoc")["hp"] == 1)
check("their NPC keeps 1 HP for next time", next(n for n in npcs() if n["id"] == caddoc)["currentHp"] == 1)
time.sleep(3.2)
order = [x["id"] for x in e2["combatants"]]
seen = []
for _ in range(len(order) * 2):
    act("NextTurn", dm, dm_id)
    seen.append(live()["encounter"]["currentCombatantId"])
check("Next turn skips someone who fled", c_["id"] not in seen)

# remove a monster, and undo it
g2 = by(e, "Ghoul 2")["id"]
s, r = act("RemoveCombatant", dm, dm_id, CombatantId=by(e, "Svalbard")["id"])
check("characters can't be removed", r["success"] is False)
s, r = act("RemoveCombatant", dm, dm_id, CombatantId=g2)
check("Remove takes a monster out of the fight", r["success"] and all(x["id"] != g2 for x in live()["encounter"]["combatants"]))
act("Undo", dm, dm_id, EventId=r["undoEventId"])
check("...and undo puts it back", any(x["id"] == g2 for x in live()["encounter"]["combatants"]))

# Dead: saved to the NPC
act("EndCombat", dm, dm_id)
act("StartEncounter", dm, dm_id, Monsters=[{"NpcId": caddoc, "Count": 1}])
act("RollForMonsters", dm, dm_id)
act("BeginCombat", dm, dm_id)
cid = by(live()["encounter"], "Brother Caddoc")["id"]
act("AdjustMonsterHp", dm, dm_id, CombatantId=cid, Delta=-5)
s, r = act("SetFate", dm, dm_id, CombatantId=cid, Fate=1)
check("Dead marks the NPC dead", r["success"] and next(n for n in npcs() if n["id"] == caddoc)["status"] == 2)
act("Undo", dm, dm_id, EventId=r["undoEventId"])
check("undoing it brings them back", next(n for n in npcs() if n["id"] == caddoc)["status"] == 1)
act("SetFate", dm, dm_id, CombatantId=cid, Fate=2)
act("EndCombat", dm, dm_id)
check("Knocked out: alive at 0 HP", (lambda n: n["status"] == 1 and n["currentHp"] == 0)(next(n for n in npcs() if n["id"] == caddoc)))

# ---------- items ----------
def item(name, **details):
    d = {"Quantity": 1, "UseEffect": 0}
    d.update(details)
    _, r = call("POST", "/api/Inventory/CreateInventoryItem", dm, {"UserId": dm_id, "CampaignId": camp, "ItemName": name, "ItemDescription": "", "ItemDetail": "", "UpdateTime": now(), "Details": d})
    call("PATCH", "/api/Inventory/AddItemToPlayer", dm, {"UserId": dm_id, "ItemId": r["itemId"], "PlayerId": sv, "CampaignId": camp, "UpdateTime": now()})
    return r["itemId"]

potion = item("Potion of Healing", Category=4, Quantity=2, UseEffect=1, UseRoll="2d4+2")
wand = item("Wand of Sparks", Category=3, MaxCharges=2, Charges=1)
ring = item("Ring of Protection", Category=3)
mine = {x["id"]: x for x in att(live(a_id, a), sv)["items"]}
check("players' items carry what Use needs", mine[potion]["useEffect"] == 1 and mine[potion]["useRoll"] == "2d4+2" and mine[potion]["quantity"] == 2 and mine[wand]["charges"] == 1)
time.sleep(3.2)
act("AdjustHp", dm, dm_id, CharacterId=sv, Delta=-10)
hp_before = att(live(), sv)["currentHp"]
s, r = act("UseItem", b, b_id, CharacterId=sv, ItemId=potion, Amount=7)
check("someone else can't use your potion", s == 403)
s, r = act("UseItem", a, a_id, CharacterId=sv, ItemId=potion, Amount=7)
st = live()
check("drinking a potion heals and uses one up", r["success"] and att(st, sv)["currentHp"] == hp_before + 7 and next(x for x in att(st, sv)["items"] if x["id"] == potion)["quantity"] == 1)
check("the GM sees it in the log", st["events"][0]["text"] == f"Svalbard used the Potion of Healing and healed 7 → {hp_before + 7}/20 (1 left).", st["events"][0]["text"])
act("UseItem", a, a_id, CharacterId=sv, ItemId=potion, Amount=3)
check("the last one is gone once used", all(x["id"] != potion for x in att(live(), sv)["items"]))
s, r = act("UseItem", a, a_id, CharacterId=sv, ItemId=wand, Amount=0)
check("a charged item uses a charge", r["success"] and next(x for x in att(live(), sv)["items"] if x["id"] == wand)["charges"] == 0)
s, r = act("UseItem", a, a_id, CharacterId=sv, ItemId=wand, Amount=0)
check("...until it has none left", r["success"] is False)
s, r = act("UseItem", a, a_id, CharacterId=sv, ItemId=ring, Amount=0)
check("an item that isn't used up can't be used", r["success"] is False)
s, r = call("PATCH", "/api/Inventory/GiveItemToCharacter", a, {"UserId": a_id, "ItemId": ring, "ToCharacterId": mi, "UpdateTime": now()})
n = live(b_id, b)["notices"][-1]
check("giving an item at the table pops up for the receiver", r["success"] and n["title"] == "You received: Ring of Protection" and n["kind"] == 1 and n["body"].startswith("From Svalbard"))
check("...and the GM sees it", live()["events"][0]["text"] == "Svalbard gave the Ring of Protection to Mira.")

# ---------- coins ----------
s, r = act("GiveCoins", a, a_id, Gold=10, CharacterIds=[sv])
check("players can't hand out coins", s == 403)
s, r = act("GiveCoins", dm, dm_id, Gold=101, CharacterIds=[sv, mi], ToPartyFund=True)
st = live()
check("split evenly, with the odd coin going to the party fund", r["success"] and st["partyGold"] == 1 and sheet(a, a_id, sv)["gold"] == 55 and sheet(b, b_id, mi)["gold"] == 55, f'fund {st["partyGold"]}')
check("players get a coins pop-up", live(a_id, a)["notices"][-1]["title"] == "You received 50 gp" and live(a_id, a)["notices"][-1]["kind"] == 4)
act("GiveCoins", dm, dm_id, Gold=40, CharacterIds=[], ToPartyFund=True)
check("all to the party fund, which everyone sees", live(a_id, a)["partyGold"] == 41)
s, r = act("GiveCoins", dm, dm_id, Gold=10, CharacterIds=[], ToPartyFund=False)
check("coins need someone to go to", r["success"] is False)

# ---------- the recap ----------
_, r = call("POST", "/api/Session/EndSession", dm, {"UserId": dm_id, "SessionId": sid})
check("the recap lists the fights", [f["name"] for f in r["fights"]] == ["Fight 1", "Fight 2"] and r["fights"][1]["summary"] == "1 of 1 monster defeated", json.dumps(r["fights"]))
check("...and what was handed out", any("split between" in x for x in r["loot"]) and any("gave the Ring of Protection" in x for x in r["loot"]))
check("...with when it started and ended", 0 < r["startedTime"] <= r["endedTime"])
check("the recap text doesn't give away a hidden name", "Ash wight" not in r["recapBody"] and "Brother Caddoc was knocked out." in r["recapBody"], r["recapBody"])

# ---------- clean-up still works ----------
s, r = call("DELETE", f"/api/Player/DeleteCharacter/userId/{b_id}/characterId/{mi}/updateTime/9", b)
_, mine = call("GET", f"/api/Player/GetPlayers/{b_id}", b)
check("a character with rolls and death saves can be deleted", mi not in [x["id"] for x in mine["players"]])
s, r = call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)
check("a campaign with all of this can be deleted", isinstance(r, dict) and r["success"] is True, str(r))
s, r = call("DELETE", f"/api/Auth/DeleteAccount/{dm_id}", dm)
check("so can a GM's account with NPCs and monsters", s == 200, str(r)[:200])

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
