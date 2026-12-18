# Deployment — Container (Docker / Compose / Kubernetes)

Advanced MDM image: multi-stage build (Maven + Temurin 21 → Temurin 21 JRE),
listens on port **18082**, PostgreSQL schema **`mdm`** in the shared database.

> **Demo login:** `admin` / `admin123` — ⚠️ change immediately
> (`MDM_ADMIN_PASSWORD` before first start, and/or in the app). Never expose a
> demo-credential instance beyond your own machine, and never ship demo
> secrets in an image or manifest.

## Environment variables (all deployment modes)

| Variable | Purpose |
|---|---|
| `PORT` | HTTP port (default `18082`) |
| `DB_URL` | JDBC URL, e.g. `jdbc:postgresql://db:5432/mdc` |
| `DB_USER` / `DB_PASSWORD` | Database credentials (**secret**) |
| `DB_POOL_SIZE` | Hikari pool size (default 20) |
| `FLYWAY_ENABLED` | Run migrations on startup (default `true`) |
| `MDM_ENCRYPTION_KEY` | Encrypts UDIL profile password/auth-code/private-key at rest (**secret, keep stable** — changing it makes stored secrets undecryptable) |
| `MDM_ADMIN_PASSWORD` | Initial admin password (**secret**) |
| `UDIL_DEFAULT_URL` | Default UDIL base URL, e.g. `http://udil:8081/api` |
| `UDIL_USERNAME` / `UDIL_PASSWORD` / `UDIL_CODE` | Default UDIL credentials/auth code (**secret**) |

## Docker (single container, external database)

```bash
docker build -t mti/mdm-advance:1.0.0 .

docker run -d --name mdm-advance -p 18082:18082 \
  -e DB_URL=jdbc:postgresql://<db-host>:5432/mdc \
  -e DB_USER=mdc \
  -e DB_PASSWORD='change-me-strong' \
  -e MDM_ENCRYPTION_KEY='a-long-random-secret-keep-stable' \
  -e MDM_ADMIN_PASSWORD='change-this-admin-password' \
  -e UDIL_DEFAULT_URL=http://<udil-host>:8081/api \
  -e UDIL_USERNAME=udil -e UDIL_PASSWORD='change-me' -e UDIL_CODE='change-me' \
  --restart unless-stopped \
  mti/mdm-advance:1.0.0

curl http://localhost:18082/actuator/health
```

Prefer `--env-file` (chmod 600) or your orchestrator's secret store over
inline `-e` values, which are visible in shell history / `docker inspect`.

## Docker Compose (MDM + PostgreSQL, local/demo)

The bundled `docker-compose.yml` starts PostgreSQL 16 and the MDM:

```bash
# Edit the change-me values in docker-compose.yml first (or use a .env file)
docker compose up -d --build
docker compose logs -f mdm-advance
curl http://localhost:18082/actuator/health
```

Open <http://localhost:18082>. Data persists in the `mdm-advance-db` volume;
`docker compose down` keeps it, `docker compose down -v` **deletes** it.

In a real stack, MDM, UDIL and MDC share **one** PostgreSQL database (`mdc`),
each owning its own schema. To join an existing stack, drop the `db` service,
point `DB_URL` at the shared database host, and put the MDM on the same Docker
network so `UDIL_DEFAULT_URL=http://udil:8081/api` resolves.

## Kubernetes

`k8s.yaml` contains a Deployment (2 replicas) + LoadBalancer Service.
Secrets are read from a Kubernetes Secret named `mdm-advance-secrets` —
create it first (never commit real values):

```bash
kubectl create secret generic mdm-advance-secrets \
  --from-literal=DB_PASSWORD='change-me-strong' \
  --from-literal=MDM_ENCRYPTION_KEY='a-long-random-secret-keep-stable' \
  --from-literal=MDM_ADMIN_PASSWORD='change-this-admin-password' \
  --from-literal=UDIL_PASSWORD='change-me' \
  --from-literal=UDIL_CODE='change-me'

# Build & push the image to your registry, update `image:` in k8s.yaml, then:
kubectl apply -f k8s.yaml
kubectl rollout status deployment/mdm-advance
kubectl get svc mdm-advance
```

Assumptions in `k8s.yaml` (adjust to your cluster):

- PostgreSQL reachable as service `postgres`, database `mdc`, user `mdc`
  (`DB_URL=jdbc:postgresql://postgres:5432/mdc`).
- UDIL reachable as service `udil` on port 8081
  (`UDIL_DEFAULT_URL=http://udil:8081/api`).
- Readiness/liveness probes hit `/actuator/health` on 18082.
- Flyway runs on startup; with multiple replicas Flyway's own locking
  serializes migrations.

For production add: Ingress with TLS, resource requests/limits tuned to load,
a PodDisruptionBudget, and network policies restricting 18082 to operator
networks / the ingress.

## Upgrade

```bash
# Back up schema mdm first, then roll the new image
pg_dump -U mdc -h <db-host> -n mdm mdc > mdm-backup-$(date +%F).sql
docker build -t mti/mdm-advance:<new-version> .
# Compose: docker compose up -d --build
# K8s:     kubectl set image deployment/mdm-advance mdm-advance=mti/mdm-advance:<new-version>
```

Keep `MDM_ENCRYPTION_KEY` unchanged across upgrades.

## Troubleshooting

| Symptom | Check |
|---|---|
| Container restarts / CrashLoopBackOff | `docker logs mdm-advance` / `kubectl logs deploy/mdm-advance` |
| DB connection refused | DB host/port in `DB_URL`; same Docker network / k8s namespace; PostgreSQL ready before MDM (Compose `depends_on` does not wait for readiness — the app retries via pool, or restart once) |
| Health check failing | App still migrating (Flyway) — wait; check logs |
| UDIL operations fail | `UDIL_DEFAULT_URL` reachable from inside the container; profile credentials/auth code; profile connection test |
| Profile secrets undecryptable | `MDM_ENCRYPTION_KEY` changed — restore the original key |
