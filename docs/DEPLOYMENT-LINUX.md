# Deployment — Linux

Advanced MDM (Java Spring Boot) on Linux (Ubuntu/Debian or RHEL-family),
port **18082**, PostgreSQL schema **`mdm`** in the shared database, run under
systemd.

> **Demo login:** `admin` / `admin123` — ⚠️ change immediately
> (`MDM_ADMIN_PASSWORD` before first start, and/or in the app). Never expose a
> demo-credential instance beyond your own machine.

## 1. Prerequisites

```bash
# JDK 21 + Maven (build host) — example for Ubuntu/Debian
sudo apt update && sudo apt install -y openjdk-21-jdk maven postgresql-client
java -version   # must show 21
```

PostgreSQL 16: use the shared MDC/UDIL database if present, otherwise install
`postgresql-16` locally or point `DB_URL` at your DB server.

## 2. Database (once)

```bash
sudo -u postgres psql <<'SQL'
CREATE USER mdc WITH PASSWORD 'change-me-strong';
CREATE DATABASE mdc OWNER mdc;   -- skip if the shared database already exists
SQL
```

No manual table creation: Flyway creates schema `mdm` and all tables on first
start. The DB user needs rights to create/use schema `mdm` in database `mdc`.

## 3. Build

```bash
cd ~/mdm-advance
mvn -DskipTests package        # produces target/mdm-advance-1.0.0.jar
```

## 4. Install

```bash
sudo useradd --system --home /opt/mdm-advance --shell /usr/sbin/nologin mdm || true
sudo mkdir -p /opt/mdm-advance
sudo cp target/mdm-advance-1.0.0.jar /opt/mdm-advance/
sudo chown -R mdm:mdm /opt/mdm-advance
```

## 5. Configure (environment file)

`/etc/mdm-advance/mdm-advance.env` (root-owned, `chmod 600` — it holds secrets):

```bash
sudo mkdir -p /etc/mdm-advance
sudo tee /etc/mdm-advance/mdm-advance.env >/dev/null <<'EOF'
PORT=18082
DB_URL=jdbc:postgresql://localhost:5432/mdc
DB_USER=mdc
DB_PASSWORD=change-me-strong
MDM_ENCRYPTION_KEY=a-long-random-secret-keep-stable
MDM_ADMIN_PASSWORD=change-this-admin-password
UDIL_DEFAULT_URL=http://localhost:18081/api
UDIL_USERNAME=udil
UDIL_PASSWORD=change-me
UDIL_CODE=change-me
EOF
sudo chmod 600 /etc/mdm-advance/mdm-advance.env
```

Notes:

- `UDIL_DEFAULT_URL`: align with your UDIL deployment (e.g.
  `http://localhost:8081/api` for the standalone UDIL service).
- `MDM_ENCRYPTION_KEY` encrypts UDIL profile password/auth-code/private-key at
  rest. **Keep it stable** and backed up in your secret store — changing it
  makes stored profile secrets undecryptable.
- Optional: `DB_POOL_SIZE` (default 20), `FLYWAY_ENABLED` (default `true`).

## 6. systemd service

`/etc/systemd/system/mdm-advance.service`:

```ini
[Unit]
Description=MTI Advanced MDM
After=network.target postgresql.service

[Service]
User=mdm
WorkingDirectory=/opt/mdm-advance
EnvironmentFile=/etc/mdm-advance/mdm-advance.env
ExecStart=/usr/bin/java -jar /opt/mdm-advance/mdm-advance-1.0.0.jar
Restart=on-failure
RestartSec=5
# Hardening
NoNewPrivileges=true
ProtectSystem=full
PrivateTmp=true

[Install]
WantedBy=multi-user.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now mdm-advance
sudo systemctl status mdm-advance
journalctl -u mdm-advance -f
```

## 7. Verify

```bash
curl http://localhost:18082/actuator/health    # {"status":"UP"}
```

Open <http://localhost:18082>, log in as `admin` (demo `admin123` if
`MDM_ADMIN_PASSWORD` was not set) and change the password immediately.

## 8. Firewall / reverse proxy

```bash
sudo ufw allow from <operator-network> to any port 18082 proto tcp
```

For production, terminate HTTPS at nginx/Apache in front of the app and do not
expose 18082 directly to untrusted networks.

## 9. Upgrade

```bash
pg_dump -U mdc -h localhost -n mdm mdc > mdm-backup-$(date +%F).sql
sudo systemctl stop mdm-advance
sudo cp target/mdm-advance-1.0.0.jar /opt/mdm-advance/
sudo chown mdm:mdm /opt/mdm-advance/mdm-advance-1.0.0.jar
sudo systemctl start mdm-advance     # Flyway applies new migrations
curl http://localhost:18082/actuator/health
```

Keep the same environment file — especially `MDM_ENCRYPTION_KEY`.

## Troubleshooting

| Symptom | Check |
|---|---|
| Service fails to start | `journalctl -u mdm-advance -n 100` |
| Port already in use | `ss -ltnp \| grep 18082`; change `PORT` or stop the other process |
| DB connection refused / auth failed | PostgreSQL running; `DB_URL`/`DB_USER`/`DB_PASSWORD`; `pg_hba.conf` |
| Flyway error on startup | DB user rights on schema `mdm`; never edit applied migrations |
| UDIL operations fail | UDIL profile URL/credentials/auth code; profile connection test; UDIL service up |
| Profile secrets undecryptable | `MDM_ENCRYPTION_KEY` changed — restore the original key |
