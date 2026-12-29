"""Per-window numeric and timestamp sensors."""

from datetime import datetime, timezone
import time

from homeassistant.components.sensor import SensorDeviceClass, SensorEntity, SensorStateClass

from .entity import MeterEntity, discover

FIELDS = {
    "remaining": "remaining",
    "hourly": "burn rate",
    "reset": "next reset",
    "depletion": "projected depletion",
    "updated": "last reading",
}


async def async_setup_entry(hass, entry, async_add_entities):
    discover(entry, async_add_entities, lambda key: [
        MeterSensor(entry, key, field, label) for field, label in FIELDS.items()
    ])


class MeterSensor(MeterEntity, SensorEntity):
    def __init__(self, entry, key, field, label):
        super().__init__(entry, key, field, label)
        if field in ("remaining", "hourly"):
            self._attr_state_class = SensorStateClass.MEASUREMENT
            self._attr_native_unit_of_measurement = "%" if field == "remaining" else "%/h"
        else:
            self._attr_device_class = SensorDeviceClass.TIMESTAMP

    @property
    def native_value(self):
        value = self.row.get(self.field)
        if value is None:
            return None
        if self.field == "hourly":
            return round(value, 3)
        if self.field == "remaining":
            return value
        if self.field == "depletion" and value <= time.time() * 1000:
            return None
        return datetime.fromtimestamp(value / 1000, timezone.utc)
