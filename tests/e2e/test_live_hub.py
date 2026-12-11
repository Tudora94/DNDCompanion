"""End-to-end test of real-time notifications (#138): the SignalR hub at /hubs/live.

Uses SignalR's long-polling transport over plain HTTP so it needs nothing beyond the standard library, like the other
suites. The protocol is the same JSON hub protocol the app uses over WebSockets: records end with 0x1E, type 1 is an
invocation, 3 a completion, 6 a ping. Checks that apps must sign in, that only a campaign's GM and members can join its
group, that writes notify the group (and nobody else), and that notifications carry no game data.
"""
import os
import json, sys, time, random, threading, queue, urllib.request, urllib.error

BASE = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("DND_API", "http://localhost:5099")
RUN = str(random.randint(10000, 99999))
RS = "\x1e"
_t = int(time.time())


def now():
    global _t
    _t += 1
    return _t


def call(method, path, token=None, body=None, raw=None, timeout=30):
    data = raw.encode() if raw is not None else (json.dumps(body).encode() if body is not None else None)
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "text/plain" if raw is not None else "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            text = r.read().decode()
            if raw is not None or path.startswith("/hubs/live?"):
                return r.status, text
            return r.status, (json.loads(text) if text else None)
    except urllib.error.HTTPError as e:
        text = e.read().decode()
        try:
            return e.code, json.loads(text)
        except Exception:
            return e.code, text


def user(name):
    u = f"{name}{RUN}"
    call("POST", "/api/Auth/Register", body={"username": u, "firstName": name.capitalize(), "password": "pw", "confirmPassword": "pw", "email": u + "@example.test"})
    _, tok = call("POST", "/api/Auth/Login", body={"UserName": u, "Password": "pw"})
    return tok["user"], tok["token"]


class Hub:
    """A minimal SignalR client over long polling, signed in with the Authorization header (never the query string)."""

    def __init__(self, token):
        self.token = token
        s, neg = call("POST", "/hubs/live/negotiate?negotiateVersion=1", token)
        assert s == 200, (s, neg)
        self.transports = [t["transport"] for t in neg["availableTransports"]]
        self.id = neg["connectionToken"]
        self.messages = queue.Queue()  # invocations the server sent us ("changed")
        self.completions = {}
        self.done = threading.Event()
        self.closed = False
        self.next_id = 0
        s, _ = call("POST", f"/hubs/live?id={self.id}", token, raw=json.dumps({"protocol": "json", "version": 1}) + RS)
        assert s == 200, s
        threading.Thread(target=self._poll, daemon=True).start()

    def _poll(self):
        while not self.closed:
            try:
                s, text = call("GET", f"/hubs/live?id={self.id}", self.token, timeout=120)
            except Exception:
                return
            if s != 200:
                return
            for rec in filter(None, text.split(RS)):
                m = json.loads(rec)
                if m.get("type") == 1:
                    self.messages.put(m)
                elif m.get("type") == 3:
                    self.completions[m["invocationId"]] = m
                    self.done.set()

    def invoke(self, target, *args):
        self.next_id += 1
        inv = str(self.next_id)
        self.done.clear()
        call("POST", f"/hubs/live?id={self.id}", self.token, raw=json.dumps({"type": 1, "invocationId": inv, "target": target, "arguments": list(args)}) + RS)
        deadline = time.time() + 10
        while inv not in self.completions and time.time() < deadline:
            self.done.wait(0.5)
            self.done.clear()
        return self.completions.get(inv)

    def changes(self, wait=5.0):
        """The "changed" notifications that arrive within `wait` seconds (stops early after the first one arrives)."""
        got, deadline = [], time.time() + wait
        while time.time() < deadline:
            try:
                got.append(self.messages.get(timeout=max(0.05, deadline - time.time())))
                deadline = min(deadline, time.time() + 0.5)
            except queue.Empty:
                break
        return [m for m in got if m.get("target") == "changed"]

    def close(self):
        self.closed = True
        call("DELETE", f"/hubs/live?id={self.id}", self.token)


results = []
def check(label, cond, extra=""):
    results.append(bool(cond))
    print(f"{'PASS' if cond else 'FAIL'}  {label}{('   ' + extra) if extra else ''}")


