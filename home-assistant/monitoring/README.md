# CodexMeter dashboards and alerts

These optional files extend the paired [Home Assistant component](../custom_components/codexmeter).
No changes to the phone, watch, or Windows companion are required.

## Home Assistant

1. Back up `configuration.yaml` and the current component. Install the entire updated `custom_components/codexmeter` directory. Keep the existing integration entry and phone pairing.
2. Copy `dashboard.yaml` and `alerts.yaml` to `/config/codexmeter/`. The supplied dashboard expects Codex weekly and shared Antigravity Gemini five-hour and weekly sensors with their default entity IDs. Edit the three sections for renamed entities or different windows.
3. Merge [configuration.add.yaml](configuration.add.yaml) into `configuration.yaml`. Keep the original `automation: !include automations.yaml` line. Merge any existing `lovelace` or `codexmeter` keys. Omit `export_metrics` and the empty `codexmeter` block for Home Assistant alone.
4. Run `python -m homeassistant --script check_config --config /config` in the Home Assistant container. Restart after a pass. Request a refresh from the watch or phone. Open **CodexMeter** in the sidebar at `/codexmeter-usage/overview`.

The gauges show remaining allowance. Each card shows the current pace, a local reset countdown, the forecast and the age of its reading. Weekly pace is in percentage points per day. The five-hour card uses points per hour. History comes from Home Assistant Recorder. The weekly charts cover seven days and the five-hour chart covers twelve hours.

### Alerts

Under **Settings → Automations & scenes**, look for **CodexMeter • Early depletion** and **CodexMeter • Allowance restored**. Disable either individually. The YAML uses [persistent notifications](https://www.home-assistant.io/integrations/persistent_notification/) within Home Assistant. It sends no additional phone pushes. People with access to this Home Assistant instance may see the quota information.

- `codexmeter_depletion_risk` fires once for each window when a fresh forecast meets the phone's early-depletion margin. The first reading can trigger a warning. It stays suppressed through temporary recovery, missing readings and normal restarts.
- `codexmeter_reset` requires a later reset deadline, a reading taken at or after the last known deadline and an increase in remaining percentage. An idle rolling window at 100% stays quiet. A refill consumed before the next reading may be missed.
- Both events carry `name`, `remaining`, `reset` and `depletion`. Timestamps are Unix seconds. A zero depletion timestamp means no projection. Each refill replaces that window's earlier message. A warning is a point-in-time prediction. Open the dashboard for the latest outlook.

## Prometheus and Grafana

Reuse an existing [node exporter textfile collector](https://github.com/prometheus/node_exporter#textfile-collector) and Prometheus scrape job. No Home Assistant API credential, extra host port or new scrape job is necessary. The metric labels contain provider and window names. Anyone who can query Prometheus can see these readings. Keep it on a trusted network.

1. Enable `codexmeter.export_metrics` as shown above. Home Assistant atomically replaces `/config/codexmeter_metrics/codexmeter.prom`. Mount **only this directory** read-only in node exporter as `/codexmeter`. Add `--collector.textfile` and `--collector.textfile.directory=/codexmeter` to the existing arguments, preserving other collectors and mounts. Never expose the whole Home Assistant configuration.
2. Refresh and wait one scrape. Check `node_textfile_scrape_error == 0` and `codexmeter_remaining_percent` in Prometheus. Metrics include reading age inputs, next reset, burn rate per hour, depletion time, risk and the validity deadline. Missing projections are omitted. The dashboard filters out expired balances even if an exporter keeps serving an old file.
3. Use a reachable Prometheus data source. Build the dashboard file with Python 3 and its UID. Run `python grafana.py DATASOURCE_UID usage.json` in this directory. For the optional private link below, use `codexmeter-prom` as the UID.
4. Put `usage.json` in the directory mounted at `/var/lib/grafana/codexmeter/dashboards/`. Mount [grafana-provider.yaml](grafana-provider.yaml) read-only at `/etc/grafana/provisioning/dashboards/codexmeter.yaml`. Restart Grafana. Open **Dashboards → CodexMeter · Usage & forecasts**. Dashboard UID is `codexmeter-usage`. To customize, edit the generator and replace the file or save a copy in Grafana.
5. Expect one-minute sampling with the tested scrape job. History starts with the first successful scrape and follows the server's retention period. The ten panels show three balances, their history, actual and sustainable pace, time to reset, projected time to empty, forecast shortfall and reading age. Sustainable pace divides remaining percentage points by hours until reset.

### Optional private link on Synology

The tested Synology installation needed a separate internal Docker bridge. Only add this if the default Grafana data source cannot reach Prometheus. Pick an unused private subnet that does not overlap any LAN, VPN or Docker routes. Create the external Docker network with `docker network create --internal --subnet YOUR_UNUSED_SUBNET codexmeter-link`. Merge these additions into the monitoring stack. Preserve all existing networks, volumes, data directories and health checks. Convert network lists to mappings when adding aliases.

```yaml
services:
  grafana:
    networks:
      codexmeter-link: {}
    volumes:
      - ./grafana-datasource.yaml:/etc/grafana/provisioning/datasources/codexmeter.yaml:ro
  prometheus:
    networks:
      codexmeter-link:
        aliases: [codexmeter-prometheus]
networks:
  codexmeter-link:
    external: true
```

Use an absolute host path for a Portainer deployment. [grafana-datasource.yaml](grafana-datasource.yaml) provisions a dedicated non-default source in organization 1. Verify from Grafana with `curl -fsS http://codexmeter-prometheus:9090/-/ready` and a POST to the Prometheus query API. Verify range as well as instant queries and recheck all existing monitoring targets.

## Rollback

First remove the added provider and optional data source mounts, collector flags, read-only metrics mount and optional network associations from the monitoring stack. Check existing jobs before removing the unused internal network. The [Grafana provider](https://grafana.com/docs/grafana/latest/administration/provisioning/) sets `disableDeletion` to keep the dashboard during a mount interruption. Remove the unprovisioned copy and dedicated data source in Grafana if retiring them. Restore the previous Home Assistant configuration and component, validate and restart. Leave the integration entry in place to preserve pairing. No phone reinstall is required.
