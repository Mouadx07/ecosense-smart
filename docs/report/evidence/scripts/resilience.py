"""Stop ai-inference, call POST /api/predictions every second until the ai-inference breaker is OPEN,
probe while OPEN, then start ai-inference and keep calling every 2 s until the breaker is CLOSED.
Usage: resilience.py <out.csv>"""
from pathlib import Path
import csv, json, re, subprocess, sys, time
import kc

ROOT = str(Path(__file__).resolve().parents[4])
JENA = "20000000-0000-0000-0000-000000000001"
rows = []


def state():
    txt = subprocess.run(["curl", "-s", "http://localhost:8082/actuator/prometheus"], capture_output=True, text=True).stdout
    for m in re.finditer(r'resilience4j_circuitbreaker_state\{[^}]*name="ai-inference",state="(\w+)"\} (\S+)', txt):
        if float(m.group(2)) == 1.0:
            return m.group(1)
    return "?"


def health():
    return subprocess.run(["docker", "inspect", "-f", "{{.State.Status}}/{{if .State.Health}}{{.State.Health.Status}}{{end}}",
                           "ecosense-ai-inference-1"], capture_output=True, text=True).stdout.strip()


tok = kc.user_token("admin")
tok_at = time.time()


def call(phase, t_ref):
    global tok, tok_at
    if time.time() - tok_at > 200:
        tok, tok_at = kc.user_token("admin"), time.time()
    t0 = time.time()
    status, body = kc.call("POST", "http://localhost:8080/api/predictions", tok, {"sensorId": JENA, "modelType": "GRU"})
    rt = (time.time() - t0) * 1000
    st = state()
    err = ""
    if status != 201:
        err = json.dumps({k: body.get(k) for k in ("status", "error", "message")}, ensure_ascii=False) if isinstance(body, dict) else str(body)[:200]
    row = {"phase": phase, "t_s": round(t0 - t_ref, 2), "http_status": status, "roundtrip_ms": round(rt, 1),
           "breaker_after": st, "ai_inference": health(), "error": err}
    rows.append(row)
    print(row, flush=True)
    return status, st


print("initial breaker:", state())
for _ in range(3):
    call("baseline", time.time())

t_stop = time.time()
subprocess.run(["docker", "compose", "stop", "ai-inference"], cwd=ROOT, capture_output=True)
t_stopped = time.time()
print(f"stop command took {t_stopped - t_stop:.1f}s")
t_open = None
while time.time() - t_stopped < 300:
    _, st = call("ai-down", t_stopped)
    if st == "open":
        t_open = rows[-1]["t_s"] + rows[-1]["roundtrip_ms"] / 1000
        break
    time.sleep(1)
for _ in range(3):
    call("open-probe", t_stopped)
    time.sleep(1)

t_start = time.time()
subprocess.run(["docker", "compose", "start", "ai-inference"], cwd=ROOT, capture_output=True)
print(f"start command took {time.time() - t_start:.1f}s")
t_healthy = t_closed = first_ok = None
while time.time() - t_start < 600:
    if t_healthy is None and health().endswith("healthy") and "unhealthy" not in health():
        t_healthy = time.time() - t_start
    status, st = call("recovering", t_start)
    if status == 201 and first_ok is None:
        first_ok = rows[-1]["t_s"]
    if st == "closed":
        t_closed = rows[-1]["t_s"] + rows[-1]["roundtrip_ms"] / 1000
        break
    time.sleep(2)

with open(sys.argv[1], "w", newline="", encoding="utf-8") as f:
    w = csv.DictWriter(f, fieldnames=list(rows[0]))
    w.writeheader()
    w.writerows(rows)
print(f"SUMMARY stop_cmd={t_stopped - t_stop:.1f}s time_to_open={t_open}s calls_until_open={sum(1 for r in rows if r['phase']=='ai-down')} "
      f"container_healthy_after_start={t_healthy}s first_201={first_ok}s time_to_closed={t_closed}s")
