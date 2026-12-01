# ArrowFlow Backend Operations Runbook

## 1. Local Development (`docker-compose`)

1. Start PostgreSQL 16, Redis 7, and the Ktor server from `server/`:
   ```bash
   cd server
   docker compose up --build
   ```
2. Verify liveness & readiness:
   ```bash
   curl -s http://localhost:8080/health
   curl -s http://localhost:8080/ready
   ```
3. Run Docker-free unit + contract + 500 sub/sec Netty load tests:
   ```bash
   ./gradlew :server:test :e2e-tests:server-api:contractTest --no-daemon
   ```
4. Run Testcontainers PostgreSQL + Redis integration tests (requires running Docker daemon):
   ```bash
   ./gradlew :server:integrationTest -PwithDocker=true --no-daemon
   ```

## 2. Cloud Run Deployment

1. Ensure GCP Secret Manager contains:
   - `arrowflow-daily-salt` (64+ char random salt; rotate only when bumping `ARROWFLOW_GENERATOR_VERSION`)
   - `arrowflow-db-url`, `arrowflow-db-user`, `arrowflow-db-password` (Cloud SQL PostgreSQL 16)
   - `arrowflow-redis-url` (Memorystore Redis 7 private IP URI)
2. Deploy via `server/infra/deploy_cloud_run.sh`:
   ```bash
   export GCP_PROJECT_ID=your-gcp-project
   export GCP_REGION=asia-south1
   bash server/infra/deploy_cloud_run.sh
   ```
3. Scaling defaults:
   - Container port `8080`, `512Mi` RAM, `1 vCPU`, `concurrency=80`.
   - `MIN_INSTANCES=0` for staging/dev, `MIN_INSTANCES=1` and `MAX_INSTANCES=10` recommended for launch to eliminate cold-start latency on daily rollover.
   - Startup/readiness probe hits `GET /ready`; liveness probe hits `GET /health`.

## 3. Redis Rebuild Procedure (`FLUSHALL` / Failover)

Redis stores sorted sets `lb:daily:{yyyy-MM-dd}` (35-day TTL = `3,024,000s`) and `lb:alltime`, plus 60-second read caches (`cache:lb:*`). PostgreSQL (`daily_scores` and `all_time`) is always authoritative.

If Redis suffers eviction, failover, or `FLUSHALL`:
1. Confirm Postgres health via `SELECT 1` and verify `GET /ready` status.
2. Trigger `LeaderboardService.rebuildFromPostgres()` via the maintenance job / startup hook:
   - Clears stale `lb:daily:*`, `lb:alltime`, and `cache:lb:*`.
   - Queries `daily_scores JOIN users` for the last 35 UTC days (`banned = FALSE AND shadow_banned = FALSE`) and repopulates `lb:daily:{date}` with `3,024,000s` TTL and tie-broken composite scores.
   - Queries `all_time JOIN users` (`banned = FALSE AND shadow_banned = FALSE`) and repopulates `lb:alltime`.
3. Verify `ZCARD lb:alltime` and `TTL lb:daily:{today}` (`<= 3024000`, `> 0`).

## 4. PostgreSQL Backup, Restore & Migrations

- **Migrations**: Flyway (`classpath:db/migration/V1__init.sql`) runs automatically on `PostgresDatabase.migrate()` at startup. Always add forward-only `V2__*.sql` migrations; never modify committed `V1__init.sql`.
- **Automated Backups**: Enable Cloud SQL daily automated backups (7-day retention) + Point-in-Time Recovery (PITR) write-ahead logs.
- **Restore Drill**:
  1. Restore backup into a new Cloud SQL clone instance.
  2. Point staging `DATABASE_URL` to the clone and verify row counts (`users`, `daily_scores`, `purchases`).
  3. Run `rebuildFromPostgres()` against staging Redis before promoting traffic.

## 5. Moderation, Key Rotation & Account Deletion

- **Shadow-Banning**: Users crossing `ARROWFLOW_REPORT_SHADOW_BAN_THRESHOLD` (default `3` distinct reporters) are automatically marked `users.shadow_banned = TRUE` and evicted from Redis ZSETs.
- **Salt / Key Rotation**:
  - `ARROWFLOW_DAILY_SALT` determines `SeedHasher.dailySeed(...)`. Never rotate mid-day; if rotated, increment `ARROWFLOW_GENERATOR_VERSION` simultaneously so stored `daily_challenges.generator_version` keeps historical 24h-grace submissions deterministic.
- **Account Deletion (`DELETE /v1/profile`)**:
  - Cascades deletion across `users`, `daily_scores`, `all_time`, `campaign_progress`, `inventory_deltas`, `friends`, `purchases`, and `abuse_reports` (`ON DELETE CASCADE`), and purges `userId` from Redis `lb:alltime`, `lb:daily:*`, and read caches.

## 6. Monitoring & Alert Thresholds

| Signal | Warning | Critical | Action |
|---|---|---|---|
| Cloud Run `5xx` error rate | `> 0.5%` for 5m | `> 2.0%` for 5m | Inspect logs for DB/Redis timeouts; check `/ready` |
| `/v1/daily/submit` `422` rate | `> 10%` | `> 25%` | Verify client/server `generatorVersion` & `DAILY_SEED_SALT` parity |
| `/v1/billing/verify` failures | `> 5%` | `> 15%` | Check Play Developer API quota & service account IAM |
| Memorystore Redis memory | `> 70%` | `> 85%` | Verify 35-day TTL on `lb:daily:*` keys; scale Redis tier |
| Cloud SQL CPU / Connections | `> 70%` | `> 85%` | Tune `HikariCP` pool size vs `max_connections` |
| Daily GCP Billing Budget | `50%` / `80%` | `100%` | Review Cloud Run `max-instances` & `leaderboardKillSwitch` |
