"""1440x900 PNG captures of the running stack. Usage: shots.py <name> [<name> ...]"""
import json, sys, time
from pathlib import Path
from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[4]
OUT = ROOT / "docs/report/evidence"
STATE = Path(__file__).with_name("pw_state.json")
APP = "http://localhost:5173"


def password(user):
    realm = json.loads((ROOT / "infra/keycloak/ecosense-realm.json").read_text(encoding="utf-8"))
    return [u for u in realm["users"] if u["username"] == user][0]["credentials"][0]["value"]


def login(page):
    page.goto(APP + "/")
    page.wait_for_url("**/realms/ecosense/**", timeout=15000)
    page.fill("#username", "admin")
    page.fill("#password", password("admin"))
    page.keyboard.press("Enter")
    page.wait_for_url(APP + "/**", timeout=15000)


def carte(page):
    page.goto(APP + "/")
    page.wait_for_timeout(5000)


def simple(path, wait=5000):
    def f(page):
        page.goto(APP + path)
        page.wait_for_timeout(wait)
    return f


def alertes(page):
    page.goto(APP + "/alertes")
    page.wait_for_timeout(3000)
    tab = sys.argv_tab if hasattr(sys, "argv_tab") else "À traiter"
    page.get_by_role("radio", name=tab).click()
    page.wait_for_timeout(1500)
    rows = page.locator("button.alert-row")
    if rows.count():
        rows.first.click()
    page.wait_for_timeout(2500)


def grafana(page):
    page.goto("http://localhost:3000/login")
    page.fill("input[name=user]", "admin")
    pw = [l.split("=", 1)[1] for l in (ROOT / ".env").read_text().splitlines()
          if l.startswith("GRAFANA_ADMIN_PASSWORD=")][0]
    page.fill("input[name=password]", pw)
    page.keyboard.press("Enter")
    page.wait_for_timeout(3000)
    page.goto(sys.grafana_url + ("&" if "?" in sys.grafana_url else "?") + "kiosk&from=now-1h&to=now")
    page.wait_for_timeout(9000)


def zipkin(page):
    page.goto(sys.zipkin_url)
    page.wait_for_timeout(5000)


PAGES = {
    "01-carte-station": carte,
    "02-previsions": simple("/previsions"),
    "03-alertes-detail": alertes,
    "04-modeles": simple("/modeles"),
    "05-plateforme": simple("/plateforme", 7000),
    "06-capteurs": simple("/capteurs"),
    "07-grafana-dashboard": grafana,
    "08-zipkin-trace-scheduled-prediction": zipkin,
}

if __name__ == "__main__":
    args = sys.argv[1:]
    opts = {a.split("=", 1)[0]: a.split("=", 1)[1] for a in args if "=" in a}
    sys.grafana_url = opts.get("grafana", "http://localhost:3000/dashboards")
    sys.zipkin_url = opts.get("zipkin", "http://localhost:9411/zipkin/")
    if "tab" in opts:
        sys.argv_tab = opts["tab"]
    names = [a for a in args if "=" not in a]
    with sync_playwright() as p:
        browser = p.chromium.launch(channel="msedge")
        ctx = browser.new_context(viewport={"width": 1440, "height": 900}, device_scale_factor=1,
                                  color_scheme="light", locale="fr-FR")
        page = ctx.new_page()
        if any(not n.startswith(("07", "08")) for n in names):
            login(page)
        for n in names:
            PAGES[n](page)
            page.screenshot(path=str(OUT / f"{n}.png"))
            print("saved", n)
        browser.close()
