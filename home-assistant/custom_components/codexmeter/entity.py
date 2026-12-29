"""Discover only the quota windows advertised by the paired phone."""

from homeassistant.core import callback
from homeassistant.helpers.entity import DeviceInfo
from homeassistant.helpers.update_coordinator import CoordinatorEntity

from . import DOMAIN


def discover(entry, add, factory):
    coordinator = entry.runtime_data
    known = set()

    @callback
    def add_windows():
        new = set(coordinator.data) - known
        if new:
            known.update(new)
            add([entity for key in sorted(new) for entity in factory(key)])

    entry.async_on_unload(coordinator.async_add_listener(add_windows))
    add_windows()


class MeterEntity(CoordinatorEntity):
    _attr_has_entity_name = True

    def __init__(self, entry, key, field, label):
        super().__init__(entry.runtime_data)
        self.window = key
        self.field = field
        self._attr_unique_id = "_".join((entry.entry_id, *key, field))
        self._attr_name = f"{key[0]} {key[1]} {label}"
        self._attr_device_info = DeviceInfo(
            identifiers={(DOMAIN, entry.entry_id)}, name="CodexMeter"
        )

    @property
    def available(self):
        return super().available and self.window in self.coordinator.data

    @property
    def row(self):
        return self.coordinator.data.get(self.window, {})
