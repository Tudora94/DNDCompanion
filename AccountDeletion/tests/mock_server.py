"""Serves the site under /account-deletion/ with web.config's headers, plus a mock of the two API calls."""
import json, sys, os, re, xml.etree.ElementTree as ET
from http.server import ThreadingHTTPServer, BaseHTTPRequestHandler

SITE = sys.argv[1]; PORT = int(sys.argv[2])
cfg = ET.parse(os.path.join(SITE, 'web.config')).getroot()
HEADERS = [(a.get('name'), a.get('value')) for a in cfg.iter('add') if a.get('value') and a.get('name') and '-' in a.get('name')]
STATE = {'deleted': set(), 'delete_status': 200, 'calls': []}
USERS = {'alice': ('pw', 42, 'tok-alice')}
TYPES = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json'}

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def send(self, code, body, ctype='application/json', extra=True):
        b = body.encode() if isinstance(body, str) else body
        self.send_response(code); self.send_header('Content-Type', ctype); self.send_header('Content-Length', str(len(b)))
        if extra:
            for k, v in HEADERS: self.send_header(k, v)
        self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        p = self.path.split('?')[0]
        if p == '/account-deletion': return self.redirect()
        if p.startswith('/account-deletion/'):
            rel = p[len('/account-deletion/'):] or 'index.html'
            f = os.path.join(SITE, rel)
            if rel != 'web.config' and os.path.isfile(f):
                return self.send(200, open(f, 'rb').read(), TYPES.get(os.path.splitext(f)[1], 'application/octet-stream'))
        if p == '/__state':
            return self.send(200, json.dumps({'calls': STATE['calls'], 'deleted': list(STATE['deleted'])}), extra=False)
        if p.startswith('/__set_delete_status/'):
            STATE['delete_status'] = int(p.rsplit('/', 1)[1]); return self.send(200, '{}', extra=False)
        self.send(404, '<html>404 - File or directory not found.</html>', 'text/html', extra=False)
    def redirect(self):
        self.send_response(301); self.send_header('Location', '/account-deletion/'); self.end_headers()
    def body(self):
        n = int(self.headers.get('Content-Length') or 0); return json.loads(self.rfile.read(n) or b'null')
    def do_POST(self):
        if self.path == '/DndServer/api/auth/Login':
            b = self.body(); STATE['calls'].append(['POST', self.path, b, self.headers.get('Cookie')])
            u = USERS.get(b.get('userName'))
            if u and u[0] == b.get('password') and u[1] not in STATE['deleted']:
                return self.send(200, json.dumps({'success': True, 'token': u[2], 'message': 'Login successful', 'user': u[1], 'refreshToken': None}), extra=False)
            return self.send(200, json.dumps({'success': False, 'token': None, 'message': 'Invalid Login Credentials', 'user': None}), extra=False)
        self.send(404, 'nope', 'text/html', extra=False)
    def do_DELETE(self):
        m = re.fullmatch(r'/DndServer/api/auth/DeleteAccount/(\d+)', self.path)
        STATE['calls'].append(['DELETE', self.path, self.headers.get('Authorization'), self.headers.get('Cookie')])
        if not m: return self.send(404, 'nope', 'text/html', extra=False)
        if STATE['delete_status'] != 200:
            return self.send(STATE['delete_status'], json.dumps({'success': False, 'message': 'Account could not be deleted'}), extra=False)
        if self.headers.get('Authorization') != 'Bearer tok-alice' or m.group(1) != '42':
            return self.send(400, json.dumps({'success': False, 'message': 'Invalid User'}), extra=False)
        STATE['deleted'].add(42)
        self.send(200, json.dumps({'success': True, 'message': 'Account deleted'}), extra=False)

ThreadingHTTPServer(('127.0.0.1', PORT), H).serve_forever()
