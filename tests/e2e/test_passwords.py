"""Passwords are stored with PBKDF2, and accounts with an old HMAC-SHA512 hash still sign in (#253).

run.sh seeds the user "e2elegacy" (password "Legacy-pw-1") with a pre-#253 hash, and after the suites checks that
signing in here replaced it with a PBKDF2 hash.
"""
import json, os, random, sys, urllib.request, urllib.error

BASE = sys.argv[1] if len(sys.argv) > 1 else os.environ.get("DND_API", "http://localhost:5099")
RUN = str(random.randint(10000, 99999))
results = []


def check(label, ok):
    results.append(bool(ok))
    print(("PASS " if ok else "FAIL ") + label)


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


def login(user, password):
    st, body = call("POST", "/api/Auth/Login", body={"UserName": user, "Password": password})
    return st, (body or {})


# A new account (PBKDF2 from the start).
u = "pw" + RUN
st, reg = call("POST", "/api/Auth/Register", body={"username": u, "firstName": "Pw", "password": "Correct-horse-1",
                                                  "confirmPassword": "Correct-horse-1", "email": u + "@example.test"})
check("registration succeeds", st == 200 and reg.get("success"))
st, body = login(u, "Correct-horse-1")
check("new account signs in with the right password", st == 200 and body.get("success") and body.get("token"))
st, body = login(u, "Correct-horse-2")
check("new account refuses a wrong password", st == 200 and not body.get("success") and not body.get("token"))
st, body = login(u, "")
check("new account refuses an empty password", not body.get("success") and not body.get("token"))

# An account stored the old way: signs in, gets upgraded, and keeps signing in afterwards.
st, body = login("e2elegacy", "Legacy-pw-2")
check("old-style account refuses a wrong password", st == 200 and not body.get("success"))
st, first = login("e2elegacy", "Legacy-pw-1")
check("old-style account signs in with the right password", st == 200 and first.get("success") and first.get("token"))
st, second = login("e2elegacy", "Legacy-pw-1")
check("after the upgrade, it still signs in", st == 200 and second.get("success") and second.get("token"))
st, body = login("e2elegacy", "Legacy-pw-2")
check("after the upgrade, a wrong password is still refused", st == 200 and not body.get("success"))
if second.get("token"):
    st, _ = call("GET", f"/api/Auth/validateToken/{second['user']}", second["token"])
    check("the upgraded account's token is accepted", st == 200)

print(f"{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
