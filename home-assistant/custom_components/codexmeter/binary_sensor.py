"""Per-window early warning sensor."""

from homeassistant.components.binary_sensor import BinarySensorDeviceClass, BinarySensorEntity

from .entity import MeterEntity, discover


async def async_setup_entry(hass, entry, async_add_entities):
    discover(entry, async_add_entities, lambda key: [
        Risk(entry, key, "risk", "depletion risk")
    ])


class Risk(MeterEntity, BinarySensorEntity):
    _attr_device_class = BinarySensorDeviceClass.PROBLEM

    @property
    def is_on(self):
        if self.row.get("hourly") is None:
            return None
        return self.row["risk"]
