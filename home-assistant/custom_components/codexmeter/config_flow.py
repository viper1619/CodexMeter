"""Pair one phone on a private LAN."""

from ipaddress import IPv4Address, IPv4Network
import secrets

from homeassistant import config_entries
from homeassistant.components import persistent_notification
import voluptuous as vol

from . import DOMAIN


class CodexMeterFlow(config_entries.ConfigFlow, domain=DOMAIN):
    VERSION = 1

    async def async_step_import(self, user_input):
        result = await self.async_step_user(user_input)
        if result.get("step_id") != "pair":
            return self.async_abort(reason="invalid_address")
        result = await self.async_step_pair({})
        code = self._pair["host"] + ":" + self._pair["key"]
        persistent_notification.async_create(
            self.hass,
            "In CodexMeter on Android, open **Settings → Home Assistant**, "
            "paste the full private code and tap **Connect**. "
            "Dismiss this notification after pairing.\n\n`" + code + "`",
            title="Pair CodexMeter",
            notification_id="codexmeter_pair",
        )
        return result

    async def async_step_user(self, user_input=None):
        await self.async_set_unique_id(DOMAIN)
        self._abort_if_unique_id_configured()
        errors = {}
        if user_input:
            try:
                host = IPv4Address(user_input["host"].strip())
                if not any(host in IPv4Network(net) for net in ("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16")):
                    raise ValueError
            except ValueError:
                errors["host"] = "invalid_address"
            else:
                self._pair = {"host": str(host), "key": secrets.token_urlsafe(32)}
                return await self.async_step_pair()
        return self.async_show_form(
            step_id="user", data_schema=vol.Schema({vol.Required("host"): str}), errors=errors
        )

    async def async_step_pair(self, user_input=None):
        if user_input is not None:
            return self.async_create_entry(title="CodexMeter", data=self._pair)
        return self.async_show_form(
            step_id="pair", data_schema=vol.Schema({}),
            description_placeholders={"code": self._pair["host"] + ":" + self._pair["key"]},
        )
