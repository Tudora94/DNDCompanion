"""End-to-end test of the SRD reference data in the rules API (#204): GetRules leaves the reference kinds out,
GetKind downloads one kind with its own revision, Search finds entries by name (and spells by class and level), and
GetEntry returns one entry with its details."""
import os
import json, sys, random, urllib.request, urllib.error, urllib.parse

BASE = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("DND_API", "http://localhost:5099")
RUN = str(random.randint(10000, 99999))
VERSION = "srd-5.2.1"
REFERENCE = {"monster", "spell", "condition", "equipment", "magic-item", "class-level"}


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


uid, tok = user("reader")
other_id, other = user("otherreader")


def search(kind, **params):
    qs = urllib.parse.urlencode(params)
    return call("GET", f"/api/Rules/Search/{uid}/{VERSION}/{kind}" + (f"?{qs}" if qs else ""), tok)


def entry(kind, key, token=tok, user_id=None):
    return call("GET", f"/api/Rules/GetEntry/{user_id or uid}/{VERSION}/{kind}/{key}", token)


# ---- GetRules is unchanged for the wizard ------------------------------------------------------------------------
s, r = call("GET", f"/api/Rules/GetRules/{uid}/{VERSION}", tok)
kinds = {e["kind"] for e in r.get("entries", [])} if s == 200 else set()
check("GetRules leaves the reference kinds out", s == 200 and kinds and not (kinds & REFERENCE), str(kinds & REFERENCE))
check("GetRules still has the wizard's 161 entries, and its revision counts only them",
      s == 200 and len(r["entries"]) == 161 and r["revision"].endswith("-161"), r.get("revision", "") if s == 200 else msg(r))

# ---- GetKind --------------------------------------------------------------------------------------------------
counts = {"monster": 341, "spell": 339, "condition": 15, "equipment": 182, "magic-item": 262, "class-level": 240}
revisions = {}
for kind, n in counts.items():
    s, r = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/{kind}", tok)
    ok = s == 200 and r["success"] and r["kind"] == kind and len(r["entries"]) == n and all(e["kind"] == kind for e in r["entries"])
    check(f"GetKind {kind} returns its {n} entries", ok and r["revision"].endswith(f"-{n}"), msg(r))
    if ok:
        revisions[kind] = r["revision"]
        check(f"every {kind} has SRD 5.2.1 as its source and details", all(e["source"] == "SRD 5.2.1" and e["data"] for e in r["entries"]))

s, r = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/monster?revision={revisions.get('monster')}", tok)
check("GetKind with the current revision says up to date and sends nothing", s == 200 and r["upToDate"] and r["entries"] == [], msg(r))
s, r = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/monster?revision=old", tok)
check("GetKind with an old revision sends the entries again", s == 200 and not r["upToDate"] and len(r["entries"]) == 341, msg(r))
s, r = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/class", tok)
check("GetKind also serves the wizard's kinds", s == 200 and len(r["entries"]) == 12, msg(r))
s, r = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/no-such-kind", tok)
check("GetKind of an unknown kind is 404", s == 404, str(s))
s, r = call("GET", f"/api/Rules/GetKind/{uid}/no-such-rules/monster", tok)
check("GetKind of an unknown rules version is 404", s == 404, str(s))
s, _ = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/monster")
check("GetKind without a token is 401", s == 401, str(s))
s, _ = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/monster", other)
check("GetKind with another user's token is refused", s == 400, str(s))

# ---- Search ---------------------------------------------------------------------------------------------------
s, r = search("monster", q="GOBLIN")
keys = [x["key"] for x in r.get("results", [])] if s == 200 else []
check("Search finds monsters by part of the name, any case",
      s == 200 and {"goblin-boss", "goblin-minion", "goblin-warrior"} <= set(keys), str(keys))
gw = next((x for x in r.get("results", []) if x["key"] == "goblin-warrior"), None) if s == 200 else None
check("a search result has the name, source and one-line summary",
      gw and gw["name"] == "Goblin Warrior" and gw["source"] == "SRD 5.2.1" and gw["line"] == "CR 1/4 · Small fey · 10 HP · AC 15", str(gw))
check("a search result leaves the details out", gw is not None and "data" not in gw, str(gw))

s, r = search("monster", limit=5)
check("Search with no query lists the kind, up to the limit", s == 200 and len(r["results"]) == 5, msg(r))
s, r = search("monster", q="%")
check("Search treats % as a letter, not a wildcard", s == 200 and r["results"] == [], msg(r))
s, r = search("monster", q="_")
check("Search treats _ as a letter, not a wildcard", s == 200 and r["results"] == [], msg(r))
s, r = search("monster", q="no such monster at all")
check("Search with no match succeeds with no results", s == 200 and r["success"] and r["results"] == [], msg(r))

