"""Exports the current SonarQube measures of every EcoSense unit to a CSV file.

Usage: python infra/sonarqube/export_metrics.py docs/report/evidence/cicd/sonar-metrics.csv
"""
import base64
import csv
import json
import os
import sys
import urllib.parse
import urllib.request
from pathlib import Path

SONAR_URL = os.environ.get("SONAR_URL", "http://localhost:9999")
ENV_FILE = Path(__file__).resolve().parent.parent / "jenkins" / ".env"
UNITS = ["config-server", "observation-service", "prediction-service", "environment-alert-service",
         "api-gateway", "ai-inference", "frontend", "simulator"]
OVERALL = ["ncloc", "coverage", "bugs", "code_smells", "security_hotspots",
           "duplicated_lines_density", "reliability_rating", "security_rating", "sqale_rating"]
# reviewed findings leave the SonarQube count, so they are exported next to the open ones
VULNERABILITIES = ["vulnerabilities_reported", "vulnerabilities_false_positive", "vulnerabilities_accepted",
                   "vulnerabilities_open"]
NEW_CODE = ["new_lines", "new_coverage", "new_violations", "new_duplicated_lines_density"]


def admin_password():
    for line in ENV_FILE.read_text(encoding="utf-8").splitlines():
        if line.startswith("SONAR_ADMIN_PASSWORD="):
            return line.split("=", 1)[1].strip()
    sys.exit(f"SONAR_ADMIN_PASSWORD not found in {ENV_FILE}")


def get(path, password, **params):
    request = urllib.request.Request(f"{SONAR_URL}/api/{path}?{urllib.parse.urlencode(params)}")
    credentials = base64.b64encode(f"admin:{password}".encode()).decode()
    request.add_header("Authorization", f"Basic {credentials}")
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def vulnerabilities(key, password):
    def count(statuses):
        return get("issues/search", password, components=key, types="VULNERABILITY",
                   issueStatuses=statuses, ps=1)["total"]

    false_positive, accepted, still_open = count("FALSE_POSITIVE"), count("ACCEPTED"), count("OPEN,CONFIRMED")
    return dict(zip(VULNERABILITIES,
                    [false_positive + accepted + still_open, false_positive, accepted, still_open]))


def row(unit, password):
    key = f"ecosense-{unit}"
    measures = get("measures/component", password, component=key, metricKeys=",".join(OVERALL + NEW_CODE))
    values = {}
    for measure in measures["component"]["measures"]:
        value = measure.get("value", measure.get("period", {}).get("value", ""))
        if measure["metric"].endswith("_rating"):
            value = "ABCDE"[int(float(value)) - 1]
        values[measure["metric"]] = value
    gate = get("qualitygates/project_status", password, projectKey=key)["projectStatus"]["status"]
    analyses = get("project_analyses/search", password, project=key, ps=1)["analyses"]
    last = analyses[0] if analyses else {}
    return {"project": key, "quality_gate": gate, **{m: values.get(m, "") for m in OVERALL},
            **vulnerabilities(key, password), **{m: values.get(m, "") for m in NEW_CODE},
            "last_analysis": last.get("date", ""), "revision": last.get("revision", "")[:7]}


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    password = admin_password()
    rows = [row(unit, password) for unit in UNITS]
    total = {"project": "TOTAL", **{v: sum(r[v] for r in rows) for v in VULNERABILITIES}}
    with open(sys.argv[1], "w", newline="", encoding="utf-8") as output:
        writer = csv.DictWriter(output, fieldnames=rows[0].keys(), lineterminator="\n")
        writer.writeheader()
        writer.writerows([*rows, total])


if __name__ == "__main__":
    main()
