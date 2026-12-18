# MTI Advanced MDM

Advanced Meter Data Management (MDM) web application — Java 21 / Spring Boot 3.4.1,
PostgreSQL, Flyway. It is the operator-facing layer of the smart-meter stack:

```
Operator browser ──► Advanced MDM (this app, port 18082)
                         │  UDIL API calls (per UDIL profile)
                         ▼
                     UDIL service ──► shared PostgreSQL ──► MDC head-end ──► meters
                         ▲                                        │
                         └──── readings / alarms / status ────────┘
```

Meter commands are **never sent directly to a meter**. The MDM calls UDIL;
UDIL records the command in the shared database; the MDC executes it when the
meter connects, and results/status flow back through the same database.
The MDM owns schema **`mdm`** in the shared PostgreSQL database (the same
database used by the MDC and UDIL, which own their own schemas/tables).

## Modules

| Module | What it does |
|---|---|
| Dashboard | Fleet summary: meter counts, live/mute, relay state, alarms, recent operations |
| Hierarchy | DISCO → circle → division → sub-division → feeder → PMT tree (CRUD, scoped access) |
| Customer | Consumer records, reference no., sanctioned load, connection type, status |
| Meter | Meter master: MSN, global device ID, manufacturer/type/model/DDS, phase, bidirectional (net-metering), SIM/IMEI, live/relay status, last communication |
| UDIL Profiles | Named UDIL endpoints: base URL, username, **encrypted** password, **encrypted** auth code, **encrypted** private key (+ expiry), default/active flags, connection test with last-test result |
| Operations | UDIL service calls per meter (read/write), transaction ID, status + status level, request/response log |
| DCO / RCO | Disconnect / reconnect orders via UDIL, with reason and audit |
| Parameterization | Meter parameter writes via UDIL (e.g. load limit incl. export limit for bidirectional meters, time sync, MDI reset — as supported by the UDIL service catalogue) |
| Load management | Load-limit apply/confirm per meter/group |
| SCO / MCO | Service Connection Order (new connection) and Meter Change Order (replace/transfer), old/new meter tracking |
| PMT | Pole-mounted transformer master, capacity, hierarchy link, energy accounting views |
| Graphs | Reading snapshots: energy import/export, power, voltage, current, PF, frequency, MDI over time |
| Reports | Operational reports and CSV/export with export logging |
| Alarms | Meter alarms/events: category, severity, mute, acknowledge |
| Roles & users | Roles with per-module read/write/update/delete/search/export permissions; users scoped to a hierarchy node |
| Audit logs | Who did what, where, previous/new value, reason, IP |
| System logs | Operation/export/session history |

How these map to the old `amr_cis` system: see
[docs/OLD-AMR-CIS-FUNCTIONALITY-MAP.md](docs/OLD-AMR-CIS-FUNCTIONALITY-MAP.md).

## Quick start (local)

Prerequisites: JDK 21, Maven 3.9+, PostgreSQL 16 (database `mdc`).

```bash
# 1. Create database/user (once, as postgres superuser)
psql -U postgres -c "CREATE USER mdc WITH PASSWORD 'change-me';"
psql -U postgres -c "CREATE DATABASE mdc OWNER mdc;"

# 2. Configure (see Environment variables below) — at minimum in production:
export DB_URL=jdbc:postgresql://localhost:5432/mdc
export DB_USER=mdc
export DB_PASSWORD='change-me'
export MDM_ENCRYPTION_KEY='a-long-random-secret'   # encrypts UDIL profile secrets
export MDM_ADMIN_PASSWORD='change-this-too'

# 3. Build & run
mvn -DskipTests package
java -jar target/mdm-advance-1.0.0.jar
```

Open <http://localhost:18082>. Flyway creates schema `mdm` and its tables on
first start (`FLYWAY_ENABLED=true` by default).

> **Demo login:** username `admin`, password `admin123`.
> ⚠️ **This is a demo credential. Change it immediately** (set
> `MDM_ADMIN_PASSWORD` before first start and/or change it in the app) and
> never expose an instance still using it to any network beyond your own PC.

Health check: `GET http://localhost:18082/actuator/health`

## Environment variables

| Variable | Default (demo only) | Purpose |
|---|---|---|
| `PORT` | `18082` | HTTP port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/mdc` | JDBC URL of the **shared** PostgreSQL |
| `DB_USER` | `mdc` | Database user |
| `DB_PASSWORD` | *(demo default in config)* | Database password — **must change** |
| `DB_POOL_SIZE` | `20` | Hikari connection pool size |
| `FLYWAY_ENABLED` | `true` | Run Flyway migrations (schema `mdm`) on startup |
| `MDM_ENCRYPTION_KEY` | *(demo default in config)* | Key encrypting UDIL profile password/auth-code/private-key at rest — **must change; keep stable**, changing it makes stored profile secrets undecryptable |
| `MDM_ADMIN_PASSWORD` | `admin123` (demo) | Initial admin password — **must change** |
| `UDIL_DEFAULT_URL` | `http://localhost:18081/api` | Seed/default UDIL base URL (align with your UDIL deployment, e.g. `http://localhost:8081/api` for the standalone UDIL service) |
| `UDIL_USERNAME` | `udil` | Default UDIL username |
| `UDIL_PASSWORD` | *(demo default in config)* | Default UDIL password — **must change** |
| `UDIL_CODE` | `change-me` | Default UDIL auth code — **must change** |

Secrets belong in environment variables / a secret store only — never in
source control, tickets, or chat.

## UDIL profiles

Each profile stores: name, base URL, username, password, auth code and an
optional private key (with expiry). Password, auth code and private key are
stored **encrypted** (`password_enc`, `auth_code_enc`, `private_key_enc` in
`mdm.udil_profile`) using `MDM_ENCRYPTION_KEY`; they are never shown back in
plain text. One profile can be marked default; profiles can be
activated/deactivated and connection-tested (result + timestamp kept on the
profile). This allows pointing the same MDM at different UDIL environments
(lab / production / per-DISCO) by configuration only.

## Documentation

- [docs/DEPLOYMENT-WINDOWS.md](docs/DEPLOYMENT-WINDOWS.md)
- [docs/DEPLOYMENT-LINUX.md](docs/DEPLOYMENT-LINUX.md)
- [docs/DEPLOYMENT-CONTAINER.md](docs/DEPLOYMENT-CONTAINER.md) (Docker / Compose / Kubernetes)
- [docs/DATABASE.md](docs/DATABASE.md) — schema `mdm`, tables, shared-DB rules
- [docs/OLD-AMR-CIS-FUNCTIONALITY-MAP.md](docs/OLD-AMR-CIS-FUNCTIONALITY-MAP.md)

## Project layout

```
pom.xml                  Spring Boot 3.4.1, Java 21, JDBC, Flyway, PostgreSQL
Dockerfile               multi-stage build → JRE image, port 18082
docker-compose.yml       MDM + PostgreSQL for local/demo use
k8s.yaml                 Deployment + Service (secrets via k8s Secret)
src/main/java/com/mti/mdm/          application code
src/main/resources/application.yml  configuration (env-driven)
src/main/resources/db/migration/    Flyway migrations (V1__mdm_advance.sql)
src/main/resources/static/          web UI
src/test/                           tests
```

Run tests: `mvn test`.
