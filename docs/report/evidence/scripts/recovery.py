"""Recovery of environment-alert-service.
A) crash during load: docker kill (SIGKILL) while the load generator posts at a sustainable rate; measure
   restart, lag, replayed events, duplicates skipped, alert integrity.
B) forced replay: stop the service, rewind its observation.ingested offset by N, start; every replayed event
   must be skipped as a duplicate and no alert created.
Usage: recovery.py <out.json> <load-start-row>"""
from pathlib import Path
import json, re, subprocess, sys, threading, time

ROOT = str(Path(__file__).resolve().parents[4])
SCR = str(Path(__file__).resolve().parent)
C = "ecosense-environment-alert-service-1"
env = dict(l.split("=", 1) for l in open(ROOT + "/.env", encoding="utf-8").read().splitlines() if "=" in l and not l.startswith("#"))
res = {}


def sh(args, **kw):
    return subprocess.run(args, cwd=ROOT, capture_output=True, text=True, **kw).stdout


def offsets():
    out = sh(["docker", "compose", "exec", "-T", "kafka", "kafka-consumer-groups", "--bootstrap-server", "localhost:9092",
              "--describe", "--group", "alert-service"])
    d = {}
    for line in out.splitlines():
        p = line.split()
        if len(p) >= 6 and p[1] in ("observation.ingested", "prediction.created") and p[2] == "0":
            d[p[1]] = {"committed": None if p[3] == "-" else int(p[3]), "end": int(p[4]),
                       "lag": None if p[5] == "-" else int(p[5])}
    return d


def dup_counter():
    try:
        txt = sh(["curl", "-s", "--max-time", "2", "http://localhost:8083/actuator/prometheus"])
    except Exception:
        return None
    m = {t: float(v) for t, v in re.findall(r'ecosense_kafka_duplicates_total\{[^}]*topic="([^"]+)"[^}]*\} (\S+)', txt)}
    return m or None


def mongo(js):
    out = sh(["docker", "compose", "exec", "-T", "mongo", "mongosh", "--quiet", "-u", env["ALERT_DB_USER"], "-p",
              env["ALERT_DB_PASSWORD"], "--authenticationDatabase", "admin", env.get("ALERT_DB_NAME", "alert_db"),
              "--eval", js])
    return out.strip()


INTEGRITY = ('JSON.stringify({alerts: db.alerts.countDocuments(), processed: db.processed_events.countDocuments(), '
             'dupAlerts: db.alerts.aggregate([{$group: {_id: {s: "$sensorId", v: "$variableCode", t: "$type", '
             'o: "$source", e: "$eventTime"}, n: {$sum: 1}}}, {$match: {n: {$gt: 1}}}, {$count: "c"}]).toArray()})')


def state():
    return sh(["docker", "inspect", "-f", "{{.State.Status}}|{{if .State.Health}}{{.State.Health.Status}}{{end}}|"
               "{{.RestartCount}}|{{.State.StartedAt}}", C]).strip()


def wait_drained(t_ref, label, timeout=900):
    samples = []
    while time.time() - t_ref < timeout:
        o = offsets().get("observation.ingested")
        if o:
            samples.append((round(time.time() - t_ref, 1), o["lag"], o["committed"]))
            if o["lag"] == 0 and not load_running():
                return samples
        time.sleep(2)
    return samples


load_proc = None


def load_running():
    return load_proc is not None and load_proc.poll() is None


# ---------- A: crash during load ----------
start_row = sys.argv[2]
res["A_before"] = {"integrity": mongo(INTEGRITY), "offsets": offsets(), "dups": dup_counter()}
load_proc = subprocess.Popen([sys.executable, "-u", SCR + "/load.py", SCR + "/recovery-load", "1", "120", start_row],
                             cwd=SCR, stdout=open(SCR + "/recovery-load.log", "w"), stderr=subprocess.STDOUT)
time.sleep(30)
pre = offsets()
t_kill = time.time()
sh(["docker", "kill", C])
timeline = []
manual_start = None
t_healthy = None
while time.time() - t_kill < 300:
    s = state()
    timeline.append((round(time.time() - t_kill, 1), s))
    status, health = s.split("|")[0], s.split("|")[1]
    if status == "exited" and manual_start is None and time.time() - t_kill > 5:
        manual_start = round(time.time() - t_kill, 1)
        sh(["docker", "compose", "start", "environment-alert-service"])
    if status == "running" and health == "healthy":
        t_healthy = round(time.time() - t_kill, 1)
        break
    time.sleep(0.5)
lag_samples = wait_drained(t_kill, "A")
load_proc.wait()
res["A"] = {"offsets_at_kill": pre, "manual_start_after_s": manual_start, "healthy_after_kill_s": t_healthy,
            "state_timeline": timeline[::4] + timeline[-1:], "lag_samples": lag_samples,
            "peak_lag": max((l for _, l, _ in lag_samples if l is not None), default=None),
            "drained_after_kill_s": lag_samples[-1][0] if lag_samples and lag_samples[-1][1] == 0 else None,
            "offsets_after": offsets(), "dups_after": dup_counter(), "integrity_after": mongo(INTEGRITY),
            "load_log_tail": open(SCR + "/recovery-load.log").read().splitlines()[-3:]}
print(json.dumps(res["A"], indent=1, default=str)[:3000], flush=True)

# ---------- B: forced replay ----------
N = 500
time.sleep(5)
before = {"integrity": mongo(INTEGRITY), "offsets": offsets()}
sh(["docker", "compose", "stop", "environment-alert-service"])
reset = sh(["docker", "compose", "exec", "-T", "kafka", "kafka-consumer-groups", "--bootstrap-server", "localhost:9092",
            "--group", "alert-service", "--topic", "observation.ingested:0", "--reset-offsets", "--shift-by", str(-N),
            "--execute"])
t_start = time.time()
sh(["docker", "compose", "start", "environment-alert-service"])
while time.time() - t_start < 300 and not state().startswith("running|healthy"):
    time.sleep(0.5)
t_h = round(time.time() - t_start, 1)
samples = wait_drained(t_start, "B")
time.sleep(3)
res["B"] = {"rewound_events": N, "reset_output": reset.strip().splitlines()[-2:], "before": before,
            "healthy_after_start_s": t_h, "drained_after_start_s": samples[-1][0] if samples else None,
            "lag_samples": samples, "dups_after": dup_counter(), "integrity_after": mongo(INTEGRITY),
            "offsets_after": offsets()}
print(json.dumps(res["B"], indent=1, default=str)[:3000], flush=True)
json.dump(res, open(sys.argv[1], "w"), indent=1, default=str)
