"""End-to-end test of the campaign journal against a running DndServer."""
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
for uid, tok, nm in [(a_id, a, "Svalbard"), (b_id, b, "Mira")]:
    _, ch = call("POST", "/api/Player/CreatePlayer", tok, {"Name": nm, "UserId": uid, "UpdateTime": now()})
    call("PATCH", "/api/Player/AddPlayerToCampaign", tok, {"UserId": uid, "CharacterId": ch["playerId"], "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})


def create(uid, tok, title, date, shared=True, body="", campaign=None):
    return call("POST", "/api/Journal/CreateJournalEntry", tok, {"UserId": uid, "CampaignId": campaign or camp, "Title": title, "Body": body,
                                                                 "SessionDate": date, "IsShared": shared, "UpdateTime": now()})


def titles(uid, tok):
    s, r = call("GET", f"/api/Journal/GetJournal/{uid}/{camp}", tok)
    return [e["title"] for e in r["entries"]] if s == 200 else s


s, r = create(dm_id, dm, "Session 1: The Sunken Temple", "2026-11-17", body="The party found the amulet.")
recap1 = r["entryId"]
check("DM writes a shared recap", s == 200 and r["success"])
create(dm_id, dm, "Session 2: Into the Deep", "2026-11-24")
s, r = create(dm_id, dm, "DM prep: the amulet is cursed", "2026-11-24", shared=False)
check("DM writes a private prep note", s == 200 and r["success"])
s, r = create(a_id, a, "Alice: Bob owes me 5gp", "2026-11-24", shared=False)
alice_private = r["entryId"]
check("player writes a private note", r["success"])
s, r = create(b_id, b, "Bob: map of the temple", "2026-11-17")
bob_shared = r["entryId"]
check("player writes a shared note", r["success"])

dm_sees, alice_sees, bob_sees = titles(dm_id, dm), titles(a_id, a), titles(b_id, b)
check("DM sees shared entries + own private, not players' private",
      "DM prep: the amulet is cursed" in dm_sees and "Alice: Bob owes me 5gp" not in dm_sees and "Bob: map of the temple" in dm_sees)
check("Alice sees shared + her own private, not the DM's prep",
      "Alice: Bob owes me 5gp" in alice_sees and "DM prep: the amulet is cursed" not in alice_sees and len(alice_sees) == 4)
check("Bob doesn't see Alice's private note or the DM's prep", "Alice: Bob owes me 5gp" not in bob_sees and "DM prep: the amulet is cursed" not in bob_sees)
check("newest session first", dm_sees[0].startswith("Session 2") or dm_sees[0].startswith("DM prep"), str(dm_sees))
_, r = call("GET", f"/api/Journal/GetJournal/{a_id}/{camp}", a)
e = next(x for x in r["entries"] if x["id"] == recap1)
check("entries carry author name, DM flag and date", e["authorName"] == "Dm" and e["isDmEntry"] and e["sessionDate"] == "2026-11-17")
e = next(x for x in r["entries"] if x["id"] == bob_shared)
check("player entries are not flagged as DM entries", e["authorName"] == "Bob" and not e["isDmEntry"])

# Outsiders
s, _ = call("GET", f"/api/Journal/GetJournal/{out_id}/{camp}", out)
check("outsider can't read the journal", s == 403)
s, _ = create(out_id, out, "spam", "2026-11-24")
check("outsider can't write to it", s == 403)
s, _ = call("GET", f"/api/Journal/GetJournal/{a_id}/{camp}", out)
check("can't read by sending a member's userId", s == 400)

# Editing and deleting
upd = lambda uid, tok, eid, **kw: call("PUT", "/api/Journal/UpdateJournalEntry", tok, {"UserId": uid, "EntryId": eid, "Title": kw.get("title", "x"),
                                       "Body": "", "SessionDate": kw.get("date", "2026-11-17"), "IsShared": kw.get("shared", True), "UpdateTime": now()})
s, r = upd(dm_id, dm, recap1, title="Session 1: The Sunken Temple (revised)")
check("author edits their entry", r["success"] and "Session 1: The Sunken Temple (revised)" in titles(a_id, a))
s, r = upd(a_id, a, recap1, title="hacked")
check("someone else can't edit it", r["success"] is False and "hacked" not in titles(dm_id, dm))
s, r = upd(a_id, a, alice_private, title="Alice: Bob owes me 5gp", shared=True)
check("sharing a private note makes it visible to the party", "Alice: Bob owes me 5gp" in titles(b_id, b))
s, r = call("DELETE", f"/api/Journal/DeleteJournalEntry/{b_id}/{recap1}", b)
check("someone else can't delete it", r["success"] is False)
s, r = call("DELETE", f"/api/Journal/DeleteJournalEntry/{b_id}/{bob_shared}", b)
check("author deletes their entry", r["success"] and "Bob: map of the temple" not in titles(dm_id, dm))

# Validation
for label, kw in [("empty title", {"title": " "}), ("bad date", {"date": "17/11/2026"}), ("impossible date", {"date": "2026-02-30"})]:
    s, r = create(dm_id, dm, kw.get("title", "ok"), kw.get("date", "2026-11-17"))
    check(f"rejects {label}", s == 400, r.get("message", "") if isinstance(r, dict) else str(r))

# Deleting the campaign removes its journal and items together
_, item = call("POST", "/api/Inventory/CreateInventoryItem", dm, {"UserId": dm_id, "CampaignId": camp, "ItemName": "Rope", "UpdateTime": now()})
s, r = call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)
check("deleting a campaign with items and a journal succeeds", isinstance(r, dict) and r["success"] is True, str(r))
s, _ = call("GET", f"/api/Journal/GetJournal/{dm_id}/{camp}", dm)
check("...and the journal is gone with it", s == 403)

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
