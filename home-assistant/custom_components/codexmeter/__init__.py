"""CodexMeter local push integration."""

import asyncio
import base64
from datetime import timedelta
import logging
from pathlib import Path
import time

import voluptuous as vol
from homeassistant.config_entries import SOURCE_IMPORT
from homeassistant.const import Platform
from homeassistant.core import callback
from homeassistant.exceptions import ConfigEntryNotReady
from homeassistant.helpers.event import async_track_time_interval
from homeassistant.helpers.storage import Store
from homeassistant.helpers.update_coordinator import DataUpdateCoordinator

from .insights import advance, metrics, write_metrics
from .protocol import PORT, fresh, receive

DOMAIN = "codexmeter"
EXPORT = "export_metrics"
LOGGER = logging.getLogger(__name__)
PLATFORMS = [Platform.SENSOR, Platform.BINARY_SENSOR]
CONFIG_SCHEMA = vol.Schema(
    {DOMAIN: vol.Schema({vol.Optional("host"): str, vol.Optional(EXPORT): bool})},
    extra=vol.ALLOW_EXTRA,
)


async def async_setup(hass, config):
    """Allow a one-time local installation from configuration.yaml."""
    options = config.get(DOMAIN, {})
    hass.data[DOMAIN] = options.get(EXPORT, False)
    if "host" in options and not hass.config_entries.async_entries(DOMAIN):
        hass.async_create_task(hass.config_entries.flow.async_init(
            DOMAIN, context={"source": SOURCE_IMPORT}, data={"host": options["host"]}
        ))
    return True


async def async_setup_entry(hass, entry):
    coordinator = DataUpdateCoordinator(hass, LOGGER, name=DOMAIN)
    coordinator.async_set_updated_data({})
    key = base64.urlsafe_b64decode(entry.data["key"] + "=")
    store = Store(hass, 1, f"{DOMAIN}.{entry.entry_id}", atomic_writes=True)
    history = await store.async_load() or {}

    @callback
    def publish(rows):
        now = int(time.time() * 1000)
        coordinator.async_set_updated_data(rows)
        for window, row in rows.items():
            if event := advance(history, window, row, now):
                hass.bus.async_fire(f"{DOMAIN}_{event}", {
                    "name": " ".join(window), "remaining": row["remaining"],
                    "reset": row["reset"] / 1000,
                    "depletion": (row.get("depletion") or 0) / 1000,
                })
        store.async_delay_save(lambda: history, 1)

    async def handle(reader, writer):
        await receive(reader, writer, key, publish)

    try:
        server = await asyncio.start_server(handle, entry.data["host"], PORT, limit=8192)
    except OSError as exc:
        raise ConfigEntryNotReady("Check the LAN address and TCP port 38472") from exc

    @callback
    def expire(_now):
        now = int(time.time() * 1000)
        coordinator.async_set_updated_data({
            key: row for key, row in coordinator.data.items() if fresh(row, now)
        })

    entry.runtime_data = coordinator
    entry.async_on_unload(server.close)
    if hass.data.get(DOMAIN):
        _start_export(hass, entry, coordinator)
    entry.async_on_unload(async_track_time_interval(hass, expire, timedelta(seconds=30)))
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    return True


def _start_export(hass, entry, coordinator):
    directory = Path(hass.config.path("codexmeter_metrics"))
    last = None
    lock = asyncio.Lock()

    async def save(text):
        nonlocal last
        async with lock:
            try:
                await hass.async_add_executor_job(write_metrics, directory, text)
            except OSError:
                last = None
                LOGGER.exception("Unable to update CodexMeter metrics")

    @callback
    def export():
        nonlocal last
        text = metrics(coordinator.data, int(time.time() * 1000))
        if text != last:
            last = text
            entry.async_create_task(hass, save(text), "CodexMeter metrics")

    entry.async_on_unload(coordinator.async_add_listener(export))
    export()


async def async_unload_entry(hass, entry):
    if not await hass.config_entries.async_unload_platforms(entry, PLATFORMS):
        return False
    entry.runtime_data.async_set_updated_data({})
    return True


async def async_remove_entry(hass, entry):
    await Store(hass, 1, f"{DOMAIN}.{entry.entry_id}").async_remove()
