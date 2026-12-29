"""Quota transitions and optional node_exporter textfile output."""

import os
from tempfile import NamedTemporaryFile

from .protocol import STALE_MS, fresh


def advance(history, key, row, now):
    """Keep one checkpoint per window, including across stale gaps and restarts."""
    name = " ".join(key)
    old = history.get(name)
    reset = row.get("reset")
    updated = row["updated"]
    if not reset or (old and updated <= old["updated"]):
        return None
    crossed = old and updated >= old["reset"] and reset > old["reset"]
    warned = bool(old and not crossed and old["warned"])
    event = None
    if crossed and row["remaining"] > old["remaining"]:
        event = "reset"
    elif (not warned and row["risk"] and row.get("hourly") is not None
          and now < (row.get("depletion") or 0) < reset):
        event = "depletion_risk"
        warned = True
    history[name] = dict(updated=updated, reset=reset, remaining=row["remaining"], warned=warned)
    return event


def metrics(rows, now):
    """Export only numeric readings and the validated provider/window labels."""
    groups = {}
    for (provider, window), row in sorted(rows.items()):
        if not fresh(row, now):
            continue
        labels = f'provider="{provider}",window="{window}"'
        expiry = row["updated"] + STALE_MS
        values = {
            "remaining_percent": row["remaining"],
            "reading_timestamp_seconds": row["updated"] / 1000,
            "valid_until_seconds": min(expiry, row.get("reset") or expiry) / 1000,
        }
        if row.get("reset"):
            values["reset_timestamp_seconds"] = row["reset"] / 1000
        if row.get("hourly") is not None:
            values["burn_percent_per_hour"] = round(row["hourly"], 3)
            if not row.get("depletion") or row["depletion"] > now:
                values["depletion_risk"] = int(row["risk"])
                if row.get("depletion"):
                    values["depletion_timestamp_seconds"] = row["depletion"] / 1000
        for suffix, value in values.items():
            name = "codexmeter_" + suffix
            groups.setdefault(name, [f"# TYPE {name} gauge\n"]).append(
                f"{name}{{{labels}}} {value}\n"
            )
    return "".join(line for lines in groups.values() for line in lines)


def write_metrics(directory, text):
    """Replace the complete file between scrapes, including when all rows expire."""
    directory.mkdir(exist_ok=True)
    with NamedTemporaryFile("w", encoding="ascii", dir=directory, delete=False) as tmp:
        path = tmp.name
        try:
            tmp.write(text)
            tmp.close()
            os.chmod(path, 0o644)
            os.replace(path, directory / "codexmeter.prom")
        finally:
            if os.path.exists(path):
                os.unlink(path)