dm_id, dm = user("hubdm")
a_id, a = user("hubalice")
out_id, out = user("huboutsider")
_, c = call("POST", "/api/CampaignNew/CreateCampaign", dm, {"UserId": dm_id, "Name": "Hub" + RUN, "UpdateTime": now()})
camp = c["campaignId"]
_, c2 = call("POST", "/api/CampaignNew/CreateCampaign", out, {"UserId": out_id, "Name": "Other" + RUN, "UpdateTime": now()})
other_camp = c2["campaignId"]
_, code = call("POST", "/api/CampaignNew/GenerateCampaignCode", dm, {"CampaignId": camp})
_, ch = call("POST", "/api/Player/CreatePlayer", a, {"Name": "Wren", "UserId": a_id, "UpdateTime": now()})
wren = ch["playerId"]
call("PATCH", "/api/Player/AddPlayerToCampaign", a, {"UserId": a_id, "CharacterId": wren, "RoomCode": code["campaignRoomCode"], "UpdateTime": now()})
call("PUT", "/api/Player/UpdateCharacterSheet", a, {"UserId": a_id, "CharacterId": wren, "UpdateTime": now(), "ClassName": "Bard", "Race": "", "Level": 3,
     "MaxHp": 20, "CurrentHp": 20, "TempHp": 0, "ArmorClass": 14, "Speed": 30, "Strength": 10, "Dexterity": 10, "Constitution": 10,
     "Intelligence": 10, "Wisdom": 10, "Charisma": 10, "Gold": 0, "Conditions": [], "Notes": ""})
act = lambda path, tok, body: call("POST", "/api/Session/" + path, tok, body)

# --- signing in ---
s, _ = call("POST", "/hubs/live/negotiate?negotiateVersion=1")
check("connecting without a token is refused", s == 401, str(s))
s, _ = call("POST", "/hubs/live/negotiate?negotiateVersion=1", "not-a-token")
check("connecting with a bad token is refused", s == 401, str(s))

gm_hub, player_hub, out_hub = Hub(dm), Hub(a), Hub(out)
check("the hub offers WebSockets (and falls back to SSE and long polling)", "WebSockets" in gm_hub.transports and "LongPolling" in gm_hub.transports, str(gm_hub.transports))

# --- joining ---
r = gm_hub.invoke("JoinCampaign", camp)
check("the GM can join their campaign", r is not None and r.get("result") is True, str(r))
r = player_hub.invoke("JoinCampaign", camp)
check("a member can join the campaign", r is not None and r.get("result") is True, str(r))
r = out_hub.invoke("JoinCampaign", camp)
check("a non-member can't join the campaign", r is not None and r.get("result") is False, str(r))
r = out_hub.invoke("JoinCampaign", other_camp)
check("the outsider can join their own campaign", r is not None and r.get("result") is True, str(r))
r = player_hub.invoke("JoinCampaign", other_camp)
check("a player can't join someone else's campaign", r is not None and r.get("result") is False, str(r))

# --- writes notify the campaign ---
s, r = act("StartSession", dm, {"UserId": dm_id, "CampaignId": camp, "CharacterIds": [wren]})
sid = r["sessionId"]
pc, gc, oc = player_hub.changes(), gm_hub.changes(), out_hub.changes(1.5)
check("starting a session notifies the players and the GM", len(pc) >= 1 and len(gc) >= 1, f"player {pc} gm {gc}")
note = pc[0]["arguments"][0] if pc else {}
check("a notification says which campaign and what changed, and nothing else", note == {"campaignId": camp, "what": "live"}, str(note))
check("people outside the campaign hear nothing", oc == [], str(oc))

act("AdjustHp", dm, {"UserId": dm_id, "SessionId": sid, "CharacterId": wren, "Delta": -3})
pc = player_hub.changes()
check("the GM changing HP notifies the player", len(pc) >= 1, str(pc))
gm_hub.changes(1)

act("SetCondition", a, {"UserId": a_id, "SessionId": sid, "CharacterId": wren, "Condition": "Prone", "On": True})
gc = gm_hub.changes()
check("a player setting their own condition notifies the GM", len(gc) >= 1, str(gc))
player_hub.changes(1)

s, r = act("AdjustHp", out, {"UserId": out_id, "SessionId": sid, "CharacterId": wren, "Delta": -3})
pc, gc = player_hub.changes(1.5), gm_hub.changes(0.5)
check("a refused change notifies nobody", s == 403 and pc == [] and gc == [], f"{s} {pc} {gc}")

r = player_hub.invoke("LeaveCampaign", camp)
act("AdjustHp", dm, {"UserId": dm_id, "SessionId": sid, "CharacterId": wren, "Delta": 1})
pc, gc = player_hub.changes(1.5), gm_hub.changes()
check("after leaving, a player hears nothing; the GM still does", pc == [] and len(gc) >= 1, f"{pc} {gc}")
player_hub.invoke("JoinCampaign", camp)

act("EndSession", dm, {"UserId": dm_id, "SessionId": sid})
pc = player_hub.changes()
check("ending the session notifies the players", len(pc) >= 1, str(pc))

for h in (gm_hub, player_hub, out_hub):
    h.close()
call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{dm_id}/campaignId/{camp}", dm)
call("DELETE", f"/api/CampaignNew/DeleteCampaign/userId/{out_id}/campaignId/{other_camp}", out)

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
