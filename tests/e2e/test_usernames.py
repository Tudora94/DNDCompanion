"""Registration refuses blank, padded and malformed usernames, and sign-in trims what's typed (#248)."""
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


def register(username, email=None, password="pw", omit_username=False):
    body = {"firstName": "Name", "password": password, "confirmPassword": password,
            "email": email if email is not None else f"u{random.randint(0, 10**9)}{RUN}@example.test"}
    if not omit_username:
        body["username"] = username
    st, reg = call("POST", "/api/Auth/Register", body=body)
    return st, (reg if isinstance(reg, dict) else {})


def login(username, password="pw"):
    st, body = call("POST", "/api/Auth/Login", body={"UserName": username, "Password": password})
    return st, (body if isinstance(body, dict) else {})


def refused(label, st, reg):
    check(label, st in (200, 400) and not reg.get("success"))


# Blank and malformed usernames are refused.
refused("an empty username is refused", *register(""))
refused("a whitespace-only username is refused", *register("    "))
refused("a tab and newline username is refused", *register("\t\n"))
refused("a missing username is refused", *register(None, omit_username=True))
refused("a two-character username is refused", *register("ab"))
refused("a 33-character username is refused", *register("a" * 33))
refused("a username with a space inside is refused", *register(f"two words{RUN}"))
refused("a username with a non-ASCII look-alike letter is refused", *register(f"аlex{RUN}"))
st, reg = register("   ")
check("the refusal says what to fix", "username" in (reg.get("message") or "").lower())

# None of those created an account that can sign in.
for name in ["", "    ", "ab"]:
    st, body = login(name)
    check(f"no account signs in as {name!r}", not body.get("success") and not body.get("token"))

# Blank email and password are refused too.
refused("a blank email is refused", *register(f"noemail{RUN}", email="  "))
refused("a blank password is refused", *register(f"nopass{RUN}", password="   "))

# A padded username is stored trimmed, and sign-in trims what's typed.
name = f"padded{RUN}"
st, reg = register(f"  {name}  ")
check("a username with spaces around it registers", st == 200 and reg.get("success"))
st, reg = register(name)
check("the same username without spaces is then taken", not reg.get("success"))
st, body = login(name)
check("it signs in without the spaces", body.get("success") and body.get("token"))
st, body = login(f" {name} ")
check("it signs in with spaces typed around it", body.get("success") and body.get("token"))
if body.get("token"):
    st, _ = call("GET", f"/api/Auth/validateToken/{body['user']}", body["token"])
    check("its token is accepted", st == 200)

# Ordinary usernames still work.
st, reg = register(f"Ok_name.{RUN}-x")
check("letters, numbers, dots, dashes and underscores are accepted", st == 200 and reg.get("success"))

print(f"{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
