package com.arrowflow.server.persistence

import java.sql.Connection
import java.sql.Date
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate

public class PostgresUserRepository(
    private val db: PostgresDatabase,
) : UserRepository {
    override fun ensureUser(
        uid: String,
        nowMs: Long,
    ): UserRecord =
        db.inTransaction { conn ->
            ensureUserInConn(conn, uid, nowMs)
            findByIdInConn(conn, uid) ?: error("Failed to load ensured user $uid")
        }

    override fun findById(userId: String): UserRecord? = db.withConnection { conn -> findByIdInConn(conn, userId) }

    override fun findByIds(userIds: Collection<String>): Map<String, UserRecord> {
        if (userIds.isEmpty()) return emptyMap()
        return db.withConnection { conn ->
            val arr = conn.createArrayOf("varchar", userIds.toTypedArray())
            conn.prepareStatement(SELECT_USERS_BY_IDS_SQL).use { stmt ->
                stmt.setArray(1, arr)
                stmt.executeQuery().use { rs ->
                    val map = HashMap<String, UserRecord>(userIds.size)
                    while (rs.next()) {
                        val user = mapUser(rs)
                        map[user.id] = user
                    }
                    map
                }
            }
        }
    }

    override fun findByFriendCode(friendCode: String): UserRecord? =
        db.withConnection { conn ->
            conn.prepareStatement(SELECT_USER_BY_FRIEND_CODE_SQL).use { stmt ->
                stmt.setString(1, friendCode)
                stmt.executeQuery().use { rs ->
                    if (rs.next()) mapUser(rs) else null
                }
            }
        }

    override fun updateProfile(
        userId: String,
        displayName: String,
        avatarId: Int,
        country: String,
        nowMs: Long,
    ): UserRecord =
        db.inTransaction { conn ->
            ensureUserInConn(conn, userId, nowMs)
            val nowTs = Timestamp.from(Instant.ofEpochMilli(nowMs))
            conn.prepareStatement(UPDATE_PROFILE_SQL).use { stmt ->
                var idx = 1
                stmt.setString(idx++, displayName)
                stmt.setInt(idx++, avatarId)
                stmt.setString(idx++, country)
                stmt.setTimestamp(idx++, nowTs)
                stmt.setString(idx, userId)
                stmt.executeUpdate()
            }
            findByIdInConn(conn, userId) ?: error("Missing user $userId after update")
        }

    override fun markShadowBanned(
        userId: String,
        nowMs: Long,
    ) {
        db.withConnection { conn ->
            conn.prepareStatement(SHADOW_BAN_SQL).use { stmt ->
                stmt.setTimestamp(1, Timestamp.from(Instant.ofEpochMilli(nowMs)))
                stmt.setString(2, userId)
                stmt.executeUpdate()
            }
        }
    }

    override fun deleteUser(userId: String): Boolean =
        db.withConnection { conn ->
            conn.prepareStatement(DELETE_USER_SQL).use { stmt ->
                stmt.setString(1, userId)
                stmt.executeUpdate() > 0
            }
        }

    private fun ensureUserInConn(
        conn: Connection,
        uid: String,
        nowMs: Long,
    ) {
        val nowTs = Timestamp.from(Instant.ofEpochMilli(nowMs))
        conn.prepareStatement(INSERT_USER_SQL).use { stmt ->
            var idx = 1
            stmt.setString(idx++, uid)
            stmt.setString(idx++, uid)
            stmt.setString(idx++, PersistenceHelpers.defaultDisplayName(uid))
            stmt.setString(idx++, PersistenceHelpers.deterministicFriendCode(uid))
            stmt.setTimestamp(idx++, nowTs)
            stmt.setTimestamp(idx, nowTs)
            stmt.executeUpdate()
        }
        conn.prepareStatement(INSERT_ALL_TIME_SQL).use { stmt ->
            stmt.setString(1, uid)
            stmt.setTimestamp(2, nowTs)
            stmt.executeUpdate()
        }
    }

    private fun findByIdInConn(
        conn: Connection,
        userId: String,
    ): UserRecord? =
        conn.prepareStatement(SELECT_USER_BY_ID_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                if (rs.next()) mapUser(rs) else null
            }
        }

    private fun mapUser(rs: ResultSet): UserRecord =
        UserRecord(
            id = rs.getString("id"),
            firebaseUid = rs.getString("firebase_uid"),
            displayName = rs.getString("display_name"),
            avatarId = rs.getInt("avatar_id"),
            country = rs.getString("country").trim(),
            friendCode = rs.getString("friend_code"),
            shadowBanned = rs.getBoolean("shadow_banned"),
            banned = rs.getBoolean("banned"),
            createdAtMs = rs.getTimestamp("created_at").toInstant().toEpochMilli(),
            updatedAtMs = rs.getTimestamp("updated_at").toInstant().toEpochMilli(),
        )

    private companion object {
        private const val INSERT_USER_SQL =
            "INSERT INTO users (id, firebase_uid, display_name, friend_code, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING"
        private const val INSERT_ALL_TIME_SQL =
            "INSERT INTO all_time (user_id, updated_at) VALUES (?, ?) ON CONFLICT (user_id) DO NOTHING"
        private const val SELECT_USER_BY_ID_SQL =
            "SELECT id, firebase_uid, display_name, avatar_id, country, friend_code, " +
                "shadow_banned, banned, created_at, updated_at FROM users WHERE id = ?"
        private const val SELECT_USERS_BY_IDS_SQL =
            "SELECT id, firebase_uid, display_name, avatar_id, country, friend_code, " +
                "shadow_banned, banned, created_at, updated_at FROM users WHERE id = ANY(?)"
        private const val SELECT_USER_BY_FRIEND_CODE_SQL =
            "SELECT id, firebase_uid, display_name, avatar_id, country, friend_code, " +
                "shadow_banned, banned, created_at, updated_at FROM users WHERE friend_code = ?"
        private const val UPDATE_PROFILE_SQL =
            "UPDATE users SET display_name = ?, avatar_id = ?, country = ?, updated_at = ? WHERE id = ?"
        private const val SHADOW_BAN_SQL =
            "UPDATE users SET shadow_banned = TRUE, updated_at = ? WHERE id = ?"
        private const val DELETE_USER_SQL = "DELETE FROM users WHERE id = ?"
    }
}

