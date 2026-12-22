"""Tokens for the local dev stack: user tokens via auth-code+PKCE on the public frontend client,
client-credentials tokens for confidential clients. Test values come from the realm export / .env."""
import base64, hashlib, html, http.cookiejar, json, os, re, secrets, urllib.parse, urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
KC = "http://localhost:8180/realms/ecosense/protocol/openid-connect"
REDIRECT = "http://localhost:5173/"


def _realm_password(username):
    realm = json.loads((ROOT / "infra/keycloak/ecosense-realm.json").read_text(encoding="utf-8"))
    for u in realm["users"]:
        if u["username"] == username:
            return u["credentials"][0]["value"]
    raise KeyError(username)


def env(name):
    for line in (ROOT / ".env").read_text(encoding="utf-8").splitlines():
        if line.startswith(name + "="):
            return line.split("=", 1)[1].strip()
    return os.environ.get(name)


class _NoRedirectToApp(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if newurl.startswith(REDIRECT):
            raise _Captured(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


class _LocalhostPolicy(http.cookiejar.DefaultCookiePolicy):
    # browsers treat http://localhost as a secure context; send Secure cookies there too
    def return_ok_secure(self, cookie, request):
        return True


class _Captured(Exception):
    def __init__(self, url):
        self.url = url


def user_token(username="admin"):
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    jar = http.cookiejar.CookieJar(policy=_LocalhostPolicy())
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar), _NoRedirectToApp())
    q = urllib.parse.urlencode({"client_id": "ecosense-frontend", "response_type": "code", "scope": "openid",
                                "redirect_uri": REDIRECT, "code_challenge": challenge,
                                "code_challenge_method": "S256", "state": secrets.token_hex(8)})
    page = opener.open(f"{KC}/auth?{q}").read().decode()
    action = html.unescape(re.search(r'<form[^>]*action="([^"]+)"', page).group(1))
    form = urllib.parse.urlencode({"username": username, "password": _realm_password(username)}).encode()
    try:
        opener.open(action, data=form)
        raise RuntimeError("login did not redirect")
    except _Captured as c:
        code = urllib.parse.parse_qs(urllib.parse.urlparse(c.url).query)["code"][0]
    data = urllib.parse.urlencode({"grant_type": "authorization_code", "client_id": "ecosense-frontend",
                                   "code": code, "redirect_uri": REDIRECT, "code_verifier": verifier}).encode()
    return json.loads(urllib.request.urlopen(f"{KC}/token", data=data).read())["access_token"]


def client_token(client_id, secret_env):
    data = urllib.parse.urlencode({"grant_type": "client_credentials", "client_id": client_id,
                                   "client_secret": env(secret_env)}).encode()
    return json.loads(urllib.request.urlopen(f"{KC}/token", data=data).read())["access_token"]


def call(method, url, token=None, body=None, timeout=60):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            raw = r.read()
            return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read()
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, raw.decode(errors="replace")
