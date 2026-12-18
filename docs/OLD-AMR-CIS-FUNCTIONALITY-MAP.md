# Old `amr_cis` → Advanced MDM functionality map

Source: deep scan of the old `amr_cis` system, module index at
`~/workspace/mdm/docs/study/modules/README.md` (26 module docs, code read only,
2026-12-16). This map shows where each old module's functionality lives in the
Advanced MDM (`~/workspace/mdm-advance`, Java Spring Boot, port 18082,
PostgreSQL schema `mdm`).

## Key architectural difference

| | Old `amr_cis` | Advanced MDM |
|---|---|---|
| Meter read/write | Direct/legacy paths from the CIS app | **Only via UDIL API** (per UDIL profile); UDIL records the command in the shared DB, MDC executes it when the meter connects |
| Database | MySQL (278 tables) | PostgreSQL, shared `mdc` database, schema `mdm` (MDC/UDIL own their schemas) |
| UDIL credentials | Hardcoded/config in legacy code | Named **UDIL profiles**: URL, username, encrypted password, encrypted auth code, encrypted private key (+expiry), connection test |
| Access control | Session/groups/rights + PIN | Roles with per-module read/write/update/delete/search/export, hierarchy-scoped users, session tokens, audit log |
| Frontend | Legacy screens (layout/colors are the reference for the Laravel/Vue MDM) | New advanced UI; business meaning preserved, screens are not a pixel copy |

Status key: **Covered** = module exists in Advanced MDM ·
**Partial** = core covered, legacy depth (bulk formats, BIRT reports, etc.)
not 1:1 · **Replaced** = deliberately done differently ·
**Not in scope** = no equivalent; use the named alternative.

## Core / shell

| Old module | Advanced MDM | Status | Notes |
|---|---|---|---|
| `welcome_login` (login, session/groups/rights, forced password change) | Login + `user_session`, roles/permissions | Covered | Demo `admin`/`admin123` must be changed; production password via `MDM_ADMIN_PASSWORD` |
| `dashboard` (app shell: header/menu/tree/panes) | Dashboard module | Covered | Fleet summary, live/mute, alarms, recent operations; new shell, not legacy layout |
| `hierarchy_management` (DISCO→PMT nested-set CRUD, bulk import, transfers) | Hierarchy module (`hierarchy_node` tree) | Partial | Tree CRUD + user scoping covered; legacy bulk-import/transfer formats not 1:1 |
| `hierarchy_analytics` (summaries, feeder/PMT charts, CP-21) | Dashboard + Graphs + Reports | Partial | Aggregations/charts covered; CP-21 format via Reports/export, verify format before billing use |
| `user_rights` (logins, rights/nav/cs/meter groups, PIN) | Roles & users (`app_role`, `role_permission`, `app_user`) | Partial | Per-module CRUD/search/export rights covered; legacy PIN flow and meter-group model not carried over |
| `preferences` (self password/PIN/info change) | User profile/password change | Partial | Password change covered; PIN not carried over |
| `config_wizard` (first-run installer) | Environment variables + Flyway + seed | Replaced | Deliberately not rebuilt — config via env vars/secret store (see README) |

## Consumers & meters

| Old module | Advanced MDM | Status | Notes |
|---|---|---|---|
| `customer_management` (consumer card, reads, bulk import/batch change) | Customer module | Partial | Consumer CRUD + sanctioned load/status covered; legacy bulk import/batch-change formats not 1:1 |
| `meter_management` (meter creation/masters, GIS maps, mute-reason import) | Meter module | Partial | Meter master incl. manufacturer/type/model/DDS, bidirectional, SIM/IMEI, live/relay status covered; GIS map and mute-reason import not 1:1 |
| `global_search` (reference/MSN/SIM/keyword) | Search in Customer/Meter modules | Covered | Search by reference no., MSN, SIM |
| `mute` (non-communicating meters, mute reasons, D-Link list) | Meter `live_status`/`last_communication` + Alarms (mute/ack) | Partial | Mute visibility covered; legacy mute-reason workflow/D-Link list not 1:1 |
| `live_actions` (AJAX maintenance actions) | Operations module | Replaced | Actions become logged UDIL operations (`operation_log` with status/status level) |

## Meter control (UDIL read/write)