public class PostgresDailyRepository(
    private val db: PostgresDatabase,
) : DailyRepository {
    override fun getOrCreateChallenge(challenge: DailyChallengeRecord): DailyChallengeRecord =
        db.inTransaction { conn ->
            val sqlDate = Date.valueOf(LocalDate.parse(challenge.dateUtc))
            conn.prepareStatement(INSERT_CHALLENGE_SQL).use { stmt ->
                var idx = 1
                stmt.setDate(idx++, sqlDate)
                stmt.setLong(idx++, challenge.seed)
                stmt.setString(idx++, challenge.difficultyTag)
                stmt.setInt(idx++, challenge.generatorVersion)
                stmt.setInt(idx++, challenge.parMoves)
                stmt.setLong(idx, challenge.parTimeMs)
                stmt.executeUpdate()
            }
            findChallengeInConn(conn, challenge.dateUtc) ?: challenge
        }

    override fun findChallenge(dateUtc: String): DailyChallengeRecord? =
        db.withConnection { conn -> findChallengeInConn(conn, dateUtc) }

    override fun findUserScore(
        dateUtc: String,
        userId: String,
    ): DailyScoreRecord? = db.withConnection { conn -> findUserScoreInConn(conn, dateUtc, userId) }

    override fun recordDailySubmission(
        score: DailyScoreRecord,
        nowMs: Long,
    ): DailySubmissionOutcome =
        db.inTransaction { conn ->
            val sqlDate = Date.valueOf(LocalDate.parse(score.dateUtc))
            val submittedTs = Timestamp.from(Instant.ofEpochMilli(score.submittedAtMs))
            val inserted =
                conn.prepareStatement(INSERT_SCORE_SQL).use { stmt ->
                    var idx = 1
                    stmt.setDate(idx++, sqlDate)
                    stmt.setString(idx++, score.userId)
                    stmt.setInt(idx++, score.score)
                    stmt.setInt(idx++, score.mistakes)
                    stmt.setInt(idx++, score.moves)
                    stmt.setInt(idx++, score.stars)
                    stmt.setLong(idx++, score.timeMs)
                    stmt.setString(idx++, score.replayHash)
                    stmt.setTimestamp(idx, submittedTs)
                    stmt.executeUpdate()
                }
            if (inserted == 0) {
                val existing =
                    findUserScoreInConn(conn, score.dateUtc, score.userId)
                        ?: error("Concurrent score conflict missing row")
                val (streak, totalStars) = readStreakAndStarsInConn(conn, score.userId)
                return@inTransaction DailySubmissionOutcome(
                    alreadyRanked = true,
                    record = existing,
                    currentStreak = streak,
                    totalStars = totalStars,
                )
            }

            val allTimeState = lockAndReadAllTimeStreak(conn, score.userId)
            val streakUpdate =
                PersistenceHelpers.computeStreakUpdate(
                    currentStreak = allTimeState.currentStreak,
                    bestStreak = allTimeState.bestStreak,
                    lastDailyDate = allTimeState.lastDailyDate,
                    freezesAvailable = allTimeState.freezesAvailable,
                    submittedDateUtc = score.dateUtc,
                    completedDatesProvider = { readCompletedDatesInConn(conn, score.userId) },
                    freezeBridgedDatesProvider = { readFreezeBridgedDatesInConn(conn, score.userId) },
                )
            streakUpdate.addedFreezeBridgeDate?.let { bridged ->
                recordFreezeBridgeInConn(conn, score.userId, bridged, nowMs)
            }
            streakUpdate.refundedFreezeBridgeDate?.let { refunded ->
                deleteFreezeBridgeInConn(conn, score.userId, refunded)
            }
            val totalStars = recomputeTotalStarsInConn(conn, score.userId)
            val nowTs = Timestamp.from(Instant.ofEpochMilli(nowMs))
            conn.prepareStatement(UPDATE_ALL_TIME_STREAK_SQL).use { stmt ->
                var idx = 1
                stmt.setInt(idx++, streakUpdate.newCurrent)
                stmt.setInt(idx++, streakUpdate.newBest)
                stmt.setDate(idx++, Date.valueOf(LocalDate.parse(streakUpdate.newLastDate)))
                stmt.setInt(idx++, streakUpdate.newFreezesAvailable)
                stmt.setInt(idx++, totalStars)
                stmt.setTimestamp(idx++, nowTs)
                stmt.setString(idx, score.userId)
                stmt.executeUpdate()
            }
            DailySubmissionOutcome(
                alreadyRanked = false,
                record = score,
                currentStreak = streakUpdate.newCurrent,
                totalStars = totalStars,
            )
        }

    override fun listPublicDailyScores(
        dateUtc: String,
        countryFilter: String?,
        userIdsFilter: Set<String>?,
    ): List<DailyScoreRankRow> {
        if (userIdsFilter != null && userIdsFilter.isEmpty()) return emptyList()
        return db.withConnection { conn ->
            val sql =
                buildString {
                    append(
                        "SELECT ds.date_utc, u.id, u.display_name, u.avatar_id, u.country, ds.score, ds.submitted_at " +
                            "FROM daily_scores ds JOIN users u ON ds.user_id = u.id " +
                            "WHERE ds.date_utc = ? AND u.banned = FALSE AND u.shadow_banned = FALSE",
                    )
                    if (countryFilter != null) append(" AND u.country = ?")
                    if (userIdsFilter != null) append(" AND ds.user_id = ANY(?)")
                    append(" ORDER BY ds.score DESC, ds.submitted_at ASC, u.id ASC")
                }
            conn.prepareStatement(sql).use { stmt ->
                var paramIdx = 1
                stmt.setDate(paramIdx++, Date.valueOf(LocalDate.parse(dateUtc)))
                if (countryFilter != null) stmt.setString(paramIdx++, countryFilter)
                if (userIdsFilter != null) {
                    stmt.setArray(paramIdx, conn.createArrayOf("varchar", userIdsFilter.toTypedArray()))
                }
                stmt.executeQuery().use { rs ->
                    val rows = ArrayList<DailyScoreRankRow>()
                    while (rs.next()) {
                        rows.add(mapRankRow(rs))
                    }
                    rows
                }
            }
        }
    }

    override fun listAllPublicDailyScoresSince(minDateUtc: String): List<DailyScoreRankRow> =
        db.withConnection { conn ->
            conn.prepareStatement(SELECT_ALL_PUBLIC_SINCE_SQL).use { stmt ->
                stmt.setDate(1, Date.valueOf(LocalDate.parse(minDateUtc)))
                stmt.executeQuery().use { rs ->
                    val rows = ArrayList<DailyScoreRankRow>()
                    while (rs.next()) {
                        rows.add(mapRankRow(rs))
                    }
                    rows
                }
            }
        }

    private fun findChallengeInConn(
        conn: Connection,
        dateUtc: String,
    ): DailyChallengeRecord? =
        conn.prepareStatement(SELECT_CHALLENGE_SQL).use { stmt ->
            stmt.setDate(1, Date.valueOf(LocalDate.parse(dateUtc)))
            stmt.executeQuery().use { rs ->
                if (!rs.next()) return null
                DailyChallengeRecord(
                    dateUtc = rs.getDate("date_utc").toLocalDate().toString(),
                    seed = rs.getLong("seed"),
                    difficultyTag = rs.getString("difficulty_tag"),
                    generatorVersion = rs.getInt("generator_version"),
                    parMoves = rs.getInt("par_moves"),
                    parTimeMs = rs.getLong("par_time_ms"),
                )
            }
        }

    private fun findUserScoreInConn(
        conn: Connection,
        dateUtc: String,
        userId: String,
    ): DailyScoreRecord? =
        conn.prepareStatement(SELECT_USER_SCORE_SQL).use { stmt ->
            stmt.setDate(1, Date.valueOf(LocalDate.parse(dateUtc)))
            stmt.setString(2, userId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) return null
                DailyScoreRecord(
                    dateUtc = rs.getDate("date_utc").toLocalDate().toString(),
                    userId = rs.getString("user_id"),
                    score = rs.getInt("score"),
                    mistakes = rs.getInt("mistakes"),
                    moves = rs.getInt("moves"),
                    stars = rs.getInt("stars"),
                    timeMs = rs.getLong("time_ms"),
                    replayHash = rs.getString("replay_hash").trim(),
                    submittedAtMs = rs.getTimestamp("submitted_at").toInstant().toEpochMilli(),
                )
            }
        }

    private fun readStreakAndStarsInConn(
        conn: Connection,
        userId: String,
    ): Pair<Int, Int> =
        conn.prepareStatement(SELECT_STREAK_STARS_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                if (rs.next()) rs.getInt("current_streak") to rs.getInt("total_stars") else 0 to 0
            }
        }

    private data class StreakRow(
        val currentStreak: Int,
        val bestStreak: Int,
        val lastDailyDate: String?,
        val freezesAvailable: Int,
    )

    private fun lockAndReadAllTimeStreak(
        conn: Connection,
        userId: String,
    ): StreakRow =
        conn.prepareStatement(LOCK_STREAK_ROW_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                if (rs.next()) {
                    StreakRow(
                        currentStreak = rs.getInt("current_streak"),
                        bestStreak = rs.getInt("best_streak"),
                        lastDailyDate = rs.getDate("last_daily_date")?.toLocalDate()?.toString(),
                        freezesAvailable = rs.getInt("streak_freezes"),
                    )
                } else {
                    StreakRow(0, 0, null, 0)
                }
            }
        }

    private fun readCompletedDatesInConn(
        conn: Connection,
        userId: String,
    ): Set<LocalDate> =
        conn.prepareStatement(SELECT_COMPLETED_DATES_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                val dates = HashSet<LocalDate>()
                while (rs.next()) {
                    dates.add(rs.getDate("date_utc").toLocalDate())
                }
                dates
            }
        }

    private fun readFreezeBridgedDatesInConn(
        conn: Connection,
        userId: String,
    ): Set<LocalDate> =
        conn.prepareStatement(SELECT_FREEZE_BRIDGES_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                val dates = HashSet<LocalDate>()
                while (rs.next()) {
                    val raw = rs.getString("reason").removePrefix(PersistenceHelpers.STREAK_FREEZE_REASON_PREFIX)
                    runCatching { LocalDate.parse(raw) }.getOrNull()?.let(dates::add)
                }
                dates
            }
        }

    private fun recordFreezeBridgeInConn(
        conn: Connection,
        userId: String,
        bridgedDate: LocalDate,
        nowMs: Long,
    ) {
        val dateStr = bridgedDate.toString()
        conn.prepareStatement(INSERT_FREEZE_BRIDGE_SQL).use { stmt ->
            var idx = 1
            stmt.setString(idx++, userId)
            stmt.setString(idx++, "${PersistenceHelpers.STREAK_FREEZE_DELTA_PREFIX}$dateStr")
            stmt.setString(idx++, "${PersistenceHelpers.STREAK_FREEZE_REASON_PREFIX}$dateStr")
            stmt.setLong(idx, nowMs)
            stmt.executeUpdate()
        }
    }

    private fun deleteFreezeBridgeInConn(
        conn: Connection,
        userId: String,
        bridgedDate: LocalDate,
    ) {
        conn.prepareStatement(DELETE_FREEZE_BRIDGE_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.setString(2, "${PersistenceHelpers.STREAK_FREEZE_REASON_PREFIX}$bridgedDate")
            stmt.executeUpdate()
        }
    }

    private fun recomputeTotalStarsInConn(
        conn: Connection,
        userId: String,
    ): Int =
        conn.prepareStatement(RECOMPUTE_TOTAL_STARS_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.setString(2, userId)
            stmt.executeQuery().use { rs ->
                if (rs.next()) rs.getInt(1) else 0
            }
        }

    private fun mapRankRow(rs: ResultSet): DailyScoreRankRow =
        DailyScoreRankRow(
            dateUtc = rs.getDate("date_utc").toLocalDate().toString(),
            userId = rs.getString("id"),
            displayName = rs.getString("display_name"),
            avatarId = rs.getInt("avatar_id"),
            country = rs.getString("country").trim(),
            score = rs.getInt("score"),
            submittedAtMs = rs.getTimestamp("submitted_at").toInstant().toEpochMilli(),
        )

    private companion object {
        private const val INSERT_CHALLENGE_SQL =
            "INSERT INTO daily_challenges " +
                "(date_utc, seed, difficulty_tag, generator_version, par_moves, par_time_ms) " +
                "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (date_utc) DO NOTHING"
        private const val SELECT_CHALLENGE_SQL =
            "SELECT date_utc, seed, difficulty_tag, generator_version, par_moves, par_time_ms " +
                "FROM daily_challenges WHERE date_utc = ?"
        private const val INSERT_SCORE_SQL =
            "INSERT INTO daily_scores " +
                "(date_utc, user_id, score, mistakes, moves, stars, time_ms, replay_hash, submitted_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (date_utc, user_id) DO NOTHING"
        private const val SELECT_USER_SCORE_SQL =
            "SELECT date_utc, user_id, score, mistakes, moves, stars, time_ms, replay_hash, submitted_at " +
                "FROM daily_scores WHERE date_utc = ? AND user_id = ?"
        private const val SELECT_STREAK_STARS_SQL =
            "SELECT current_streak, total_stars FROM all_time WHERE user_id = ?"
        private const val LOCK_STREAK_ROW_SQL =
            "SELECT current_streak, best_streak, last_daily_date, streak_freezes " +
                "FROM all_time WHERE user_id = ? FOR UPDATE"
        private const val SELECT_COMPLETED_DATES_SQL =
            "SELECT date_utc FROM daily_scores WHERE user_id = ?"
        private const val SELECT_FREEZE_BRIDGES_SQL =
            "SELECT reason FROM inventory_deltas WHERE user_id = ? AND reason LIKE 'streak_freeze:%'"
        private const val INSERT_FREEZE_BRIDGE_SQL =
            "INSERT INTO inventory_deltas (user_id, delta_id, item_type, amount, reason, created_at_ms) " +
                "VALUES (?, ?, 'STREAK_FREEZES', -1, ?, ?) ON CONFLICT (user_id, delta_id) DO NOTHING"
        private const val DELETE_FREEZE_BRIDGE_SQL =
            "DELETE FROM inventory_deltas WHERE user_id = ? AND reason = ?"
        private const val RECOMPUTE_TOTAL_STARS_SQL =
            "SELECT COALESCE((SELECT SUM(best_stars) FROM campaign_progress WHERE user_id = ?), 0) + " +
                "COALESCE((SELECT SUM(stars) FROM daily_scores WHERE user_id = ?), 0)"
        private const val UPDATE_ALL_TIME_STREAK_SQL =
            "UPDATE all_time SET current_streak = ?, best_streak = ?, last_daily_date = ?, " +
                "streak_freezes = ?, total_stars = ?, updated_at = ? WHERE user_id = ?"
        private const val SELECT_ALL_PUBLIC_SINCE_SQL =
            "SELECT ds.date_utc, u.id, u.display_name, u.avatar_id, u.country, ds.score, ds.submitted_at " +
                "FROM daily_scores ds JOIN users u ON ds.user_id = u.id " +
                "WHERE ds.date_utc >= ? AND u.banned = FALSE AND u.shadow_banned = FALSE " +
                "ORDER BY ds.date_utc DESC, ds.score DESC, ds.submitted_at ASC"
    }
}
