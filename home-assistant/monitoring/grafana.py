"""Build a provisionable Grafana dashboard for an existing Prometheus data source."""

import argparse
import json
from pathlib import Path

SERIES = "{{provider}} · {{window}}"
CURRENT = " and (codexmeter_valid_until_seconds > time())"
COLORS = {"Codex · Weekly": "blue", "Antigravity · Gemini 5h": "orange",
          "Antigravity · Gemini Weekly": "green"}


def build(uid):
    source = {"type": "prometheus", "uid": uid}
    panels = []

    def panel(kind, title, grid, expr, unit, description, *, decimals=1,
              legend=SERIES, maximum=None, thresholds=None, no_value="No fresh data"):
        instant = kind in ("gauge", "stat")
        defaults = {"unit": unit, "decimals": decimals, "min": 0, "noValue": no_value,
                    "color": {"mode": "thresholds" if thresholds else "palette-classic"}}
        if maximum:
            defaults["max"] = maximum
        if thresholds:
            defaults["thresholds"] = {"mode": "absolute", "steps": [
                {"value": v, "color": c} for v, c in thresholds]}
        overrides = [] if thresholds else [
            {"matcher": {"id": "byName", "options": name},
             "properties": [{"id": "color", "value": {"mode": "fixed", "fixedColor": color}}]}
            for name, color in COLORS.items()]
        if instant:
            options = {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                       "orientation": "auto", "textMode": "value_and_name", "graphMode": "none",
                       "colorMode": "value", "showThresholdLabels": False, "showThresholdMarkers": True}
        else:
            defaults["custom"] = {"drawStyle": "line", "lineWidth": 2, "fillOpacity": 9,
                                  "lineInterpolation": "stepAfter", "showPoints": "never",
                                  "spanNulls": False, "axisCenteredZero": False}
            options = {"legend": {"showLegend": True, "displayMode": "table",
                                  "placement": "bottom", "calcs": ["lastNotNull"]},
                       "tooltip": {"mode": "multi", "sort": "desc"}}
        panels.append({
            "id": len(panels) + 1, "title": title, "type": kind, "description": description,
            "gridPos": dict(zip(("x", "y", "w", "h"), grid)), "datasource": source,
            "targets": [{"refId": "A", "datasource": source, "expr": expr + CURRENT,
                         "legendFormat": legend, "instant": instant, "range": not instant,
                         "editorMode": "code", "interval": "1m"}],
            "fieldConfig": {"defaults": defaults, "overrides": overrides}, "options": options,
        })

    for pos, (provider, window) in enumerate([
        ("Codex", "Weekly"), ("Antigravity", "Gemini 5h"), ("Antigravity", "Gemini Weekly")
    ]):
        selector = f'{{provider="{provider}",window="{window}"}}'
        panel("gauge", f"{provider} · {window}", (8 * pos, 0, 8, 6),
              "codexmeter_remaining_percent" + selector, "percent",
              "Remaining allowance. Yellow at 30% and red at 10%.", decimals=0, legend="Remaining",
              maximum=100, thresholds=[(None, "red"), (11, "yellow"), (31, "green")])

    panel("timeseries", "Allowance remaining", (0, 6, 14, 9),
          "codexmeter_remaining_percent", "percent",
          "The line rises when the allowance refills. Gaps indicate missing or expired readings.",
          maximum=100, decimals=0)
    panel("timeseries", "Usage pace", (14, 6, 10, 9),
          "codexmeter_burn_percent_per_hour", "suffix: pts/h",
          "Percentage points per hour for all windows. Divide remaining points by pace for hours left.",
          decimals=2, no_value="Gathering history")
    panel("stat", "Time until reset", (0, 15, 9, 6),
          "(codexmeter_reset_timestamp_seconds - time())", "dtdurations",
          "Time to the provider's next reported reset.")
    panel("stat", "Projected time to empty", (9, 15, 8, 6),
          "((codexmeter_depletion_timestamp_seconds - time()) > 0)", "dtdurations",
          "Appears only if a forecast points to depletion before reset. A missing forecast is not a guarantee.",
          no_value="No active projection")
    panel("stat", "Age of readings", (17, 15, 7, 6),
          "clamp_min(time() - codexmeter_reading_timestamp_seconds, 0)", "dtdurations",
          "Time since the phone fetched each reading. Data expires after 30 minutes.",
          thresholds=[(None, "green"), (1200, "orange"), (1620, "red")])
    panel("timeseries", "Hours short of reset", (0, 21, 12, 8),
          "((codexmeter_reset_timestamp_seconds - (codexmeter_depletion_timestamp_seconds > time())) / 3600)",
          "h", "Expected gap between depletion and refill at the measured pace.",
          no_value="No projected shortfall")
    panel("timeseries", "Sustainable pace until reset", (12, 21, 12, 8),
          "(codexmeter_remaining_percent * 3600 / ((codexmeter_reset_timestamp_seconds - time()) > 0))",
          "suffix: pts/h", "Remaining points divided by hours until reset. Compare with your usage pace.",
          decimals=2)
    return {"uid": "codexmeter-usage", "title": "CodexMeter · Usage & forecasts",
            "description": "Codex and Antigravity quotas from Home Assistant. All percentages show remaining allowance.",
            "tags": ["codexmeter", "quotas"], "timezone": "browser", "schemaVersion": 41,
            "editable": False, "version": 1, "refresh": "1m", "time": {"from": "now-24h", "to": "now"},
            "panels": panels}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("datasource_uid")
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.write_text(json.dumps(build(args.datasource_uid), indent=2) + "\n", encoding="utf-8")
