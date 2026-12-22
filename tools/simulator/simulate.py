"""Replay a dataset as a live sensor: one measurement batch per simulated hour."""

import argparse
import csv
import json
import math
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


@dataclass(frozen=True)
class Dataset:
    csv_file: str
    model_dir: str
    sensor_code: str
    delimiter: str
    decimal_comma: bool
    missing_codes: tuple
    # model feature name -> observation-service variable code
    variable_codes: dict


DATASETS = {
    "jena": Dataset(
        csv_file="jena_climate_2009_2016.csv",
        model_dir="jena_climate",
        sensor_code="JENA-01",
        delimiter=",",
        decimal_comma=False,
        missing_codes=(-9999.0,),
        variable_codes={
            "p (mbar)": "p",
            "T (degC)": "T",
            "rh (%)": "RH",
            "wv (m/s)": "wv",
            "sh (g/kg)": "sh",
            "rho (g/m**3)": "rho",
        },
    ),
    "airq": Dataset(
        csv_file="AirQualityUCI.csv",
        model_dir="uci_air_quality",
        sensor_code="AIRQ-01",
        delimiter=";",
        decimal_comma=True,
        missing_codes=(-200.0,),
        variable_codes={
            "CO(GT)": "CO",
            "PT08.S1(CO)": "PT08.S1",
            "C6H6(GT)": "C6H6",
            "NOx(GT)": "NOx",
            "NO2(GT)": "NO2",
            "T": "T",
            "RH": "RH",
            "AH": "AH",
        },
    ),
}

# co-episode: a real CO rise from the test period (15/03/2005 10:00, CO 2.1 -> 6.3 mg/m3 at 19:00).
# The GRU probability of exceeding the threshold at +6 h crosses tau around 12:00-13:00, so the
# EARLY_WARNING comes about 6 simulated hours before the THRESHOLD alert.
# co-breach: quiet night (08/02/2005 03:00, CO 0.4) with a 5-sigma spike one hour after the
# first forecast, so a THRESHOLD alert fires within the first minute. It comes before
# co-episode so both can be replayed in that order (forecasts use the latest rows).
SCENARIOS = {
    "co-episode": {
        "dataset": "airq",
        "episode_start": datetime(2005, 3, 15, 10, tzinfo=timezone.utc),
        "hours_after": 12,
    },
    "co-breach": {
        "dataset": "airq",
        "episode_start": datetime(2005, 2, 8, 3, tzinfo=timezone.utc),
        "hours_after": 6,
        "anomaly_hour": 1,
    },
}


@dataclass
class HourlyRow:
    timestamp: datetime
    values: dict


def load_metadata(dataset: Dataset, models_dir: Path) -> dict:
    with open(models_dir / dataset.model_dir / "gru" / "metadata.json", encoding="utf-8") as f:
        return json.load(f)


def parse_timestamp(name: str, cells: list[str]) -> datetime | None:
    try:
        if name == "jena":
            return datetime.strptime(cells[0], "%d.%m.%Y %H:%M:%S").replace(tzinfo=timezone.utc)
        return datetime.strptime(f"{cells[0]} {cells[1]}", "%d/%m/%Y %H.%M.%S").replace(tzinfo=timezone.utc)
    except (ValueError, IndexError):
        return None


def parse_value(raw: str, dataset: Dataset) -> float | None:
    raw = raw.strip()
    if not raw:
        return None
    if dataset.decimal_comma:
        raw = raw.replace(",", ".")
    try:
        value = float(raw)
    except ValueError:
        return None
    if value in dataset.missing_codes or math.isnan(value):
        return None
    return value


def read_hourly_rows(name: str, csv_path: Path, features: list[str]):
    """Yield one row per hour. Jena (10 min) keeps the HH:00:00 row, not an average."""
    dataset = DATASETS[name]
    with open(csv_path, encoding="utf-8", newline="") as f:
        reader = csv.reader(f, delimiter=dataset.delimiter)
        header = [h.strip() for h in next(reader)]
        indexes = {feature: header.index(feature) for feature in features}
        last = None
        for cells in reader:
            ts = parse_timestamp(name, cells)
            if ts is None or ts.minute or ts.second or ts == last:
                continue
            last = ts
            yield HourlyRow(ts, {feature: parse_value(cells[i], dataset) for feature, i in indexes.items()})


def select_rows(rows, start_row: int, count: int | None, start_time: datetime | None = None):
    selected = []
    for index, row in enumerate(rows):
        if start_time is not None:
            if row.timestamp < start_time:
                continue
        elif index < start_row:
            continue
        selected.append(row)
        if count is not None and len(selected) >= count:
            break
    return selected


def build_batch(dataset: Dataset, features: list[str], row: HourlyRow) -> dict:
    return {
        "sensorCode": dataset.sensor_code,
        "timestamp": row.timestamp.strftime("%Y-%m-%dT%H:%M:%SZ"),
        "values": [
            {"variableCode": dataset.variable_codes[feature], "value": row.values[feature]}
            for feature in features
        ],
    }


def inject_anomaly(row: HourlyRow, target: str, sigma: float, k: float) -> None:
    if row.values.get(target) is not None:
        row.values[target] = row.values[target] + k * sigma


