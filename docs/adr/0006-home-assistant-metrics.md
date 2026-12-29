# 0006. Local Home Assistant monitoring

The phone owns forecasting. The Home Assistant component uses the accepted snapshot to update sensors, emit window events and optionally write a node exporter textfile. The collector reads one directory without access to the Home Assistant API or secret store. Monitoring failure does not block phone acknowledgements.

Each window stores the last reading time, deadline, balance and warning flag in a Home Assistant Store. A rolling deadline alone cannot confirm a refill. Require an observation past the prior deadline, a new later deadline and a balance increase. A refill entirely consumed between readings may go undetected.

Prometheus samples can outlive the receiver. Each dashboard query uses the earlier of the reset deadline and the 30-minute freshness deadline. Missing projections stay absent. See the [monitoring guide](../../home-assistant/monitoring/README.md) for deployment and rollback.
