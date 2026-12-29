"""Protocol tests and an optional Android emulator interoperability check."""
import asyncio
import base64
import json
from pathlib import Path
import secrets
import sys
import time
import unittest

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

sys.path.insert(0, str(Path(__file__).parent / "custom_components" / "codexmeter"))
from protocol import PORT, STALE_MS, parse_rows, receive


class MeterTests(unittest.IsolatedAsyncioTestCase):
    def test_freshness_and_bounds(self):
        now = int(time.time() * 1000)
        row = dict(provider="Codex", window="Weekly", risk=False, remaining=50, updated=now)
        self.assertEqual(parse_rows(json.dumps([row]), now + STALE_MS), {})
        self.assertEqual(parse_rows(json.dumps([dict(row, reset=now)]), now), {})
        for change in (dict(hourly=-1), dict(remaining=101), dict(window="bogus")):
            with self.assertRaises(ValueError):
                parse_rows(json.dumps([dict(row, **change)]), now)
        with self.assertRaises(ValueError):
            parse_rows(json.dumps([row, row]), now)

    async def test_wrong_key_then_valid_then_replay(self):
        key = secrets.token_bytes(32)
        received = []
        async def handle(reader, writer):
            await receive(reader, writer, key, received.append)

        async with await asyncio.start_server(handle, "127.0.0.1", 0) as server:
            port = server.sockets[0].getsockname()[1]
            for action in ("wrong", "valid", "replay"):
                reader, writer = await asyncio.open_connection("127.0.0.1", port)
                challenge = await reader.readexactly(32)
                if action != "replay":
                    iv = secrets.token_bytes(12)
                    cipher = AESGCM(key if action == "valid" else secrets.token_bytes(32))
                    packet = iv + cipher.encrypt(iv, b"[]", challenge)
                writer.write(len(packet).to_bytes(4, "big") + packet)
                response = await reader.read()
                if action == "valid":
                    self.assertEqual(cipher.decrypt(response[:12], response[12:], challenge), b"OK")
                else:
                    self.assertEqual(response, b"")
                writer.close()
                await writer.wait_closed()
        self.assertEqual(received, [{}])


async def emulator_test(adb, serial):
    key = secrets.token_bytes(32)
    received = []
    async def handle(reader, writer):
        await receive(reader, writer, key, received.append)

    async with await asyncio.start_server(handle, "127.0.0.1", PORT):
        proc = await asyncio.create_subprocess_exec(
            adb, "-s", serial, "shell", "am", "instrument", "-w",
            "-e", "class", "com.kmnexus.codexmeter.app.HomeAssistantTest",
            "-e", "fixtureKey", base64.urlsafe_b64encode(key).decode().rstrip("="),
            "dev.viper.codexmeter.debug.test/androidx.test.runner.AndroidJUnitRunner",
            stdout=asyncio.subprocess.PIPE,
        )
        output, _ = await asyncio.wait_for(proc.communicate(), timeout=90)
        print(output.decode())
        assert b"OK (1 test)" in output
        assert len(received) == 1
        assert len(received[0]) == 2
        assert received[0]["Codex", "Weekly"]["risk"]
        assert received[0]["Antigravity", "Gemini 5h"]["remaining"] == 99


if __name__ == "__main__":
    if len(sys.argv) == 3:
        asyncio.run(emulator_test(*sys.argv[1:]))
    else:
        unittest.main()