All of these now execute **through UDIL profiles** — no direct-to-meter path.
Items with no UDIL service in the legacy analysis (meter password change,
display-window apply, wakeup SMS) remain unavailable until UDIL/MDC exposes
them; do not claim them as working.

| Old module | Advanced MDM | Status | Notes |
|---|---|---|---|
| `meter_parameterization` (MDI reset, time sync, display windows, optical port, scheduler) | Parameterization + Operations | Partial | Parameter writes via UDIL where the service catalogue supports them; display-window/optical-port items depend on UDIL service availability |
| `dco_rco` (disconnect/reconnect, office order, bulk CSV, held attempts) | DCO/RCO module | Partial | DCO/RCO via UDIL with reason + audit covered; legacy office-order/bulk-CSV/held-attempt workflow not 1:1 |
| `load_management` (load-limit groups, apply/confirm) | Load management + Parameterization | Partial | Load limit (incl. export limit for bidirectional meters) via UDIL; legacy group model simplified |
| `alarm_management` (alarm/parameter profiles, dispatch, reasons) | Alarms module | Partial | Alarm list, severity, mute, acknowledge covered; legacy alarm-profile dispatch not 1:1 |

## Connection lifecycle

| Old module | Advanced MDM | Status | Notes |
|---|---|---|---|
| `sco` (service-connection order) | SCO/MCO module (`sco_mco`, type SCO) | Covered | Order no., customer, new meter, status, reason, completion |
| `mco` (meter change order: replace/transfer) | SCO/MCO module (`sco_mco`, type MCO) | Covered | Old/new meter tracking |
| `data_validation` (master-file match/mismatch compare) | — | Not in scope | No equivalent yet; candidate future module (compare customer/meter master vs imported file) |

## PMT, graphs, reports, export, monitoring

| Old module | Advanced MDM | Status | Notes |
|---|---|---|---|
| `pmt_controller` (PMT operations, imports, energy accounting/audit formulas) | PMT module + Graphs/Reports | Partial | PMT master/capacity/hierarchy covered; legacy import formats and audit formulas need validation before billing reliance |
| `pmt_report_controller` (PMT BIRT reports/exports) | Reports + export | Partial | BIRT engine not carried over; reports rebuilt natively, formats to verify per report |
| `graphs` (daily/load-profile/instantaneous/LS charts) | Graphs module (`reading_snapshot`) | Partial | Energy import/export, power, V/I/PF/frequency/MDI charts covered; legacy LS/instantaneous depth depends on data published by MDC/UDIL |
| `system_reports` (~60 reports, BIRT, custom report builder) | Reports module | Partial | Core operational reports + export logging; the full ~60-report catalogue and custom builder are not 1:1 — migrate report-by-report on demand |
| `data_export` (billing exports, DDS/CP-34/CP-138/AMI-07) | Reports/export (`export_log`) | Partial | Export with logging covered; each legacy format (CP-34/CP-138/AMI-07/DDS) must be verified byte-for-byte before production billing use |
| `system_log` (audit trail, MDC log, warning clearance) | Audit logs + operation/export logs | Partial | Audit (who/what/previous/new/reason/IP) covered; MDC-side log lives in the MDC; warning-clearance workflow not 1:1 |
| `system_monitoring` (live/performance/alarm monitoring) | Dashboard + Alarms + `/actuator/health` | Partial | Fleet/alarm monitoring covered; infra performance via actuator/monitoring stack |

## Summary

- **Covered:** login, dashboard, global search, SCO, MCO.
- **Partial (core present, legacy depth/formats to verify or migrate on
  demand):** hierarchy, analytics, user rights, preferences, customer, meter,
  mute, parameterization, DCO/RCO, load, alarms, PMT, PMT reports, graphs,
  system reports, data export, system log, monitoring.
- **Replaced by design:** config wizard (env vars + Flyway), live actions
  (logged UDIL operations).
- **Not in scope:** data validation (master-file compare).
- **Blocked on UDIL/MDC, not on MDM:** any meter operation with no UDIL
  service (e.g. meter password change, display-window apply, wakeup SMS in
  the legacy analysis).

> Honesty rule (project standing rule): "Partial" means the module exists and
> works for the core flow; it does **not** mean every legacy screen, format or
> edge case is reproduced. Verify billing/export formats and report outputs
> against the old system before production reliance, and never claim live
> meter success for operations that have not run against a real UDIL/MDC/meter.
