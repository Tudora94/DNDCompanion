"""Login tokens are signed with the configured key, and nothing else is accepted (#124).

The JWT key comes from configuration (never from source), so a token signed with any other key, a token with a
tampered payload, or an unsigned token must all be refused.
"""
import base64, hashlib, hmac, json, os, random, secrets, sys, urllib.request, urllib.error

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


def b64(data):
    return base64.urlsafe_b64encode(data).decode().rstrip("=")


def unb64(part):
    return base64.urlsafe_b64decode(part + "=" * (-len(part) % 4))


def sign(header, payload, key):
    head = b64(json.dumps(header).encode()) + "." + b64(json.dumps(payload).encode())
    return head + "." + b64(hmac.new(key, head.encode(), hashlib.sha512).digest())


u = "tok" + RUN
call("POST", "/api/Auth/Register", body={"username": u, "firstName": "Tok", "password": "pw", "confirmPassword": "pw", "email": u + "@example.test"})
_, login = call("POST", "/api/Auth/Login", body={"UserName": u, "Password": "pw"})
uid, token = login["user"], login["token"]
check("login returns a token", bool(token))

header = json.loads(unb64(token.split(".")[0]))
payload = json.loads(unb64(token.split(".")[1]))
check("token is HMAC-SHA512", "512" in str(header.get("alg")))

st, _ = call("GET", f"/api/Auth/validateToken/{uid}", token)
check("the server's own token is accepted", st == 200)

forged = sign(header, payload, secrets.token_bytes(64))
st, _ = call("GET", f"/api/Auth/validateToken/{uid}", forged)
check("same claims signed with another key are refused (401)", st == 401)

tampered_payload = dict(payload, exp=payload.get("exp", 0) + 86400 * 365)
tampered = ".".join([token.split(".")[0], b64(json.dumps(tampered_payload).encode()), token.split(".")[2]])
st, _ = call("GET", f"/api/Auth/validateToken/{uid}", tampered)
check("a changed payload with the original signature is refused (401)", st == 401)

unsigned = b64(json.dumps({"alg": "none", "typ": "JWT"}).encode()) + "." + b64(json.dumps(payload).encode()) + "."
st, _ = call("GET", f"/api/Auth/validateToken/{uid}", unsigned)
check("an unsigned (alg none) token is refused (401)", st == 401)

print(f"\n{sum(results)}/{len(results)} checks passed")

sys.exit(0 if all(results) else 1)
