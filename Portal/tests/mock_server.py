"""Serves Portal/site under /portal/ with the headers from web.config, plus a mock of the API calls it uses.

Mocked: POST /DndServer/api/auth/Login, GET /DndServer/api/auth/validateToken/{id},
DELETE /DndServer/api/auth/DeleteAccount/{id}. Test helpers live under /__ (not part of the portal).
"""
import base64, json, os, re, sys, time, xml.etree.ElementTree as ET
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler

SITE = sys.argv[1]
PORT = int(sys.argv[2])
PREFIX = '/portal'

cfg = ET.parse(os.path.join(SITE, 'web.config')).getroot()
HEADERS = [(a.get('name'), a.get('value')) for a in cfg.iter('add')
           if a.get('name') and a.get('value') and '-' in a.get('name')]
TYPES = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json'}

USERS = {'alice': {'password': 'pw', 'id': 42}}
STATE = {'deleted': set(), 'delete_status': 200, 'revoked': set(), 'calls': []}


def b64(obj):
    return base64.urlsafe_b64encode(json.dumps(obj).encode()).decode().rstrip('=')


def make_token(name, uid, exp=None):
    # Same shape as the server's JWT: the username is in "unique_name", expiry in "exp".
    payload = {'unique_name': name, 'uid': uid, 'exp': exp or int(time.time()) + 86400}
    return b64({'alg': 'HS512', 'typ': 'JWT'}) + '.' + b64(payload) + '.sig'


def token_user(auth):
    try:
        payload = auth.split(' ', 1)[1].split('.')[1]
        data = json.loads(base64.urlsafe_b64decode(payload + '=' * (-len(payload) % 4)))
        return data['unique_name'], data['uid'], data['exp']
    except Exception:
        return None, None, None


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def send(self, code, body, ctype='application/json', site_headers=False):
        data = body.encode() if isinstance(body, str) else body
        self.send_response(code)
        self.send_header('Content-Type', ctype)
        self.send_header('Content-Length', str(len(data)))
        if site_headers:
            for k, v in HEADERS:
                self.send_header(k, v)
        self.end_headers()
        self.wfile.write(data)

    def redirect(self, location):
        self.send_response(301)
        self.send_header('Location', location)
        self.send_header('Content-Length', '0')
        self.end_headers()

    def body(self):
        n = int(self.headers.get('Content-Length') or 0)
        return json.loads(self.rfile.read(n) or b'null')

    def authorised(self, uid):
        name, token_uid, exp = token_user(self.headers.get('Authorization', ''))
        if name is None or exp < time.time():
            return 401  # JWT middleware rejects missing or expired tokens
        if token_uid != uid or uid in STATE['deleted'] or uid in STATE['revoked']:
            return 400  # ClaimValidator: "Invalid User"
        return 200

    def do_GET(self):
        path = self.path.split('?')[0]
        query = self.path[len(path):]

        if path.startswith('/__set_delete_status/'):
            STATE['delete_status'] = int(path.rsplit('/', 1)[1])
            return self.send(200, '{}')
        if path.startswith('/__revoke/'):
            STATE['revoked'].add(int(path.rsplit('/', 1)[1]))
            return self.send(200, '{}')
        if path == '/__state':
            return self.send(200, json.dumps({'calls': STATE['calls'], 'deleted': sorted(STATE['deleted'])}))
        if path == '/__expired_token':
            return self.send(200, json.dumps({'token': make_token('alice', 42, int(time.time()) - 10)}))

        m = re.fullmatch(r'/DndServer/api/auth/validateToken/(\d+)', path)
        if m:
            STATE['calls'].append(['GET', path, self.headers.get('Authorization'), self.headers.get('Cookie')])
            code = self.authorised(int(m.group(1)))
            if code == 401:
                return self.send(401, '')
            ok = code == 200
            return self.send(200 if ok else 400, json.dumps({'success': ok, 'message': 'token validated' if ok else 'token invalid'}))

        # Static files, like IIS: folders without a trailing slash redirect; folders serve index.html.
        if path == PREFIX or path.startswith(PREFIX + '/'):
            rel = path[len(PREFIX):].lstrip('/')
            full = os.path.normpath(os.path.join(SITE, rel))
            if not full.startswith(os.path.normpath(SITE)):
                return self.send(404, 'not found', 'text/plain')
            if os.path.isdir(full):
                if not path.endswith('/'):
                    return self.redirect(path + '/' + query)
                full = os.path.join(full, 'index.html')
            if os.path.isfile(full) and os.path.basename(full) != 'web.config':
                ctype = TYPES.get(os.path.splitext(full)[1], 'application/octet-stream')
                return self.send(200, open(full, 'rb').read(), ctype, site_headers=True)
        self.send(404, '<html>404 - File or directory not found.</html>', 'text/html')

    def do_POST(self):
        if self.path == '/DndServer/api/auth/Login':
            b = self.body()
            STATE['calls'].append(['POST', self.path, b, self.headers.get('Cookie')])
            u = USERS.get(b.get('userName'))
            if u and u['password'] == b.get('password') and u['id'] not in STATE['deleted']:
                STATE['revoked'].discard(u['id'])
                return self.send(200, json.dumps({'success': True, 'token': make_token(b['userName'], u['id']),
                                                  'message': 'Login successful', 'user': u['id'], 'refreshToken': None}))
            return self.send(200, json.dumps({'success': False, 'token': None, 'message': 'Invalid Login Credentials', 'user': None}))
        self.send(404, 'not found', 'text/plain')

    def do_DELETE(self):
        m = re.fullmatch(r'/DndServer/api/auth/DeleteAccount/(\d+)', self.path)
        STATE['calls'].append(['DELETE', self.path, self.headers.get('Authorization'), self.headers.get('Cookie')])
        if not m:
            return self.send(404, 'not found', 'text/plain')
        if STATE['delete_status'] != 200:
            return self.send(STATE['delete_status'], json.dumps({'success': False, 'message': 'Account could not be deleted'}))
        code = self.authorised(int(m.group(1)))
        if code != 200:
            return self.send(code, json.dumps({'success': False, 'message': 'Invalid User'}))
        STATE['deleted'].add(int(m.group(1)))
        self.send(200, json.dumps({'success': True, 'message': 'Account deleted'}))


ThreadingHTTPServer(('127.0.0.1', PORT), Handler).serve_forever()
