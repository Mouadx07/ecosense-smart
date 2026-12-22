"""Ingestion load: replays Jena rows (timestamps shifted -20 years, so every batch is new) through the gateway
with N concurrent sensor clients. Steps through concurrency levels, samples Kafka consumer lag.
Usage: load.py <out-prefix> <levels comma> <seconds per level> [start-row]"""
import csv, json, queue, re, statistics, subprocess, sys, threading, time, urllib.request
from datetime import timedelta
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[4] / "tools" / "simulator"))
import simulate as sim  # noqa: E402
import kc  # noqa: E402

ROOT = str(Path(__file__).resolve().parents[4])
prefix = sys.argv[1]
levels = [int(x) for x in sys.argv[2].split(",")]
per_level = float(sys.argv[3])
start_row = int(sys.argv[4]) if len(sys.argv) > 4 else 0

d = sim.DATASETS["jena"]
meta = sim.load_metadata(d, sim.ROOT / "models")
features = meta["features"]
rows = list(sim.read_hourly_rows("jena", sim.ROOT / "data" / d.csv_file, features))[start_row:]
work = queue.Queue()
for r in rows:
    r.timestamp = r.timestamp - timedelta(days=365 * 20 + 5)
    work.put(r)

token = {"v": kc.client_token("ecosense-simulator", "SIMULATOR_CLIENT_SECRET"), "at": time.time()}
lock = threading.Lock()
results = []  # (t_done, latency_ms, status, accepted)
stop_level = threading.Event()
stop_all = threading.Event()


def tok():
    with lock:
        if time.time() - token["at"] > 200:
            token["v"] = kc.client_token("ecosense-simulator", "SIMULATOR_CLIENT_SECRET")
            token["at"] = time.time()
        return token["v"]


def worker():
    while not stop_level.is_set():
        try:
            r = work.get_nowait()
        except queue.Empty:
            return
        batch = sim.build_batch(d, features, r)
        t0 = time.time()
        status, body = kc.call("POST", "http://localhost:8080/api/observations", tok(), batch, timeout=30)
        t1 = time.time()
        acc = body.get("accepted", 0) if isinstance(body, dict) else 0
        with lock:
            results.append((t1, (t1 - t0) * 1000, status, acc))


lag_samples = []  # (t, group, topic, lag)


def lag_sampler():
    while not stop_all.is_set():
        t = time.time()
        out = subprocess.run(["docker", "compose", "exec", "-T", "kafka", "kafka-consumer-groups", "--bootstrap-server",
                              "localhost:9092", "--describe", "--all-groups"], cwd=ROOT, capture_output=True, text=True).stdout
        agg = {}
        for line in out.splitlines():
            p = line.split()
            if len(p) >= 6 and p[1] in ("observation.ingested", "prediction.created") and p[5].isdigit():
                agg[(p[0], p[1])] = agg.get((p[0], p[1]), 0) + int(p[5])
        for (g, tp), lag in agg.items():
            lag_samples.append((round(t, 2), g, tp, lag))
        time.sleep(1)


def pct(v, p):
    v = sorted(v)
    if not v:
        return None
    k = (len(v) - 1) * p / 100
    lo, hi = int(k), min(int(k) + 1, len(v) - 1)
    return round(v[lo] + (v[hi] - v[lo]) * (k - lo), 1)


if __name__ == "__main__":
    threading.Thread(target=lag_sampler, daemon=True).start()
    summary = []
    t_begin = time.time()
    for n in levels:
        stop_level.clear()
        ts = time.time()
        threads = [threading.Thread(target=worker) for _ in range(n)]
        for th in threads:
            th.start()
        time.sleep(per_level)
        stop_level.set()
        for th in threads:
            th.join()
        te = time.time()
        # steady window: drop the first 3 s of each level
        win = [r for r in results if ts + 3 <= r[0] <= te]
        ok = [r for r in win if r[2] == 201]
        dur = te - (ts + 3)
        lags = [s[3] for s in lag_samples if ts <= s[0] <= te]
        row = {"clients": n, "window_s": round(dur, 1), "batches_ok": len(ok), "errors": len(win) - len(ok),
               "batches_per_s": round(len(ok) / dur, 1), "measurements_per_s": round(sum(r[3] for r in ok) / dur, 1),
               "post_p50_ms": pct([r[1] for r in ok], 50), "post_p95_ms": pct([r[1] for r in ok], 95),
               "max_lag_any_group": max(lags) if lags else None}
        summary.append(row)
        print(row, flush=True)
        time.sleep(5)
    stop_all.set()
    with open(prefix + "-levels.csv", "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(summary[0]))
        w.writeheader()
        w.writerows(summary)
    with open(prefix + "-lag.csv", "w", newline="") as f:
        w = csv.writer(f)
        w.writerow(["t_rel_s", "group", "topic", "lag"])
        for s in lag_samples:
            w.writerow([round(s[0] - t_begin, 1), s[1], s[2], s[3]])
    print("rows left:", work.qsize())
