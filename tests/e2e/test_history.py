"""End-to-end test of the GM's session history and recap pages (#187) against a running DndServer."""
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
out_id, out = user("outsider")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Hist" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, c2 = call("POST", "/api/CampaignNew/CreateCampaign", out, {"UserId": out_id, "Name": "Other" + RUN, "UpdateTime": now()})
other_camp = c2["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
_, ch = call("POST", "/api/Player/CreatePlayer", a, {"Name": "Svalbard", "UserId": a_id, "UpdateTime": now()})
sv = ch["playerId"]
call("PATCH", "/api/Player/AddPlayerToCampaign", a, {"UserId": a_id, "CharacterId": sv, "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})

history = lambda uid, tok, cid=None: call("GET", f"/api/Session/GetSessionHistory/{uid}/{cid or camp}", tok)
recap = lambda uid, tok, sid: call("GET", f"/api/Session/GetSessionRecap/{uid}/{sid}", tok)
act = lambda path, body: call("POST", "/api/Session/" + path, dm, {"UserId": dm_id, **body})
entry = lambda tok, uid, title, shared, session=None, campaign=None: call("POST", "/api/Journal/CreateJournalEntry", tok, {
    "UserId": uid, "CampaignId": campaign or camp, "Title": title, "Body": title + " body", "SessionDate": "2026-11-28",
    "IsShared": shared, "UpdateTime": now(), **({"SessionId": session} if session else {})})

# --- a new campaign has no history ---
s, r = history(dm_id, dm)
check("empty history for a new campaign", s == 200 and r["success"] and r["sessions"] == [] and r["nextSessionNumber"] == 1 and r["liveSessionNumber"] is None, str(r))

# --- session 1: a fight and some coins, then a recap and private notes ---
_, r = act("StartSession", {"CampaignId": camp, "CharacterIds": [sv]})
s1 = r["sessionId"]
s, r = history(dm_id, dm)
check("a live session isn't in the history yet, but its number is", r["sessions"] == [] and r["liveSessionNumber"] == 1 and r["nextSessionNumber"] == 2, str(r))
act("StartEncounter", {"SessionId": s1, "Monsters": [{"Name": "Ghoul", "Hp": 22, "ArmorClass": 12, "InitiativeBonus": 2, "Count": 2}]})
s, r = act("GiveCoins", {"SessionId": s1, "Gold": 340, "CharacterIds": [sv]})
check("coins handed out", s == 200 and r["success"], str(r))
s, r = act("EndSession", {"SessionId": s1})
check("session 1 ended", s == 200 and r["success"], str(r))

s, r = entry(a, a_id, "Player tries to file a recap", True, session=s1)
check("a player can't link an entry to a session", s == 403, str(r))
s, r = entry(out, out_id, "Wrong campaign", True, session=s1, campaign=other_camp)
check("a session can't be linked from another campaign", s == 403, str(r))
s, r = entry(dm, dm_id, "Session 1: Into the crypt", True, session=s1)
check("the GM files the recap under the session", s == 200 and r["success"], str(r))
recap_id = r["entryId"]
s, r = entry(dm, dm_id, "Session 1: Into the crypt · GM notes", False, session=s1)
notes_id = r["entryId"]
s, r = entry(dm, dm_id, "An unlinked note", True)
check("entries without a session still work", s == 200 and r["success"], str(r))

# --- session 2: nothing happens, no recap ---
_, r = act("StartSession", {"CampaignId": camp, "CharacterIds": [sv]})
s2 = r["sessionId"]
act("EndSession", {"SessionId": s2})

s, r = history(dm_id, dm)
check("history lists ended sessions, newest first", s == 200 and [x["sessionNumber"] for x in r["sessions"]] == [2, 1], str(r))
one = next(x for x in r["sessions"] if x["id"] == s1)
two = next(x for x in r["sessions"] if x["id"] == s2)
check("session 1: title from the recap, 1 combat, 340 gp", one["title"] == "Session 1: Into the crypt" and one["combats"] == 1 and one["lootGold"] == 340, str(one))
check("session 1 has start and end times", one["endedTime"] >= one["startedTime"] > 0, str(one))
check("session 2: no recap, no combat, no loot", two["title"] == "" and two["combats"] == 0 and two["lootGold"] == 0, str(two))
check("next session is 3, none live", r["nextSessionNumber"] == 3 and r["liveSessionNumber"] is None, str(r))

s, r = history(a_id, a)
check("a player can't read the history", s == 403, str(r))
s, r = history(out_id, out)
check("an outsider can't read the history", s == 403, str(r))
s, r = history(a_id, dm)
check("someone else's token is refused", s == 400, str(r))

# --- the recap page ---
s, r = recap(dm_id, dm, s1)
check("recap: number, recap entry and notes", s == 200 and r["success"] and r["sessionNumber"] == 1 and r["recapEntryId"] == recap_id
      and r["recapTitle"] == "Session 1: Into the crypt" and r["recapShared"] is True and r["recapDate"] == "2026-11-28" and r["lootGold"] == 340 and r["notesEntryId"] == notes_id
      and r["notes"] == "Session 1: Into the crypt · GM notes body", str(r))
check("recap: the fight and the coins", len(r["fights"]) == 1 and r["fights"][0]["summary"] == "0 of 2 monsters defeated"
      and any("340 gp" in l for l in r["loot"]), str(r))
s, r = recap(dm_id, dm, s2)
check("recap of a session without one", s == 200 and r["success"] and r["recapEntryId"] is None and r["notesEntryId"] is None and r["fights"] == [], str(r))
s, r = recap(a_id, a, s1)
check("a player can't read the GM's recap page (it holds their notes)", s == 403 and "GM notes body" not in json.dumps(r), str(r))
s, r = recap(out_id, out, s1)
check("an outsider can't read the recap page", s == 403, str(r))
s, r = recap(dm_id, dm, 99999999)
check("an unknown session is refused", s == 403, str(r))

# --- the player's journal still hides the GM's private notes ---
s, r = call("GET", f"/api/Journal/GetJournal/{a_id}/{camp}", a)
titles = [e["title"] for e in r["entries"]]
check("players see the shared recap but not the GM's notes", "Session 1: Into the crypt" in titles and not any("GM notes" in t for t in titles), str(titles))

# --- sharing the recap from the recap page ---
s, r = call("PUT", "/api/Journal/UpdateJournalEntry", dm, {"UserId": dm_id, "EntryId": recap_id, "Title": "Session 1: Into the crypt", "Body": "x",
       "SessionDate": "2026-11-28", "IsShared": False, "UpdateTime": now()})
s, r = recap(dm_id, dm, s1)
check("unsharing keeps it as the session's recap", r["recapEntryId"] == recap_id and r["recapShared"] is False and r["notesEntryId"] == notes_id, str(r))

# --- the invite code on the campaign page ---
s, r = call("GET", f"/api/CampaignNew/GetCampaignCode/{camp}", dm)
check("the GM reads the current invite code", s == 200 and r["campaignRoomCode"] == code["campaignRoomCode"], str(r))
s, r = call("GET", f"/api/CampaignNew/GetCampaignCode/{camp}", a)
check("a player can't read the invite code", s == 403, str(r))
s, r = call("GET", f"/api/CampaignNew/GetCampaignCode/{other_camp}", out)
check("a campaign without a code has none", s == 200 and r["campaignRoomCode"] == "", str(r))

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
