# ArrowFlow Backend API Reference

Machine-readable specification: [`docs/openapi.yaml`](./openapi.yaml)

## Authentication & Security Headers

- **`Authorization: Bearer <firebase_id_token>`**: Required on all `/v1/*` routes except `GET /v1/config`.
- **`X-Play-Integrity-Token: <token>`**: Required on `POST /v1/daily/submit` and `POST /v1/billing/verify` (alternatively accepted via JSON body field `integrityToken`).
- **`X-Firebase-AppCheck: <token>`**: Verified when `ARROWFLOW_APPCHECK_ENFORCE=true`.
- **Rate Limits**:
  - Per IP: `120 req / min` (`ARROWFLOW_RATE_IP_PER_MIN`)
  - Per User: `60 req / min` (`ARROWFLOW_RATE_USER_PER_MIN`)
  - Submit & Billing per User: `10 req / min` (`ARROWFLOW_RATE_SUBMIT_PER_MIN`)
  - Exceeding any limit returns HTTP `429` with `Retry-After: <seconds>` and `code: "RATE_LIMITED"`.

## Uniform Error Envelope

All `4xx`/`5xx` errors return JSON:

```json
{
  "error": {
    "code": "STRING_ENUM_CODE",
    "message": "Human-readable description",
    "field": "optionalFieldName",
    "retryAfterSeconds": 60
  }
}
```

| HTTP Status | Error Codes |
|---|---|
| `400` | `INVALID_REQUEST`, `INVALID_DATE`, `INVALID_SCOPE`, `INVALID_DISPLAY_NAME`, `SUBMISSION_WINDOW_EXPIRED`, `SELF_ACTION_NOT_ALLOWED`, `UNSUPPORTED_PRODUCT` |
| `401` | `UNAUTHORIZED` |
| `403` | `INTEGRITY_FAILED`, `ACCOUNT_BANNED`, `BILLING_VERIFICATION_FAILED` |
| `404` | `NOT_FOUND`, `USER_NOT_FOUND`, `FRIEND_CODE_NOT_FOUND` |
| `409` | `PURCHASE_TOKEN_CONFLICT`, `ALREADY_FRIENDS` |
| `422` | `REPLAY_INVALID`, `REPLAY_IMPLAUSIBLE_TIMING`, `REPLAY_INCOMPLETE` |
| `429` | `RATE_LIMITED` |
| `503` | `SERVICE_UNAVAILABLE`, `FEATURE_DISABLED` |

## Endpoints

| Method | Path | Auth | Purpose |
|---|---|---|---|
| `GET` | `/health` | No | Liveness probe (`status`, `serverTimeMs`) |
| `GET` | `/ready` | No | Readiness probe (`SELECT 1` Postgres + `PING` Redis, `503` if down) |
| `GET` | `/v1/daily/today` | Bearer | UTC date, `SeedHasher.dailySeed`, weekday difficulty, par moves/time |
| `POST` | `/v1/daily/submit` | Bearer + Integrity | Authoritative replay validation, anti-cheat, score, rank, streak |
| `GET` | `/v1/leaderboard/daily` | Bearer | Daily leaderboard (`date`, `scope=global\|country\|friends`, `limit=1..100`, `around=me`) |
| `GET` | `/v1/leaderboard/alltime` | Bearer | All-time stars leaderboard (`scope`, `limit`, `around=me`) |
| `GET` | `/v1/progress` | Bearer | Merged campaign progress, inventory, and daily streak |
| `POST` | `/v1/progress/sync` | Bearer | Monotonic `max(level, stars)` merge + idempotent `inventoryDeltas` |
| `POST` | `/v1/profile` | Bearer | Update display name (`DefaultProfanityFilter`), `avatarId`, ISO `country` |
| `POST` | `/v1/profile/report` | Bearer | Report abusive user (auto shadow-bans above threshold) |
| `DELETE` | `/v1/profile` | Bearer | Permanent GDPR/Play Data Safety deletion (DB cascade + Redis purge) |
| `GET` | `/v1/friends` | Bearer | Friend code, invite URL, friend list with today's score & total stars |
| `POST` | `/v1/friends` | Bearer | Bidirectional friend connection via `friendCode` or `friendUserId` |
| `DELETE` | `/v1/friends/{friendId}` | Bearer | Bidirectional friend removal |
| `POST` | `/v1/billing/verify` | Bearer + Integrity | Idempotent Google Play verification (`PURCHASED`/`PENDING`/`VOIDED`), refund revocation |
| `GET` | `/v1/config` | No | `minSupportedVersion`, `maintenanceMode`, kill switches |

## Daily Challenge Schedule & Scoring

- **Weekday Difficulty Schedule (UTC)**:
  - Monday: `EASY` (`1500ms`/arrow par)
  - Tuesday, Wednesday: `MEDIUM` (`1800ms`/arrow par)
  - Thursday, Friday: `HARD` (`2200ms`/arrow par)
  - Saturday: `EXPERT` (`2600ms`/arrow par)
  - Sunday: `EXPERT_SHOWCASE` (`2600ms`/arrow par)
- **Replay Anti-Cheat**:
  - Rejects empty taps, negative or decreasing `tMs`, unknown `arrowId`, post-terminal taps, tap intervals `< 120ms`, completion times `< (parMoves - 1) * 120ms`, and incomplete/lost games.
- **Score Formula**:
  - `timePenalty = min(400, max(0, floor(((timeMs - parTimeMs) / parTimeMs) * 100)))`
  - `perfectBonus = if (mistakes == 0) 150 else 0`
  - `score = max(0, 1000 - 40 * mistakes - timePenalty + perfectBonus)`
- **Ranked Attempts & Offline Grace**:
  - Only the first valid winning submission per `(date_utc, user_id)` is ranked (`alreadyRanked = false`); subsequent replays return `alreadyRanked = true` with the original ranked score/rank without double-counting streak.
  - Offline submissions are accepted up to 24 hours after `dateUtc` ends (`23:59:59Z + 24h`).