class TokenProvider:
    """Client-credentials token from Keycloak, cached and renewed shortly before it expires."""

    MARGIN_SECONDS = 30

    def __init__(self, token_url: str, client_id: str, client_secret: str,
                 opener=urllib.request.urlopen, clock=time.monotonic):
        self.token_url = token_url
        self.client_id = client_id
        self.client_secret = client_secret
        self._opener = opener
        self._clock = clock
        self._token = None
        self._expires_at = 0.0

    def get(self) -> str:
        if self._token is None or self._clock() >= self._expires_at:
            form = urllib.parse.urlencode({
                "grant_type": "client_credentials",
                "client_id": self.client_id,
                "client_secret": self.client_secret,
            }).encode()
            request = urllib.request.Request(self.token_url, data=form, method="POST",
                                             headers={"Content-Type": "application/x-www-form-urlencoded"})
            with self._opener(request, timeout=10) as response:
                payload = json.loads(response.read())
            self._token = payload["access_token"]
            self._expires_at = self._clock() + max(payload.get("expires_in", 60) - self.MARGIN_SECONDS, 0)
        return self._token


def post_batch(url: str, batch: dict, token: str | None) -> dict:
    headers = {"Content-Type": "application/json", "Accept": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(url, data=json.dumps(batch).encode(), headers=headers, method="POST")
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.loads(response.read() or b"{}")


def parse_args(argv=None):
    parser = argparse.ArgumentParser(description="Rejoue un jeu de données comme un capteur en temps réel.")
    parser.add_argument("--dataset", choices=DATASETS.keys())
    parser.add_argument("--scenario", choices=SCENARIOS.keys())
    parser.add_argument("--speed", type=float, default=60.0,
                        help="accélération : 60 = une heure simulée par minute, 0 = sans pause")
    parser.add_argument("--start-row", type=int, default=0, help="index de la première ligne horaire")
    parser.add_argument("--rows", type=int, help="nombre d'heures à envoyer (défaut : jusqu'à la fin)")
    parser.add_argument("--gateway", default=os.environ.get("SIM_GATEWAY", "http://localhost:8080"))
    parser.add_argument("--keycloak", default=os.environ.get("SIM_KEYCLOAK", "http://localhost:8180"),
                        help="URL de Keycloak (realm ecosense)")
    parser.add_argument("--client-id", default=os.environ.get("SIM_CLIENT_ID", "ecosense-simulator"))
    parser.add_argument("--client-secret", default=os.environ.get("SIM_CLIENT_SECRET"),
                        help="secret du client SENSOR (défaut : SIM_CLIENT_SECRET)")
    parser.add_argument("--data-dir", type=Path, default=ROOT / "data")
    parser.add_argument("--models-dir", type=Path, default=ROOT / "models")
    parser.add_argument("--inject-anomaly", action="store_true")
    parser.add_argument("--anomaly-sigma", type=float, default=5.0, help="K x residual sigma 1 h")
    parser.add_argument("--anomaly-row", type=int, help="ligne (relative au départ) à perturber, défaut 0")
    args = parser.parse_args(argv)
    if args.scenario:
        args.dataset = SCENARIOS[args.scenario]["dataset"]
        if "anomaly_hour" in SCENARIOS[args.scenario]:
            args.inject_anomaly = True
    if not args.dataset:
        parser.error("--dataset ou --scenario requis")
    return args


def token_source(args):
    """SIM_TOKEN wins when set (fixed token); otherwise client credentials against Keycloak."""
    fixed = os.environ.get("SIM_TOKEN")
    if fixed:
        return lambda: fixed
    if not args.client_secret:
        return None
    token_url = args.keycloak.rstrip("/") + "/realms/ecosense/protocol/openid-connect/token"
    return TokenProvider(token_url, args.client_id, args.client_secret).get


def run(args) -> int:
    dataset = DATASETS[args.dataset]
    meta = load_metadata(dataset, args.models_dir)
    features = meta["features"]
    rows = read_hourly_rows(args.dataset, args.data_dir / dataset.csv_file, features)

    warmup = 0
    if args.scenario:
        scenario = SCENARIOS[args.scenario]
        # enough history before the episode for the first forecast, sent without pause
        warmup = meta["input_rows_required"]
        start = scenario["episode_start"] - timedelta(hours=warmup)
        selected = select_rows(rows, 0, warmup + scenario["hours_after"] + 1, start)
        if args.anomaly_row is None and "anomaly_hour" in scenario:
            args.anomaly_row = warmup + scenario["anomaly_hour"]
    else:
        selected = select_rows(rows, args.start_row, args.rows)
    if args.anomaly_row is None:
        args.anomaly_row = 0

    if args.inject_anomaly:
        if not 0 <= args.anomaly_row < len(selected):
            print(f"--anomaly-row hors limites (0..{len(selected) - 1})", file=sys.stderr)
            return 2
        sigma = meta["outlier"]["sigma_residual_1h_validation"]
        inject_anomaly(selected[args.anomaly_row], meta["target"], sigma, args.anomaly_sigma)

    url = args.gateway.rstrip("/") + "/api/observations"
    tokens = token_source(args)
    if tokens is None:
        print("--client-secret (ou SIM_CLIENT_SECRET) requis", file=sys.stderr)
        return 2
    pause = 3600.0 / args.speed if args.speed > 0 else 0.0
    sent = 0
    for i, row in enumerate(selected):
        batch = build_batch(dataset, features, row)
        try:
            result = post_batch(url, batch, tokens())
        except urllib.error.HTTPError as e:
            print(f"{batch['timestamp']} HTTP {e.code}: {e.read().decode(errors='replace')}", file=sys.stderr)
            return 1
        except urllib.error.URLError as e:
            print(f"{url} ou Keycloak injoignable : {e.reason}", file=sys.stderr)
            return 1
        sent += 1
        marker = " (anomalie)" if args.inject_anomaly and i == args.anomaly_row else ""
        print(f"{batch['timestamp']} accepted={result.get('accepted')} flagged={result.get('flagged')}{marker}")
        if pause and warmup - 1 <= i < len(selected) - 1:
            time.sleep(pause)
    print(f"{sent} lots envoyés ({dataset.sensor_code})")
    return 0


if __name__ == "__main__":
    sys.exit(run(parse_args()))