s, r = search("spell", spellClass="wizard", spellLevel=0, limit=200)
cantrips = r.get("results", []) if s == 200 else []
check("Search narrows spells to a class and level", s == 200 and len(cantrips) > 5 and any(x["key"] == "fire-bolt" for x in cantrips), str(len(cantrips)))
s2, k = call("GET", f"/api/Rules/GetKind/{uid}/{VERSION}/spell", tok)
expected = sorted(e["key"] for e in k.get("entries", []) if e["data"]["level"] == 0 and "wizard" in e["data"]["classes"]) if s2 == 200 else None
check("the class and level search matches the downloaded spells exactly", expected and sorted(x["key"] for x in cantrips) == expected)
s, r = search("spell", q="fire", spellLevel=3)
check("spell level 3 with 'fire' finds Fireball", s == 200 and [x["key"] for x in r["results"]] == ["fireball"],
      str([x["key"] for x in r.get("results", [])]) if s == 200 else msg(r))
s, r = search("spell", spellClass="paladin", spellLevel=0)
check("a class with no cantrips gets none", s == 200 and r["results"] == [], msg(r))

for label, params in [("a limit over 200", {"limit": 500}), ("a limit of 0", {"limit": 0}), ("a spell level of 10", {"spellLevel": 10}),
                      ("a query over 50 letters", {"q": "x" * 51}), ("an odd class name", {"spellClass": "wiz'ard"})]:
    s, _ = search("spell", **params)
    check(f"Search with {label} is refused", s == 400, str(s))
s, _ = call("GET", f"/api/Rules/Search/{uid}/{VERSION}/monster?q=goblin")
check("Search without a token is 401", s == 401, str(s))
s, _ = call("GET", f"/api/Rules/Search/{uid}/{VERSION}/monster?q=goblin", other)
check("Search with another user's token is refused", s == 400, str(s))

# ---- GetEntry -------------------------------------------------------------------------------------------------
s, r = entry("monster", "goblin-warrior")
d = r["entry"]["data"] if s == 200 else {}
check("GetEntry returns a monster's stat block",
      s == 200 and r["entry"]["name"] == "Goblin Warrior" and d["hp"] == 10 and d["ac"] == 15 and d["cr"] == "1/4"
      and d["abilities"]["dex"] == 15 and d["initiativeBonus"] == 2 and d["passivePerception"] == 9, msg(r))
scimitar = next((a for a in d.get("actions", []) if a["name"] == "Scimitar"), None)
check("a monster's attack has its bonus and damage", scimitar and scimitar["attackBonus"] == 4 and scimitar["damage"][0] == "1d6+2 slashing", str(scimitar))
check("a monster's bonus actions come through", [a["name"] for a in d.get("bonusActions", [])] == ["Nimble Escape"], str(d.get("bonusActions")))

s, r = entry("monster", "adult-red-dragon")
d = r["entry"]["data"] if s == 200 else {}
check("a dragon has legendary actions, immunities and a recharge breath",
      s == 200 and d.get("legendaryActions") and "fire" in [x.lower() for x in d.get("immunities", [])]
      and any(a.get("usage", "").startswith("Recharge") for a in d.get("actions", [])), msg(r))

s, r = entry("spell", "fireball")
d = r["entry"]["data"] if s == 200 else {}
check("GetEntry returns a spell", s == 200 and d["level"] == 3 and d["school"] == "Evocation" and "wizard" in d["classes"]
      and d["range"] == "150 feet" and d["description"] and d.get("higherLevel"), msg(r))
s, r = entry("condition", "prone")
check("GetEntry returns a condition", s == 200 and r["entry"]["name"] == "Prone" and r["entry"]["data"]["description"], msg(r))
s, r = entry("equipment", "longsword")
d = r["entry"]["data"] if s == 200 else {}
check("GetEntry returns a weapon", s == 200 and d["damage"] == "1d8 slashing" and d["twoHandedDamage"] == "1d10 slashing" and d["cost"] == "15 gp", msg(r))
s, r = entry("magic-item", "bag-of-holding")
check("GetEntry returns a magic item", s == 200 and r["entry"]["data"]["rarity"] == "Uncommon" and r["entry"]["data"]["description"], msg(r))
s, r = entry("class-level", "wizard-5")
d = r["entry"]["data"] if s == 200 else {}
check("GetEntry returns a class level with its spell slots",
      s == 200 and d["proficiencyBonus"] == 3 and d["spellcasting"]["slots"][:3] == [4, 3, 2] and d["spellcasting"]["cantrips"] == 4, msg(r))
s, r = entry("class-level", "warlock-2")
check("warlock levels are marked as pact magic", s == 200 and r["entry"]["data"]["spellcasting"].get("pactMagic") is True, msg(r))
s, r = entry("class-level", "fighter-1")
check("a class without spells has no spellcasting", s == 200 and "spellcasting" not in r["entry"]["data"], msg(r))

s, _ = entry("monster", "no-such-monster")
check("GetEntry of an unknown key is 404", s == 404, str(s))
s, _ = entry("monster", "Goblin%20Warrior")
check("GetEntry of a key that isn't one is 404", s == 404, str(s))
s, _ = call("GET", f"/api/Rules/GetEntry/{uid}/{VERSION}/monster/goblin-warrior")
check("GetEntry without a token is 401", s == 401, str(s))
s, _ = entry("monster", "goblin-warrior", token=other)
check("GetEntry with another user's token is refused", s == 400, str(s))

print(f"\n{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
