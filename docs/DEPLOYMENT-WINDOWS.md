# Deployment — Windows

Advanced MDM (Java Spring Boot) on Windows Server / Windows 10-11, port **18082**,
PostgreSQL schema **`mdm`** in the shared database.

> **Demo login:** `admin` / `admin123` — ⚠️ change immediately
> (`MDM_ADMIN_PASSWORD` before first start, and/or in the app). Never expose a
> demo-credential instance beyond your own machine.

## 1. Prerequisites

| Software | Version | Notes |
|---|---|---|
| JDK | 21 (Temurin/OpenJDK) | `java -version` must show 21 |
| Maven | 3.9+ | Only needed to build; not needed if you receive the built jar |
| PostgreSQL | 16 | Shared DB `mdc` (same instance as MDC/UDIL) or a local one for demo |
| UDIL service | — | Reachable URL for meter operations (see UDIL profiles) |

## 2. Database (once)

In pgAdmin or `psql` as the `postgres` superuser:

```sql
CREATE USER mdc WITH PASSWORD 'change-me-strong';
CREATE DATABASE mdc OWNER mdc;   -- skip if the shared MDC/UDIL database already exists
```

No manual table creation: Flyway creates schema `mdm` and all tables on first
start. The DB user needs rights to create/use schema `mdm` in database `mdc`.

## 3. Build

```powershell
cd C:\mdm-advance
mvn -DskipTests package
:: produces target\mdm-advance-1.0.0.jar
```

(Or copy a pre-built `mdm-advance-1.0.0.jar` to the server, e.g. `C:\mdm-advance\`.)

## 4. Configure (environment variables)

Set for the current PowerShell session (demo), or as **system** environment
variables / in the service wrapper for production (step 6):

```powershell
$env:PORT = "18082"
$env:DB_URL = "jdbc:postgresql://localhost:5432/mdc"
$env:DB_USER = "mdc"
$env:DB_PASSWORD = "change-me-strong"
$env:MDM_ENCRYPTION_KEY = "a-long-random-secret-keep-stable"
$env:MDM_ADMIN_PASSWORD = "change-this-admin-password"
$env:UDIL_DEFAULT_URL = "http://localhost:18081/api"   # align with your UDIL
$env:UDIL_USERNAME = "udil"
$env:UDIL_PASSWORD = "change-me"
$env:UDIL_CODE = "change-me"
```

Notes:

- `MDM_ENCRYPTION_KEY` encrypts UDIL profile password/auth-code/private-key at
  rest. **Keep it stable** — changing it makes stored profile secrets
  undecryptable. Back it up in your secret store.
- Optional: `DB_POOL_SIZE` (default 20), `FLYWAY_ENABLED` (default `true`;
  set `false` only if migrations are managed externally).

## 5. Run (foreground, for testing)

```powershell
java -jar target\mdm-advance-1.0.0.jar
```

Verify:

- Browser: <http://localhost:18082> → login page
- Health: <http://localhost:18082/actuator/health> → `{"status":"UP"}`
- Log in as `admin` (demo `admin123` if you did not set `MDM_ADMIN_PASSWORD`)
  and change the password immediately.

## 6. Run as a Windows service (production)

Use a service wrapper such as **WinSW** or **NSSM** so the app starts on boot
and restarts on failure. Example with NSSM (run as Administrator):

```powershell
nssm install MdmAdvance "C:\Program Files\Java\jdk-21\bin\java.exe" "-jar C:\mdm-advance\mdm-advance-1.0.0.jar"
nssm set MdmAdvance AppDirectory C:\mdm-advance
nssm set MdmAdvance AppEnvironmentExtra PORT=18082 DB_URL=jdbc:postgresql://localhost:5432/mdc DB_USER=mdc
:: set secret values (DB_PASSWORD, MDM_ENCRYPTION_KEY, MDM_ADMIN_PASSWORD, UDIL_*) the same way,
:: or preferably as machine environment variables restricted to administrators
nssm set MdmAdvance AppStdout C:\mdm-advance\logs\mdm.log
nssm set MdmAdvance AppStderr C:\mdm-advance\logs\mdm-err.log
nssm start MdmAdvance
```

Create `C:\mdm-advance\logs\` first. Restrict the service account and the
folder ACLs — the environment contains secrets.

## 7. Firewall / reverse proxy

- Allow inbound TCP **18082** only from operator networks:
  ```powershell
  New-NetFirewallRule -DisplayName "MDM Advance 18082" -Direction Inbound -Protocol TCP -LocalPort 18082 -Action Allow
  ```
- For production, put IIS/nginx in front with HTTPS and do not expose 18082
  directly to untrusted networks.

## 8. Upgrade

1. Stop the service (`nssm stop MdmAdvance`).
2. Back up the database (at least schema `mdm`): `pg_dump -U mdc -n mdm mdc > mdm-backup.sql`
3. Replace the jar, keep the same environment variables (especially
   `MDM_ENCRYPTION_KEY`).
4. Start the service; Flyway applies any new migrations automatically.
5. Check `/actuator/health` and log in.

## Troubleshooting

| Symptom | Check |
|---|---|
| Port already in use | `netstat -ano \| findstr 18082`; change `PORT` or stop the other process |
| DB connection refused / auth failed | PostgreSQL service running; `DB_URL`/`DB_USER`/`DB_PASSWORD`; `pg_hba.conf` allows the connection |
| Flyway error on startup | DB user rights on schema `mdm`; do not edit applied migration files |
| UDIL operations fail | UDIL profile base URL/username/password/auth code; use the profile connection test; check UDIL service is up |
| Profile secrets undecryptable | `MDM_ENCRYPTION_KEY` was changed — restore the original key |
