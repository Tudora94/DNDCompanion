"""End-to-end test of combat (encounters, initiative, turns, monster HP) against a running DndServer."""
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


dm_id, dm = user("dm")
a_id, a = user("alice")
b_id, b = user("bob")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Camp" + RUN, "UpdateTime": 1})
camp = c["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
chars = {}
for uid, tok, nm, dex in [(a_id, a, "Svalbard", 14), (b_id, b, "Mira", 18)]:
    _, ch = call("POST", "/api/Player/CreatePlayer", tok, {"Name": nm, "UserId": uid, "UpdateTime": 2})
    chars[nm] = ch["playerId"]
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": ch["playerId"], "RoomCode": code["campaignRoomCode"], "UpdateTime": 3})
    call("PUT", "/api/Player/UpdateCharacterSheet", tok, {"UserId": uid, "CharacterId": ch["playerId"], "UpdateTime": 4, "ClassName": "Bard", "Race": "", "Level": 3,
         "MaxHp": 20, "CurrentHp": 20, "TempHp": 0, "ArmorClass": 14, "Speed": 30, "Strength": 10, "Dexterity": dex, "Constitution": 10,
         "Intelligence": 10, "Wisdom": 10, "Charisma": 10, "Gold": 0, "Conditions": [], "Notes": ""})
sv, mi = chars["Svalbard"], chars["Mira"]
_, r = call("POST", "/api/Session/StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv, mi]})
sid = r["sessionId"]

act = lambda path, tok, uid, **body: call("POST", "/api/Session/" + path, tok, {"UserId": uid, "SessionId": sid, **body})
live = lambda uid, tok: call("GET", f"/api/Session/GetLiveSession/{uid}/{camp}", tok)[1]
enc = lambda uid=dm_id, tok=dm: live(uid, tok)["encounter"]
by_name = lambda e, n: next(x for x in e["combatants"] if x["name"] == n)
mons = [{"Name": "Skeleton", "Hp": 13, "ArmorClass": 13, "InitiativeBonus": 2, "Count": 2}, {"Name": "Drowned Priest", "Hp": 27, "ArmorClass": 12, "InitiativeBonus": 0, "Count": 1}]

check("no fight before combat starts", enc() is None)
s, r = act("StartEncounter", a, a_id, Monsters=mons)
check("a player can't start combat", s == 403)
s, r = act("StartEncounter", dm, dm_id, Monsters=[{"Name": "Skeleton", "Hp": 0, "ArmorClass": 13, "InitiativeBonus": 2, "Count": 1}])
check("monster validation (0 HP rejected)", s == 400, r.get("message", "") if isinstance(r, dict) else str(r))
s, r = act("StartEncounter", dm, dm_id, Monsters=mons)
check("DM starts combat", r["success"])
s, r = act("StartEncounter", dm, dm_id, Monsters=mons)
check("can't start a second fight", r["success"] is False)

e = enc()
names = [x["name"] for x in e["combatants"]]
check("everyone at the table plus numbered monsters", e["status"] == 1 and sorted(names) == ["Drowned Priest", "Mira", "Skeleton 1", "Skeleton 2", "Svalbard"], str(names))
check("nobody has initiative yet: the GM rolls for monsters, players on their phones", all(x["initiative"] is None for x in e["combatants"]))
s, r = act("RollForMonsters", a, a_id)
check("a player can't roll for the monsters", s == 403)
s, r = act("RollForMonsters", dm, dm_id)
e = enc()
check("Roll for monsters uses d20 + their bonus; players still haven't", r["success"] and all(3 <= by_name(e, n)["initiative"] <= 22 for n in ["Skeleton 1", "Skeleton 2"]) and by_name(e, "Svalbard")["initiative"] is None)
check("characters' initiative bonus comes from DEX", by_name(e, "Mira")["initiativeBonus"] == 4 and by_name(e, "Svalbard")["initiativeBonus"] == 2)

pe = enc(a_id, a)
pri = by_name(pe, "Drowned Priest")
check("players see monster status but not HP or AC", pri["hp"] == 0 and pri["maxHp"] == 0 and pri["armorClass"] == 0 and pri["hpStatus"] == "Healthy")
check("players see characters' HP", by_name(pe, "Mira")["hp"] == 20)

sv_c, mi_c, pr_c = by_name(e, "Svalbard")["id"], by_name(e, "Mira")["id"], pri["id"]
s, r = act("SetInitiative", a, a_id, CombatantId=sv_c, Initiative=15)
check("a player enters their own initiative", r["success"] and by_name(enc(), "Svalbard")["initiative"] == 15)
s, r = act("SetInitiative", a, a_id, CombatantId=mi_c, Initiative=30)
check("a player can't set someone else's", s == 403)
s, r = act("SetInitiative", a, a_id, CombatantId=pr_c, Initiative=1)
check("a player can't set a monster's", s == 403)
s, r = act("SetInitiative", dm, dm_id, CombatantId=pr_c, Initiative=25)
check("the DM can type over any roll", r["success"] and by_name(enc(), "Drowned Priest")["initiative"] == 25)

s, r = act("NextTurn", dm, dm_id)
check("can't take turns before combat begins", r["success"] is False)
s, r = act("BeginCombat", a, a_id)
check("a player can't begin combat", s == 403)
s, r = act("BeginCombat", dm, dm_id)
e = enc()
inits = [x["initiative"] for x in e["combatants"]]
rolled = [i for i in inits if i is not None]
check("Begin sorts highest first; Mira, who didn't roll, goes last", e["status"] == 2 and by_name(e, "Mira")["initiative"] is None and e["combatants"][-1]["name"] == "Mira" and rolled == sorted(rolled, reverse=True), str([(x["name"], x["initiative"]) for x in e["combatants"]]))
check("the Drowned Priest (25) goes first, round 1", e["round"] == 1 and e["currentCombatantId"] == pr_c)
s, r = act("SetInitiative", a, a_id, CombatantId=sv_c, Initiative=1)
check("players can't change initiative once combat has begun", s == 403)

# monster HP and the combat log
for d in [-5, -5, -1, -1, -1]:
    act("AdjustMonsterHp", dm, dm_id, CombatantId=pr_c, Delta=d)
ev = live(dm_id, dm)["events"]
check("quick taps on a monster merge, tagged with the round", ev[0]["text"] == "Drowned Priest took 13 damage → 14/27" and ev[0]["round"] == 1, f'{ev[0]["text"]} r{ev[0]["round"]}')
check("at 14/27 (just over half) players see Healthy", by_name(enc(a_id, a), "Drowned Priest")["hpStatus"] == "Healthy")
act("AdjustMonsterHp", dm, dm_id, CombatantId=pr_c, Delta=-1)
check("at 13/27 (half or less) players see Bloodied", by_name(enc(a_id, a), "Drowned Priest")["hpStatus"] == "Bloodied")
s, r = act("AdjustMonsterHp", a, a_id, CombatantId=pr_c, Delta=-1)
check("players can't damage monsters through the app", s == 403)
act("SetMonsterCondition", dm, dm_id, CombatantId=pr_c, Condition="Prone", On=True)
check("monster conditions show for players", by_name(enc(a_id, a), "Drowned Priest")["conditions"] == ["Prone"])
s, r = act("SetMonsterCondition", a, a_id, CombatantId=pr_c, Condition="Stunned", On=True)
check("players can't set monster conditions", s == 403)

# characters in combat use their sheet
act("AdjustHp", dm, dm_id, CharacterId=mi, Delta=-6)
check("character damage in combat shows on the tracker", by_name(enc(), "Mira")["hp"] == 14)

# defeat a skeleton, then turns skip it
sk1 = by_name(enc(), "Skeleton 1")["id"]
time.sleep(3.2)
act("AdjustMonsterHp", dm, dm_id, CombatantId=sk1, Delta=-13)
ev = [x["text"] for x in live(dm_id, dm)["events"][:2]]
check("defeat is logged", ev == ["Skeleton 1 was defeated.", "Skeleton 1 took 13 damage → 0/13"], str(ev))
order = [x["id"] for x in enc()["combatants"]]
seen = []
for _ in range(len(order) * 2):
    act("NextTurn", dm, dm_id)
    seen.append(enc()["currentCombatantId"])
check("Next turn never lands on the defeated skeleton", sk1 not in seen)
check("going round the order starts round 3 after two laps", enc()["round"] == 3, str(enc()["round"]))
check("round markers are in the log", any(x["text"] == "Round 2 begins." for x in live(dm_id, dm)["events"]))

# monsters joining mid-fight keep the current turn
current = enc()["currentCombatantId"]
s, r = act("AddMonsters", dm, dm_id, Monsters=[{"Name": "Skeleton", "Hp": 13, "ArmorClass": 13, "InitiativeBonus": 2, "Count": 1}])
e = enc()
check("a monster can join mid-fight and is numbered on", r["success"] and "Skeleton 3" in [x["name"] for x in e["combatants"]])
check("...without changing whose turn it is", e["currentCombatantId"] == current)
check("the DM log never leaks to players", live(a_id, a)["events"] == [])

# end
s, r = act("EndCombat", a, a_id)
check("a player can't end combat", s == 403)
act("EndCombat", dm, dm_id)
check("combat ends", enc() is None)
_, r = call("POST", "/api/Session/EndSession", dm, {"UserId": dm_id, "SessionId": sid})
print("      recap:\n        " + r["recapBody"].replace("\n", "\n        "))
check("the recap summarises the fight", "Fought for 3 rounds; defeated Skeleton 1." in r["recapBody"])

# ending a session mid-fight closes the fight
_, r = call("POST", "/api/Session/StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [sv]})
sid = r["sessionId"]
act("StartEncounter", dm, dm_id, Monsters=mons)
_, r = call("POST", "/api/Session/EndSession", dm, {"UserId": dm_id, "SessionId": sid})
check("ending a session mid-fight closes the fight too", r["success"] and "Fought for 0 rounds." in r["recapBody"])

# deletes
s, r = call("DELETE", f"/api/Player/DeleteCharacter/userId/{b_id}/characterId/{mi}/updateTime/9", b)
_, mine = call("GET", f"/api/Player/GetPlayers/{b_id}", b)
check("a character who fought can still be deleted", mi not in [x["id"] for x in mine["players"]])
s, r = call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)
check("a campaign with fights can be deleted", isinstance(r, dict) and r["success"] is True, str(r))

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
