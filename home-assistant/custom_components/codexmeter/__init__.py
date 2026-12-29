"""CodexMeter local push integration."""

import asyncio
import base64
from datetime import timedelta
import logging
import time

import voluptuous as vol
from homeassistant.config_entries import SOURCE_IMPORT
from homeassistant.const import Platform
from homeassistant.core import callback
from homeassistant.exceptions import ConfigEntryNotReady
from homeassistant.helpers.event import async_track_time_interval
from homeassistant.helpers.update_coordinator import DataUpdateCoordinator

from .protocol import PORT, fresh, receive

DOMAIN = "codexmeter"
PLATFORMS = [Platform.SENSOR, Platform.BINARY_SENSOR]
CONFIG_SCHEMA = vol.Schema(
    {DOMAIN: vol.Schema({vol.Required("host"): str})}, extra=vol.ALLOW_EXTRA
)


async def async_setup(hass, config):
    """Allow a one-time local installation from configuration.yaml."""
    if DOMAIN in config and not hass.config_entries.async_entries(DOMAIN):
        hass.async_create_task(hass.config_entries.flow.async_init(
            DOMAIN, context={"source": SOURCE_IMPORT}, data=config[DOMAIN]
        ))
    return True


async def async_setup_entry(hass, entry):
    coordinator = DataUpdateCoordinator(hass, logging.getLogger(__name__), name=DOMAIN)
    coordinator.async_set_updated_data({})
    key = base64.urlsafe_b64decode(entry.data["key"] + "=")

    async def handle(reader, writer):
        await receive(reader, writer, key, coordinator.async_set_updated_data)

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
    entry.async_on_unload(async_track_time_interval(hass, expire, timedelta(seconds=30)))
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    return True


async def async_unload_entry(hass, entry):
    return await hass.config_entries.async_unload_platforms(entry, PLATFORMS)
