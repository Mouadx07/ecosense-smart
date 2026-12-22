import io
import json
import tempfile
import urllib.parse
import unittest
import unittest.mock
from datetime import datetime, timezone
from pathlib import Path

import simulate

JENA_CSV = """"Date Time","p (mbar)","T (degC)","Tpot (K)","rh (%)","wv (m/s)","sh (g/kg)","rho (g/m**3)"
01.01.2009 00:50:00,996.50,-8.05,265.38,94.40,-9999.00,1.95,1307.86
01.01.2009 01:00:00,996.62,-8.88,264.54,93.10,0.21,1.81,1312.25
01.01.2009 01:00:00,996.62,-8.88,264.54,93.10,0.21,1.81,1312.25
01.01.2009 01:10:00,996.84,-8.81,264.59,93.10,0.18,1.82,1312.18
01.01.2009 02:00:00,996.87,-9.10,264.31,92.90,-9999.00,1.77,1313.61
"""

AIRQ_CSV = """Date;Time;CO(GT);PT08.S1(CO);NMHC(GT);C6H6(GT);PT08.S2(NMHC);NOx(GT);PT08.S3(NOx);NO2(GT);PT08.S4(NO2);PT08.S5(O3);T;RH;AH;;
10/03/2004;18.00.00;2,6;1360;150;11,9;1046;166;1056;113;1692;1268;13,6;48,9;0,7578;;
10/03/2004;19.00.00;-200;1292;112;9,4;955;103;1174;92;1559;972;13,3;47,7;0,7255;;
;;;;;;;;;;;;;;;;
"""


class SimulatorTest(unittest.TestCase):
    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.models = simulate.ROOT / "models"

    def write(self, name, content):
        path = self.tmp / name
        path.write_text(content, encoding="utf-8")
        return path

    def features(self, name):
        return simulate.load_metadata(simulate.DATASETS[name], self.models)["features"]

    def test_jena_keeps_one_on_the_hour_row(self):
        rows = list(simulate.read_hourly_rows("jena", self.write("j.csv", JENA_CSV), self.features("jena")))
        self.assertEqual([r.timestamp.hour for r in rows], [1, 2])
        self.assertEqual(rows[0].values["T (degC)"], -8.88)
        self.assertIsNone(rows[1].values["wv (m/s)"])

    def test_airq_decimal_comma_and_missing_code(self):
        rows = list(simulate.read_hourly_rows("airq", self.write("a.csv", AIRQ_CSV), self.features("airq")))
        self.assertEqual(len(rows), 2)
        self.assertEqual(rows[0].values["CO(GT)"], 2.6)
        self.assertIsNone(rows[1].values["CO(GT)"])

    def test_batch_follows_model_feature_order(self):
        features = self.features("airq")
        row = next(simulate.read_hourly_rows("airq", self.write("a.csv", AIRQ_CSV), features))
        batch = simulate.build_batch(simulate.DATASETS["airq"], features, row)
        self.assertEqual(batch["sensorCode"], "AIRQ-01")
        self.assertEqual(batch["timestamp"], "2004-03-10T18:00:00Z")
        self.assertEqual([v["variableCode"] for v in batch["values"]],
                         ["CO", "PT08.S1", "C6H6", "NOx", "NO2", "T", "RH", "AH"])

    def test_select_rows_by_index_and_time(self):
        rows = list(simulate.read_hourly_rows("jena", self.write("j.csv", JENA_CSV), self.features("jena")))
        self.assertEqual(simulate.select_rows(rows, 1, 10), rows[1:])
        start = datetime(2009, 1, 1, 2, tzinfo=timezone.utc)
        self.assertEqual(simulate.select_rows(rows, 0, 1, start), rows[1:])

    def test_anomaly_adds_k_sigma_to_target(self):
        meta = simulate.load_metadata(simulate.DATASETS["airq"], self.models)
        row = simulate.HourlyRow(datetime(2005, 1, 1, tzinfo=timezone.utc), {"CO(GT)": 1.0})
        simulate.inject_anomaly(row, meta["target"], meta["outlier"]["sigma_residual_1h_validation"], 4)
        self.assertAlmostEqual(row.values["CO(GT)"], 1.0 + 4 * meta["outlier"]["sigma_residual_1h_validation"])

    def test_breach_scenario_spikes_after_warmup_without_waiting(self):
        meta = simulate.load_metadata(simulate.DATASETS["airq"], self.models)
        warmup = meta["input_rows_required"]
        start = simulate.SCENARIOS["co-breach"]["episode_start"]
        rows = [simulate.HourlyRow(start + simulate.timedelta(hours=h - warmup), {f: 1.0 for f in meta["features"]})
                for h in range(warmup + 10)]
        args = simulate.parse_args(["--scenario", "co-breach", "--speed", "360", "--client-secret", "s"])
        self.assertTrue(args.inject_anomaly)
        posted = []
        with unittest.mock.patch.object(simulate, "read_hourly_rows", return_value=iter(rows)), \
                unittest.mock.patch.object(simulate, "post_batch",
                                           side_effect=lambda url, batch, token: posted.append(batch) or {}), \
                unittest.mock.patch.object(simulate, "token_source", return_value=lambda: "t"), \
                unittest.mock.patch.object(simulate.time, "sleep") as sleep, \
                unittest.mock.patch("sys.stdout", io.StringIO()):
            self.assertEqual(simulate.run(args), 0)
        co = [b["values"][0]["value"] for b in posted]
        self.assertEqual(len(posted), warmup + 7)
        self.assertGreater(co[warmup + 1], 4.10)
        self.assertEqual(co.count(1.0), len(posted) - 1)
        self.assertEqual(sleep.call_count, 7)


    def test_token_is_cached_and_renewed_before_expiry(self):
        calls = []
        now = [0.0]

        def opener(request, timeout):
            calls.append(urllib.parse.parse_qs(request.data.decode()))
            return io.BytesIO(json.dumps({"access_token": f"t{len(calls)}", "expires_in": 300}).encode())

        provider = simulate.TokenProvider("http://kc/token", "ecosense-simulator", "secret",
                                          opener=opener, clock=lambda: now[0])
        self.assertEqual(provider.get(), "t1")
        now[0] = 200
        self.assertEqual(provider.get(), "t1")
        now[0] = 271
        self.assertEqual(provider.get(), "t2")
        self.assertEqual(calls[0]["grant_type"], ["client_credentials"])
        self.assertEqual(calls[0]["client_id"], ["ecosense-simulator"])
        self.assertEqual(calls[0]["client_secret"], ["secret"])

    def test_fixed_token_overrides_client_credentials(self):
        args = simulate.parse_args(["--dataset", "jena", "--client-secret", "s"])
        with unittest.mock.patch.dict("os.environ", {"SIM_TOKEN": "fixed"}):
            self.assertEqual(simulate.token_source(args)(), "fixed")
        with unittest.mock.patch.dict("os.environ", {}, clear=True):
            self.assertIsNone(simulate.token_source(simulate.parse_args(["--dataset", "jena"])))

if __name__ == "__main__":
    unittest.main()
