"""Authenticated quota snapshots from the paired Android app."""

import asyncio
import json
import math
import secrets
import time

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

PORT = 38472
STALE_MS = 30 * 60 * 1000
WINDOWS = {
    "Codex": {"5h", "Weekly"},
    "Antigravity": {
        f"{model} {period}"
        for model in ("Gemini", "Pro", "Flash")
        for period in ("5h", "Weekly")
    },
}


def parse_rows(data, now):
    """Validate one complete snapshot before replacing the previous one."""
    rows = json.loads(data)
    if not isinstance(rows, list) or len(rows) > 8:
        raise ValueError("Invalid snapshot")
    result = {}
    for row in rows:
        if not isinstance(row, dict):
            raise ValueError("Invalid row")
        key = (row["provider"], row["window"])
        if key[1] not in WINDOWS[key[0]] or key in result:
            raise ValueError("Invalid window")
        if type(row["remaining"]) is not int or not 0 <= row["remaining"] <= 100:
            raise ValueError("Invalid balance")
        if type(row["risk"]) is not bool:
            raise ValueError("Invalid risk flag")
        rate = row.get("hourly")
        if rate is not None and (type(rate) not in (int, float) or not 0 <= rate <= 200):
            raise ValueError("Invalid rate")
        for field in ("updated", "reset", "depletion"):
            value = row.get(field)
            if value is not None and (type(value) is not int or not 0 < value < 32503680000000):
                raise ValueError("Invalid timestamp")
        if row["updated"] > now + 60000:
            raise ValueError("Clock mismatch")
        if fresh(row, now):
            result[key] = row
    return result


def fresh(row, now):
    return now - row["updated"] < STALE_MS and (row.get("reset") or math.inf) > now


async def receive(reader, writer, key, publish):
    """Bind the encrypted update and acknowledgement to this connection."""
    try:
        async with asyncio.timeout(8):
            challenge = secrets.token_bytes(32)
            writer.write(challenge)
            await writer.drain()
            size = int.from_bytes(await reader.readexactly(4), "big")
            if not 28 <= size <= 8192:
                return
            data = await reader.readexactly(size)
            cipher = AESGCM(key)
            raw = cipher.decrypt(data[:12], data[12:], challenge)
            publish(parse_rows(raw, int(time.time() * 1000)))
            nonce = secrets.token_bytes(12)
            writer.write(nonce + cipher.encrypt(nonce, b"OK", challenge))
            await writer.drain()
    except (InvalidTag, OSError, EOFError, ValueError, KeyError, TypeError):
        # Leave the last valid snapshot intact on bad pairing or interrupted sends.
        pass
    finally:
        writer.close()
