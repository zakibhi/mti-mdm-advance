# Database — Advanced MDM

## Overview

- **Engine:** PostgreSQL 16.
- **Database:** `mdc` — **shared** with the MDC head-end and the UDIL service.
  Each component owns its own schema/tables; the Advanced MDM owns schema
  **`mdm`** and must not write into MDC/UDIL-owned tables except through the
  UDIL API (meter commands go MDM → UDIL → shared DB → MDC → meter).
- **Migrations:** Flyway, `src/main/resources/db/migration/`
  (`V1__mdm_advance.sql` creates schema `mdm` and all tables below).
  Configured in `application.yml`: `spring.flyway.schemas=mdm`,
  `create-schemas=true`, toggle with `FLYWAY_ENABLED`.
- **Connection:** `DB_URL` (default `jdbc:postgresql://localhost:5432/mdc`),
  `DB_USER`, `DB_PASSWORD`, `DB_POOL_SIZE` (Hikari, default 20).

## Tables (schema `mdm`, V1)

### Identity & access

| Table | Purpose / key columns |
|---|---|
| `app_role` | Roles (`name` unique, `description`) |
| `app_user` | Users (`username` unique, `password_hash`, `full_name`, `role_id` → `app_role`, `hierarchy_node_id` scope, `active`, `last_login`) |
| `role_permission` | Per-role, per-module rights: `module`, `can_read/write/update/delete/search/export`; unique (`role_id`,`module`) |
| `user_session` | Login sessions (`token` PK, `user_id`, `ip`, `expires_at`) |

Demo seed: user `admin` / `admin123` (or `MDM_ADMIN_PASSWORD`).
⚠️ Change immediately; never run production with the demo password.

### Master data

| Table | Purpose / key columns |
|---|---|
| `hierarchy_node` | Self-referencing tree (`parent_id`, `level` e.g. DISCO/circle/division/sub-division/feeder/PMT, `code` unique, `name`, `active`) |
| `customer` | Consumers (`reference_no` unique, `name`, `address`, `phone`, `email`, `hierarchy_node_id`, `connection_type`, `sanctioned_load_kw`, `status`) |
| `pmt` | Pole-mounted transformers (`code` unique, `name`, `hierarchy_node_id`, `capacity_kva`, `installed_kva`, `status`) |
| `meter` | Meter master (`msn` unique, `global_device_id` unique, `customer_id`, `pmt_id`, `hierarchy_node_id`, `manufacturer`, `manufacturer_code`, `meter_type`, `dds_type`, `model`, `phase`, `bidirectional` for net-metering, `sim_number`, `imei`, `status`, `relay_status`, `live_status`, `last_communication`, `installed_at`) |

### UDIL integration

| Table | Purpose / key columns |
|---|---|
| `udil_profile` | Named UDIL endpoints: `name` unique, `base_url`, `username`, `password_enc`, `auth_code_enc`, `private_key_enc`, `private_key_expires_at`, `is_default`, `active`, `last_test_at/status/message` |
| `operation_log` | Every UDIL operation: `meter_id`, `msn`, `service`, `transaction_id`, `status`, `status_level`, `request_json`, `response_json`, `reason`, `created_by` |

**Encryption at rest:** `password_enc`, `auth_code_enc` and `private_key_enc`
are stored encrypted with the key from `MDM_ENCRYPTION_KEY`. Plain values are
never stored or displayed. Losing/changing the key makes existing profiles
unusable (re-enter credentials under the new key). Back the key up in your
secret store, separately from database backups.

### Operations & monitoring

| Table | Purpose / key columns |
|---|---|
| `sco_mco` | Service/meter change orders (`order_no` unique, `order_type` SCO/MCO, `customer_id`, `old_meter_id`, `new_meter_id`, `status`, `reason`, `created_by`, `completed_at`) |
| `alarm` | Meter alarms (`meter_id`, `msn`, `event_code`, `category`, `severity`, `message`, `status`, `muted`, `acknowledged_by/at`) |
| `reading_snapshot` | Readings for graphs/reports (`meter_id`, `msn`, `reading_type`, `reading_at`, `energy_import_kwh`, `energy_export_kwh`, `power_kw`, `voltage`, `current_a`, `pf`, `frequency`, `mdi_kw`, `source`) |
| `audit_log` | Audit trail (`username`, `action`, `module`, `record_id`, `previous_value`, `new_value`, `reason`, `ip`) |
| `export_log` | Report/export history (`username`, `dataset`, `format`, `filters`, `row_count`) |

Indexes: `idx_meter_hierarchy`, `idx_customer_hierarchy`,
`idx_reading_meter_time` (meter + time desc), `idx_alarm_created`,
`idx_operation_created`.

## Shared-database rules

1. MDM writes only schema `mdm`. Meter read/write goes through the UDIL API;
   the MDC executes commands from the shared DB when meters connect.
2. Reading/alarm data originating from MDC/UDIL is consumed as published by
   those components (snapshots/logs in `mdm`); do not add cross-schema
   foreign keys to MDC/UDIL tables without coordinating with those teams —
   `msn` / `global_device_id` are the join keys by value.
3. One database, separate schemas, separate Flyway histories per component —
   never run another component's migrations from this app.

## Setup

```sql
CREATE USER mdc WITH PASSWORD 'change-me-strong';
CREATE DATABASE mdc OWNER mdc;   -- skip if the shared database already exists
```

Then start the app — Flyway creates schema `mdm` and tables. To verify:

```sql
\dn                       -- schemas: mdm should exist
\dt mdm.*                 -- tables listed above
SELECT * FROM mdm.flyway_schema_history;
```

## Backup & restore

```bash
# Backup (schema mdm only, or whole shared DB for full-stack restore)
pg_dump -U mdc -h <host> -n mdm -Fc mdc > mdm-$(date +%F).dump

# Restore into an existing database
pg_restore -U mdc -h <host> -d mdc --clean --if-exists mdm-<date>.dump
```

Back up `MDM_ENCRYPTION_KEY` separately — a database restore without the
original key cannot decrypt UDIL profile secrets.

## Migration rules

- Add new migrations as `V<n>__description.sql`; **never edit** an applied
  migration (Flyway checksum validation will fail startup).
- Keep migrations backward-compatible during rolling upgrades (additive first,
  destructive changes in a later release).
- Test migrations against a copy of production data before release.
