"""Prediction latency: POST /api/predictions through the gateway, sequential, for each sensor x model.
Records client round trip and the latencyMs returned (ai-inference model time). Usage: predlat.py <n> <out.csv>"""
import csv, sys, time
import kc

N = int(sys.argv[1])
OUT = sys.argv[2]
token = kc.user_token("admin")
_, sensors = kc.call("GET", "http://localhost:8080/api/sensors", token)
sensors = [s for s in sensors if s["code"] in ("AIRQ-01", "JENA-01")]
rows = []
for s in sensors:
    for model in ("GRU", "TRANSFORMER", "TRANSFORMER_MT"):
        for i in range(N + 3):
            t0 = time.perf_counter()
            status, body = kc.call("POST", "http://localhost:8080/api/predictions", token,
                                   {"sensorId": s["id"], "modelType": model})
            rt = (time.perf_counter() - t0) * 1000
            if i < 3:
                continue  # warm-up calls, not recorded
            rows.append({"sensor": s["code"], "model": model, "status": status, "roundtrip_ms": round(rt, 1),
                         "latencyMs": body.get("latencyMs") if isinstance(body, dict) else "",
                         "error": "" if status == 201 else str(body)[:200]})
with open(OUT, "w", newline="", encoding="utf-8") as f:
    w = csv.DictWriter(f, fieldnames=list(rows[0]))
    w.writeheader()
    w.writerows(rows)


def pct(v, p):
    v = sorted(v)
    k = (len(v) - 1) * p / 100
    lo, hi = int(k), min(int(k) + 1, len(v) - 1)
    return round(v[lo] + (v[hi] - v[lo]) * (k - lo), 1)


ok = [r for r in rows if r["status"] == 201]
print(f"calls={len(rows)} ok={len(ok)} statuses={sorted(set(r['status'] for r in rows))}")
print("sensor model n rt_p50 rt_p95 lat_p50 lat_p95")
for s in sensors:
    for model in ("GRU", "TRANSFORMER", "TRANSFORMER_MT"):
        g = [r for r in ok if r["sensor"] == s["code"] and r["model"] == model]
        if g:
            print(s["code"], model, len(g), pct([r["roundtrip_ms"] for r in g], 50), pct([r["roundtrip_ms"] for r in g], 95),
                  pct([r["latencyMs"] for r in g], 50), pct([r["latencyMs"] for r in g], 95))
print("ALL", len(ok), pct([r["roundtrip_ms"] for r in ok], 50), pct([r["roundtrip_ms"] for r in ok], 95),
      pct([r["latencyMs"] for r in ok], 50), pct([r["latencyMs"] for r in ok], 95))
