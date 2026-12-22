"""Times `docker compose --profile all up -d` until every service is ready: healthy when it has a
healthcheck, running when it has none, exit 0 for kafka-init. Writes per-service offsets (s)."""
from pathlib import Path
import json, subprocess, sys, time

ROOT = str(Path(__file__).resolve().parents[4])
dc = ["docker", "compose", "--profile", "all"]
services = subprocess.run(dc + ["config", "--services"], cwd=ROOT, capture_output=True, text=True).stdout.split()
t0 = time.time()
proc = subprocess.Popen(dc + ["up", "-d"], cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
ready = {}
up_returned = None
while len(ready) < len(services) and time.time() - t0 < 900:
    if up_returned is None and proc.poll() is not None:
        up_returned = time.time() - t0
    out = subprocess.run(dc + ["ps", "-a", "--format", "json"], cwd=ROOT, capture_output=True, text=True).stdout
    now = time.time() - t0
    for line in out.splitlines():
        if not line.strip():
            continue
        c = json.loads(line)
        s = c["Service"]
        if s in ready:
            continue
        if s == "kafka-init":
            ok = c["State"] == "exited" and c.get("ExitCode") == 0
        elif c.get("Health"):
            ok = c["Health"] == "healthy"
        else:
            ok = c["State"] == "running"
        if ok:
            ready[s] = now
    time.sleep(0.5)
proc.wait()
with open(sys.argv[1], "a", encoding="utf-8") as f:
    f.write(f"# run at {time.strftime('%Y-%m-%d %H:%M:%S')}  up -d returned after {up_returned}s\n")
    for s, t in sorted(ready.items(), key=lambda x: x[1]):
        f.write(f"{s} {t:.1f}\n")
    missing = set(services) - set(ready)
    f.write(f"TOTAL {max(ready.values()):.1f} missing={sorted(missing)}\n")
print(open(sys.argv[1], encoding="utf-8").read())
