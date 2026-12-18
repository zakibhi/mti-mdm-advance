# MTI Advanced MDM — Live Test Report (2026-12-17)

Environment: MDM 18082, UDIL-new 18081, MDC web 18080/listener 4059, simulator 18095, shared PostgreSQL.

| Test | Result |
|---|---|
| Unit tests (crypto, exports, modules) | 4/4 PASS |
| Admin login + dashboard/graphs/reports | PASS |
| Viewer forbidden operation (RBAC backend) | 403 PASS |
| UDIL profile test connection (authorization, private key encrypted + expiry) | PASS |
| Meter creation via UDIL device_creation (MSN 3619990003) | COMPLETED, indv_status=1 |
| DCO via MDM -> UDIL -> DB -> simulator session -> MDC | status level 5 COMPLETED |
| On-demand INST read via MDM | status level 5 COMPLETED |
| Shared DB counts (meter_visuals/instantaneous/billing/LP/events/meter_command) | PASS |
| Export CSV/XLSX/PDF | 200, valid signatures |
| Screenshots 19 screens | PASS |

External pending: real meter lab test, PITC certification, real UDIL credentials/SMS, production HTTPS/secrets.
