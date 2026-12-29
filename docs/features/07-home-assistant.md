# Home Assistant monitoring

## Sub-features

The integration exposes six entities per window, two automation events and an optional textfile for node exporter. The [setup guide](../../home-assistant/monitoring/README.md) includes dashboard provisioning and rollback.

## User POV

Refresh from the watch or phone and open CodexMeter in the Home Assistant sidebar. Warnings and confirmed refills appear in the notification panel. Grafana compares usage with the pace that would last until reset.

## CLI verification

Run `python -m unittest discover -s home-assistant` with the Python cryptography package installed. Check Home Assistant configuration, confirm both automations are on and query `codexmeter_remaining_percent` through the Grafana data source.

## Gotchas

The component needs a new phone push after restart. Five-hour reset times can advance without a refill. Stale samples disappear and missing forecasts stay unknown. History starts at the first successful recording or scrape on each server.
