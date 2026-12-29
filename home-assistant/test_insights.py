"""Regression tests for the Home Assistant event stream and textfile collector."""

import json
from pathlib import Path
import runpy
import sys
import tempfile
import types
import unittest

package = sys.modules["meter_test"] = types.ModuleType("meter_test")
package.__path__ = [str(Path(__file__).parent / "custom_components" / "codexmeter")]
from meter_test.insights import advance, metrics, write_metrics

KEY = ("Codex", "Weekly")
BASE = dict(remaining=45, updated=100000, reset=300000, risk=True,
            hourly=1.125, depletion=200000)


class InsightsTests(unittest.TestCase):
    def setUp(self):
        self.history = {}

    def update(self, **changes):
        return advance(self.history, KEY, dict(BASE, **changes), 110000)

    def test_risk_once_even_after_recovery_restart_and_late_packet(self):
        self.assertEqual(self.update(), "depletion_risk")
        self.assertIsNone(self.update(updated=120000, risk=False))
        self.history = json.loads(json.dumps(self.history))
        self.assertIsNone(self.update(updated=130000))
        self.assertIsNone(self.update(updated=90000, reset=140000))
        self.assertIsNone(self.update(updated=150000, reset=301000))

    def test_confirm_refill_after_boundary_then_allow_new_warning(self):
        self.update()
        self.assertEqual(self.update(updated=305000, reset=550000, remaining=98,
                                     risk=False, hourly=None), "reset")
        self.assertIsNone(self.update(updated=305000, reset=550000, remaining=98))
        self.assertEqual(self.update(updated=315000, reset=550000, depletion=440000),
                         "depletion_risk")

    def test_no_false_reset_for_sliding_horizon_or_missing_readings(self):
        for updated in [100000, 140000, 180000, 220000, 260000, 315000, 410000]:
            self.assertIsNone(self.update(updated=updated, reset=updated + 200000,
                                          risk=False, remaining=100))
        self.assertIsNone(self.update(updated=700000, reset=900000, remaining=90, risk=False))
        self.assertIsNone(self.update(updated=750000, reset=None))

    def test_forecast_absent_and_zero_are_distinct(self):
        rows = {KEY: BASE, ("Antigravity", "Gemini 5h"):
                dict(BASE, hourly=None, depletion=None, risk=False, remaining=0)}
        text = metrics(rows, 110000)
        self.assertIn('codexmeter_remaining_percent{provider="Antigravity",window="Gemini 5h"} 0', text)
        self.assertIn('codexmeter_burn_percent_per_hour{provider="Codex",window="Weekly"} 1.125', text)
        self.assertEqual(text.count("codexmeter_depletion_risk{"), 1)
        self.assertNotIn("depletion_timestamp_seconds{", metrics(rows, 210000))
        self.assertNotIn("remaining_percent{", metrics(rows, 300000))
        self.assertNotIn("remaining_percent{", metrics({KEY:dict(BASE, reset=None)}, 2000000))

    def test_textfile_replaces_instead_of_appending(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp) / "codexmeter_metrics"
            write_metrics(directory, metrics({KEY: BASE}, 100000))
            write_metrics(directory, "")
            self.assertEqual(list(directory.iterdir()), [directory / "codexmeter.prom"])
            self.assertEqual((directory / "codexmeter.prom").read_text(), "")

    def test_separate_windows_and_expired_prediction(self):
        self.assertEqual(self.update(), "depletion_risk")
        other = ("Antigravity", "Gemini Weekly")
        self.assertIsNone(advance(self.history, other, BASE, 201000))
        self.assertEqual(advance(self.history, other, dict(BASE, updated=210000,
                         depletion=260000), 211000), "depletion_risk")

    def test_dashboard_scopes_each_query_and_masks_expired_samples(self):
        build = runpy.run_path(str(Path(__file__).parent / "monitoring" / "grafana.py"))["build"]
        dashboard = json.loads(json.dumps(build("test-source")))
        panels = dashboard["panels"]
        self.assertEqual(len({panel["id"] for panel in panels}), 10)
        for panel in panels:
            self.assertEqual(panel["datasource"]["uid"], "test-source")
            target, = panel["targets"]
            self.assertEqual(target["datasource"], panel["datasource"])
            self.assertIn("codexmeter_valid_until_seconds > time()", target["expr"])
            self.assertEqual(target["range"], panel["type"] == "timeseries")
