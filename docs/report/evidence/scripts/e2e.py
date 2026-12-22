"""End-to-end latency: POST /api/observations (via gateway) -> THRESHOLD alert on /api/alerts/stream (via gateway).
Each run posts one CO value above the threshold at a unique past timestamp and waits for the SSE alert
whose eventTime matches. Usage: e2e.py <runs> <out.csv> <base-iso-ts>"""
import csv, http.client, json, statistics, sys, threading, time
from datetime import datetime, timedelta, timezone
import kc

RUNS = int(sys.argv[1])
OUT = sys.argv[2]
BASE = datetime.fromisoformat(sys.argv[3]).replace(tzinfo=timezone.utc)
SENSOR = "AIRQ-01"
VALUE = 6.0

received = {}
cond = threading.Condition()


def listen(token):
    conn = http.client.HTTPConnection("localhost", 8080, timeout=600)
    conn.request("GET", "/api/alerts/stream", headers={"Authorization": f"Bearer {token}",
                                                        "Accept": "text/event-stream"})
    resp = conn.getresponse()
    assert resp.status == 200, resp.status
    data = []
    while True:
        line = resp.readline()
        if not line:
            return
        line = line.decode().rstrip("\r\n")
        if line.startswith("data:"):
            data.append(line[5:].lstrip())
        elif line == "" and data:
            t = time.perf_counter()
            alert = json.loads("\n".join(data))
            data = []
            key = (alert.get("type"), alert.get("eventTime"))
            with cond:
                received.setdefault(key, t)
                cond.notify_all()


viewer = kc.user_token("admin")
threading.Thread(target=listen, args=(viewer,), daemon=True).start()
time.sleep(2)
sensor_token = kc.client_token("ecosense-simulator", "SIMULATOR_CLIENT_SECRET")

rows = []
for i in range(RUNS):
    ts = BASE + timedelta(hours=i)
    iso = ts.strftime("%Y-%m-%dT%H:%M:%SZ")
    body = {"sensorCode": SENSOR, "timestamp": iso, "values": [{"variableCode": "CO", "value": VALUE}]}
    t0 = time.perf_counter()
    status, resp = kc.call("POST", "http://localhost:8080/api/observations", sensor_token, body)
    t1 = time.perf_counter()
    t2 = None
    with cond:
        deadline = t0 + 30
        while not any(k[0] == "THRESHOLD" and k[1] and k[1].startswith(iso[:19]) for k in received):
            left = deadline - time.perf_counter()
            if left <= 0:
                break
            cond.wait(left)
        for k, t in received.items():
            if k[0] == "THRESHOLD" and k[1] and k[1].startswith(iso[:19]):
                t2 = t
    rows.append({"run": i + 1, "timestamp": iso, "http_status": status, "post_ms": round((t1 - t0) * 1000, 1),
                 "e2e_ms": round((t2 - t0) * 1000, 1) if t2 else ""})
    time.sleep(1.0)

with open(OUT, "w", newline="") as f:
    w = csv.DictWriter(f, fieldnames=list(rows[0]))
    w.writeheader()
    w.writerows(rows)

e2e = sorted(r["e2e_ms"] for r in rows if r["e2e_ms"] != "")
post = sorted(r["post_ms"] for r in rows)


def pct(v, p):
    k = (len(v) - 1) * p / 100
    lo, hi = int(k), min(int(k) + 1, len(v) - 1)
    return round(v[lo] + (v[hi] - v[lo]) * (k - lo), 1)


print(f"runs={RUNS} alerts_received={len(e2e)} statuses={sorted(set(r['http_status'] for r in rows))}")
print(f"e2e_ms p50={pct(e2e, 50)} p95={pct(e2e, 95)} min={e2e[0]} max={e2e[-1]} mean={round(statistics.mean(e2e), 1)}")
print(f"post_ms p50={pct(post, 50)} p95={pct(post, 95)} min={post[0]} max={post[-1]}")
