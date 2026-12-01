package com.arrowflow.server.persistence

import com.arrowflow.server.domain.ApiException
import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.InventoryDto
import com.arrowflow.server.domain.StreakDto
import io.ktor.http.HttpStatusCode
import java.sql.Connection
import java.sql.Date
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

public class PostgresProgressRepository(
    private val db: PostgresDatabase,
) : ProgressRepository {
    override fun getProgress(userId: String): UserProgressRecord =
        db.withConnection { conn ->
            val allTime = readAllTimeRow(conn, userId)
            val stars = readCampaignStars(conn, userId)
            UserProgressRecord(
                maxLevel = allTime.maxLevel,
                levelStars = stars,
                inventory = allTime.inventory,
                streak = allTime.streak,
                totalStars = allTime.totalStars,
                removeAds = allTime.removeAds,
                starterPackOwned = allTime.starterPackOwned,
            )
        }

    override fun syncProgress(
        userId: String,
        maxLevel: Int,
        levelStars: Map<Int, Int>,
        inventoryDeltas: List<InventoryDeltaDto>,
        nowMs: Long,
    ): ProgressSyncOutcome =
        db.inTransaction { conn ->
            val current = lockAllTimeRow(conn, userId)
            val acc =
                InventoryAccumulator(
                    coins = current.inventory.coins,
                    hints = current.inventory.hints,
                    undos = current.inventory.undos,
                    lives = current.inventory.lives,
                    streakFreezes = current.inventory.streakFreezes,
                    unlockedThemes = LinkedHashSet(current.inventory.unlockedThemes),
                )
            for (delta in inventoryDeltas) {
                if (insertDeltaIfNew(conn, userId, delta) > 0) {
                    acc.apply(delta)
                }
            }

            val nowTs = Timestamp.from(Instant.ofEpochMilli(nowMs))
            upsertCampaignStars(conn, userId, levelStars, nowTs)

            val mergedMaxLevel = maxOf(current.maxLevel, maxLevel)
            val totalStars = recomputeTotalStars(conn, userId)
            val levelsCompleted = countLevelsCompleted(conn, userId)
            updateAllTimeProgress(conn, userId, mergedMaxLevel, totalStars, levelsCompleted, acc, nowTs)

            ProgressSyncOutcome(
                mergedMaxLevel = mergedMaxLevel,
                mergedLevelStars = readCampaignStars(conn, userId),
                inventory = acc.toDto(),
                totalStars = totalStars,
            )
        }

    override fun listPublicAllTimeRanks(
        countryFilter: String?,
        userIdsFilter: Set<String>?,
    ): List<AllTimeRankRow> {
        if (userIdsFilter != null && userIdsFilter.isEmpty()) return emptyList()
        return db.withConnection { conn ->
            val sql =
                buildString {
                    append(
                        "SELECT u.id, u.display_name, u.avatar_id, u.country, a.total_stars, a.updated_at " +
                            "FROM all_time a JOIN users u ON a.user_id = u.id " +
                            "WHERE u.banned = FALSE AND u.shadow_banned = FALSE",
                    )
                    if (countryFilter != null) append(" AND u.country = ?")
                    if (userIdsFilter != null) append(" AND a.user_id = ANY(?)")
                    append(" ORDER BY a.total_stars DESC, a.updated_at ASC, u.id ASC")
                }
            conn.prepareStatement(sql).use { stmt ->
                var idx = 1
                if (countryFilter != null) stmt.setString(idx++, countryFilter)
                if (userIdsFilter != null) {
                    stmt.setArray(idx, conn.createArrayOf("varchar", userIdsFilter.toTypedArray()))
                }
                stmt.executeQuery().use { rs ->
                    val rows = ArrayList<AllTimeRankRow>()
                    while (rs.next()) {
                        rows.add(
                            AllTimeRankRow(
                                userId = rs.getString("id"),
                                displayName = rs.getString("display_name"),
                                avatarId = rs.getInt("avatar_id"),
                                country = rs.getString("country").trim(),
                                totalStars = rs.getInt("total_stars"),
                                updatedAtMs = rs.getTimestamp("updated_at").toInstant().toEpochMilli(),
                            ),
                        )
                    }
                    rows
                }
            }
        }
    }

    private fun upsertCampaignStars(
        conn: Connection,
        userId: String,
        levelStars: Map<Int, Int>,
        nowTs: Timestamp,
    ) {
        if (levelStars.isEmpty()) return
        conn.prepareStatement(UPSERT_CAMPAIGN_STARS_SQL).use { stmt ->
            for ((levelIdx, stars) in levelStars) {
                var idx = 1
                stmt.setString(idx++, userId)
                stmt.setInt(idx++, levelIdx)
                stmt.setInt(idx++, stars)
                stmt.setTimestamp(idx, nowTs)
                stmt.addBatch()
            }
            stmt.executeBatch()
        }
    }

    private fun updateAllTimeProgress(
        conn: Connection,
        userId: String,
        mergedMaxLevel: Int,
        totalStars: Int,
        levelsCompleted: Int,
        acc: InventoryAccumulator,
        nowTs: Timestamp,
    ) {
        conn.prepareStatement(UPDATE_ALL_TIME_PROGRESS_SQL).use { stmt ->
            var idx = 1
            stmt.setInt(idx++, mergedMaxLevel)
            stmt.setInt(idx++, totalStars)
            stmt.setInt(idx++, levelsCompleted)
            stmt.setInt(idx++, acc.coins)
            stmt.setInt(idx++, acc.hints)
            stmt.setInt(idx++, acc.undos)
            stmt.setInt(idx++, acc.lives)
            stmt.setInt(idx++, acc.streakFreezes)
            stmt.setString(idx++, PersistenceHelpers.encodeThemes(acc.unlockedThemes))
            stmt.setTimestamp(idx++, nowTs)
            stmt.setString(idx, userId)
            stmt.executeUpdate()
        }
    }

    private fun insertDeltaIfNew(
        conn: Connection,
        userId: String,
        delta: InventoryDeltaDto,
    ): Int =
        conn.prepareStatement(INSERT_DELTA_SQL).use { stmt ->
            var idx = 1
            stmt.setString(idx++, userId)
            stmt.setString(idx++, delta.deltaId)
            stmt.setString(idx++, delta.itemType)
            stmt.setInt(idx++, delta.amount)
            stmt.setString(idx++, delta.reason)
            stmt.setLong(idx, delta.createdAtMs)
            stmt.executeUpdate()
        }

    private fun readCampaignStars(
        conn: Connection,
        userId: String,
    ): Map<Int, Int> =
        conn.prepareStatement(SELECT_CAMPAIGN_STARS_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                val map = LinkedHashMap<Int, Int>()
                while (rs.next()) {
                    map[rs.getInt("level_index")] = rs.getInt("best_stars")
                }
                map
            }
        }

    private fun recomputeTotalStars(
        conn: Connection,
        userId: String,
    ): Int =
        conn.prepareStatement(RECOMPUTE_TOTAL_STARS_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.setString(2, userId)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }

    private fun countLevelsCompleted(
        conn: Connection,
        userId: String,
    ): Int =
        conn.prepareStatement(COUNT_COMPLETED_LEVELS_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }

    private data class AllTimeRowData(
        val maxLevel: Int,
        val totalStars: Int,
        val inventory: InventoryDto,
        val streak: StreakDto,
        val removeAds: Boolean,
        val starterPackOwned: Boolean,
    )

    private fun readAllTimeRow(
        conn: Connection,
        userId: String,
    ): AllTimeRowData = queryAllTimeRow(conn, userId, SELECT_ALL_TIME_SQL)

    private fun lockAllTimeRow(
        conn: Connection,
        userId: String,
    ): AllTimeRowData = queryAllTimeRow(conn, userId, LOCK_ALL_TIME_SQL)

    private fun queryAllTimeRow(
        conn: Connection,
        userId: String,
        sql: String,
    ): AllTimeRowData =
        conn.prepareStatement(sql).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) {
                    error("Missing all_time row for user $userId")
                }
                val themes = PersistenceHelpers.decodeThemes(rs.getString("unlocked_themes"))
                val freezes = rs.getInt("streak_freezes")
                AllTimeRowData(
                    maxLevel = rs.getInt("max_level"),
                    totalStars = rs.getInt("total_stars"),
                    inventory =
                        InventoryDto(
                            coins = rs.getInt("coins"),
                            hints = rs.getInt("hints"),
                            undos = rs.getInt("undos"),
                            lives = rs.getInt("lives"),
                            streakFreezes = freezes,
                            unlockedThemes = themes.toList(),
                        ),
                    streak =
                        StreakDto(
                            current = rs.getInt("current_streak"),
                            best = rs.getInt("best_streak"),
                            lastCompletedDateUtc = rs.getDate("last_daily_date")?.toLocalDate()?.toString(),
                            freezesAvailable = freezes,
                        ),
                    removeAds = rs.getBoolean("remove_ads"),
                    starterPackOwned = rs.getBoolean("starter_pack_owned"),
                )
            }
        }

    private companion object {
        private const val SELECT_ALL_TIME_SQL =
            "SELECT max_level, total_stars, current_streak, best_streak, last_daily_date, " +
                "coins, hints, undos, lives, streak_freezes, unlocked_themes, remove_ads, starter_pack_owned " +
                "FROM all_time WHERE user_id = ?"
        private const val LOCK_ALL_TIME_SQL = "$SELECT_ALL_TIME_SQL FOR UPDATE"
        private const val SELECT_CAMPAIGN_STARS_SQL =
            "SELECT level_index, best_stars FROM campaign_progress WHERE user_id = ? ORDER BY level_index ASC"
        private const val INSERT_DELTA_SQL =
            "INSERT INTO inventory_deltas (user_id, delta_id, item_type, amount, reason, created_at_ms) " +
                "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (user_id, delta_id) DO NOTHING"
        private const val UPSERT_CAMPAIGN_STARS_SQL =
            "INSERT INTO campaign_progress (user_id, level_index, best_stars, updated_at) " +
                "VALUES (?, ?, ?, ?) ON CONFLICT (user_id, level_index) DO UPDATE " +
                "SET best_stars = GREATEST(campaign_progress.best_stars, EXCLUDED.best_stars), " +
                "updated_at = EXCLUDED.updated_at"
        private const val RECOMPUTE_TOTAL_STARS_SQL =
            "SELECT COALESCE((SELECT SUM(best_stars) FROM campaign_progress WHERE user_id = ?), 0) + " +
                "COALESCE((SELECT SUM(stars) FROM daily_scores WHERE user_id = ?), 0)"
        private const val COUNT_COMPLETED_LEVELS_SQL =
            "SELECT COUNT(*) FROM campaign_progress WHERE user_id = ? AND best_stars > 0"
        private const val UPDATE_ALL_TIME_PROGRESS_SQL =
            "UPDATE all_time SET max_level = ?, total_stars = ?, levels_completed = ?, " +
                "coins = ?, hints = ?, undos = ?, lives = ?, streak_freezes = ?, " +
                "unlocked_themes = ?, updated_at = ? WHERE user_id = ?"
    }
}

public class PostgresBillingRepository(
    private val db: PostgresDatabase,
) : BillingRepository {
    override fun findPurchaseByToken(purchaseToken: String): PurchaseRecord? =
        db.withConnection { conn ->
            conn.prepareStatement(SELECT_BY_TOKEN_SQL).use { stmt ->
                stmt.setString(1, purchaseToken)
                stmt.executeQuery().use { rs ->
                    if (!rs.next()) return@withConnection null
                    PurchaseRecord(
                        id = rs.getString("id"),
                        userId = rs.getString("user_id"),
                        productId = rs.getString("product_id"),
                        purchaseToken = rs.getString("purchase_token"),
                        state = BillingState.valueOf(rs.getString("state")),
                        grantedAtMs = rs.getTimestamp("granted_at").toInstant().toEpochMilli(),
                        updatedAtMs = rs.getTimestamp("updated_at").toInstant().toEpochMilli(),
                    )
                }
            }
        }

    override fun applyVerification(
        userId: String,
        productId: String,
        purchaseToken: String,
        newState: BillingState,
        nowMs: Long,
    ): BillingApplyOutcome =
        db.inTransaction { conn ->
            val nowTs = Timestamp.from(Instant.ofEpochMilli(nowMs))
            val existing = acquireOrInsertPurchaseRow(conn, userId, productId, purchaseToken, newState, nowTs)
            val wasPurchased = existing?.state == BillingState.PURCHASED
            val entitlements = PersistenceHelpers.entitlementsForProduct(productId)
            when (newState) {
                BillingState.PENDING -> BillingApplyOutcome(false, BillingState.PENDING, emptyList(), 0)
                BillingState.PURCHASED -> {
                    if (!wasPurchased) {
                        grantConsumablesInConn(conn, userId, productId)
                    }
                    recomputeEntitlementsInConn(conn, userId, nowTs)
                    BillingApplyOutcome(true, BillingState.PURCHASED, entitlements, 0)
                }
                BillingState.VOIDED -> {
                    recomputeEntitlementsInConn(conn, userId, nowTs)
                    BillingApplyOutcome(false, BillingState.VOIDED, emptyList(), 0)
                }
            }
        }

    private fun acquireOrInsertPurchaseRow(
        conn: Connection,
        userId: String,
        productId: String,
        purchaseToken: String,
        newState: BillingState,
        nowTs: Timestamp,
    ): PurchaseRecord? {
        var existing = findPurchaseInConnForUpdate(conn, purchaseToken)
        if (existing == null) {
            val inserted = insertPurchaseIfAbsent(conn, userId, productId, purchaseToken, newState, nowTs)
            if (inserted > 0) {
                return null
            }
            existing =
                findPurchaseInConnForUpdate(conn, purchaseToken)
                    ?: error("Concurrent purchase conflict missing row")
        }
        validatePurchaseOwnership(existing, userId, productId)
        updatePurchaseState(conn, purchaseToken, newState, nowTs)
        return existing
    }

    private fun validatePurchaseOwnership(
        existing: PurchaseRecord,
        userId: String,
        productId: String,
    ) {
        if (existing.userId != userId) {
            throw ApiException(
                HttpStatusCode.Conflict,
                "PURCHASE_TOKEN_CONFLICT",
                "Purchase token belongs to another account",
            )
        }
        if (existing.productId != productId) {
            throw ApiException(
                HttpStatusCode.Conflict,
                "PURCHASE_TOKEN_CONFLICT",
                "Purchase token is already bound to a different product",
                field = "productId",
            )
        }
    }

    private fun insertPurchaseIfAbsent(
        conn: Connection,
        userId: String,
        productId: String,
        purchaseToken: String,
        newState: BillingState,
        nowTs: Timestamp,
    ): Int =
        conn.prepareStatement(INSERT_PURCHASE_SQL).use { stmt ->
            var idx = 1
            stmt.setString(idx++, UUID.randomUUID().toString())
            stmt.setString(idx++, userId)
            stmt.setString(idx++, productId)
            stmt.setString(idx++, purchaseToken)
            stmt.setString(idx++, newState.name)
            stmt.setTimestamp(idx++, nowTs)
            stmt.setTimestamp(idx, nowTs)
            stmt.executeUpdate()
        }

    private fun updatePurchaseState(
        conn: Connection,
        purchaseToken: String,
        newState: BillingState,
        nowTs: Timestamp,
    ) {
        conn.prepareStatement(UPDATE_PURCHASE_STATE_SQL).use { stmt ->
            var idx = 1
            stmt.setString(idx++, newState.name)
            stmt.setTimestamp(idx++, nowTs)
            stmt.setString(idx, purchaseToken)
            stmt.executeUpdate()
        }
    }

    private fun findPurchaseInConnForUpdate(
        conn: Connection,
        purchaseToken: String,
    ): PurchaseRecord? =
        conn.prepareStatement("$SELECT_BY_TOKEN_SQL FOR UPDATE").use { stmt ->
            stmt.setString(1, purchaseToken)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) return null
                PurchaseRecord(
                    id = rs.getString("id"),
                    userId = rs.getString("user_id"),
                    productId = rs.getString("product_id"),
                    purchaseToken = rs.getString("purchase_token"),
                    state = BillingState.valueOf(rs.getString("state")),
                    grantedAtMs = rs.getTimestamp("granted_at").toInstant().toEpochMilli(),
                    updatedAtMs = rs.getTimestamp("updated_at").toInstant().toEpochMilli(),
                )
            }
        }

    private fun grantConsumablesInConn(
        conn: Connection,
        userId: String,
        productId: String,
    ) {
        val addHints =
            when (productId) {
                "starter_pack" -> PersistenceHelpers.STARTER_PACK_GRANTS_COUNT
                "hint_pack_small" -> PersistenceHelpers.CONSUMABLE_PACK_GRANTS_COUNT
                else -> 0
            }
        val addUndos =
            when (productId) {
                "starter_pack" -> PersistenceHelpers.STARTER_PACK_GRANTS_COUNT
                "undo_pack_small" -> PersistenceHelpers.CONSUMABLE_PACK_GRANTS_COUNT
                else -> 0
            }
        if (addHints > 0 || addUndos > 0) {
            conn.prepareStatement(ADD_CONSUMABLES_SQL).use { stmt ->
                stmt.setInt(1, addHints)
                stmt.setInt(2, addUndos)
                stmt.setString(3, userId)
                stmt.executeUpdate()
            }
        }
    }

    private fun recomputeEntitlementsInConn(
        conn: Connection,
        userId: String,
        nowTs: Timestamp,
    ) {
        val activeProducts = HashSet<String>()
        conn.prepareStatement(SELECT_ACTIVE_PRODUCTS_SQL).use { stmt ->
            stmt.setString(1, userId)
            stmt.executeQuery().use { rs ->
                while (rs.next()) {
                    activeProducts.add(rs.getString("product_id"))
                }
            }
        }
        val hasStarter = "starter_pack" in activeProducts
        val hasRemoveAds = hasStarter || ("remove_ads" in activeProducts)
        val hasThemePack = "theme_pack" in activeProducts

        val currentThemesRaw =
            conn.prepareStatement(SELECT_THEMES_SQL).use { stmt ->
                stmt.setString(1, userId)
                stmt.executeQuery().use { rs ->
                    if (rs.next()) rs.getString("unlocked_themes") else "default"
                }
            }
        val themes = PersistenceHelpers.decodeThemes(currentThemesRaw)
        if (hasStarter) themes.add("midnight_neon") else themes.remove("midnight_neon")
        if (hasThemePack) themes.add("theme_pack") else themes.remove("theme_pack")

        conn.prepareStatement(UPDATE_ENTITLEMENTS_SQL).use { stmt ->
            var idx = 1
            stmt.setBoolean(idx++, hasRemoveAds)
            stmt.setBoolean(idx++, hasStarter)
            stmt.setString(idx++, PersistenceHelpers.encodeThemes(themes))
            stmt.setTimestamp(idx++, nowTs)
            stmt.setString(idx, userId)
            stmt.executeUpdate()
        }
    }

    private companion object {
        private const val SELECT_BY_TOKEN_SQL =
            "SELECT id, user_id, product_id, purchase_token, state, granted_at, updated_at " +
                "FROM purchases WHERE purchase_token = ?"
        private const val INSERT_PURCHASE_SQL =
            "INSERT INTO purchases (id, user_id, product_id, purchase_token, state, granted_at, updated_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (purchase_token) DO NOTHING"
        private const val UPDATE_PURCHASE_STATE_SQL =
            "UPDATE purchases SET state = ?, updated_at = ? WHERE purchase_token = ?"
        private const val ADD_CONSUMABLES_SQL =
            "UPDATE all_time SET hints = hints + ?, undos = undos + ? WHERE user_id = ?"
        private const val SELECT_ACTIVE_PRODUCTS_SQL =
            "SELECT DISTINCT product_id FROM purchases WHERE user_id = ? AND state = 'PURCHASED'"
        private const val SELECT_THEMES_SQL =
            "SELECT unlocked_themes FROM all_time WHERE user_id = ? FOR UPDATE"
        private const val UPDATE_ENTITLEMENTS_SQL =
            "UPDATE all_time SET remove_ads = ?, starter_pack_owned = ?, unlocked_themes = ?, updated_at = ? " +
                "WHERE user_id = ?"
    }
}

public class PostgresFriendsRepository(
    private val db: PostgresDatabase,
) : FriendsRepository {
    override fun listFriends(
        userId: String,
        todayUtc: String,
    ): List<FriendRecord> =
        db.withConnection { conn ->
            conn.prepareStatement(LIST_FRIENDS_SQL).use { stmt ->
                stmt.setDate(1, Date.valueOf(LocalDate.parse(todayUtc)))
                stmt.setString(2, userId)
                stmt.executeQuery().use { rs ->
                    val list = ArrayList<FriendRecord>()
                    while (rs.next()) {
                        val todayVal = rs.getObject("today_score")
                        list.add(
                            FriendRecord(
                                userId = rs.getString("id"),
                                displayName = rs.getString("display_name"),
                                avatarId = rs.getInt("avatar_id"),
                                country = rs.getString("country").trim(),
                                todayScore = (todayVal as? Number)?.toInt(),
                                totalStars = rs.getInt("total_stars"),
                            ),
                        )
                    }
                    list
                }
            }
        }

    override fun getFriendIds(userId: String): Set<String> =
        db.withConnection { conn ->
            conn.prepareStatement(SELECT_FRIEND_IDS_SQL).use { stmt ->
                stmt.setString(1, userId)
                stmt.executeQuery().use { rs ->
                    val set = HashSet<String>()
                    while (rs.next()) {
                        set.add(rs.getString("friend_id"))
                    }
                    set
                }
            }
        }

    override fun addFriendBidirectional(
        userId: String,
        friendId: String,
        nowMs: Long,
    ): Boolean =
        db.inTransaction { conn ->
            val nowTs = Timestamp.from(Instant.ofEpochMilli(nowMs))
            val insertedA =
                conn.prepareStatement(INSERT_FRIEND_SQL).use { stmt ->
                    stmt.setString(1, userId)
                    stmt.setString(2, friendId)
                    stmt.setTimestamp(3, nowTs)
                    stmt.executeUpdate()
                }
            conn.prepareStatement(INSERT_FRIEND_SQL).use { stmt ->
                stmt.setString(1, friendId)
                stmt.setString(2, userId)
                stmt.setTimestamp(3, nowTs)
                stmt.executeUpdate()
            }
            insertedA > 0
        }

    override fun removeFriendBidirectional(
        userId: String,
        friendId: String,
    ): Boolean =
        db.inTransaction { conn ->
            conn.prepareStatement(DELETE_FRIEND_BIDIR_SQL).use { stmt ->
                var idx = 1
                stmt.setString(idx++, userId)
                stmt.setString(idx++, friendId)
                stmt.setString(idx++, friendId)
                stmt.setString(idx, userId)
                stmt.executeUpdate() > 0
            }
        }

    private companion object {
        private const val LIST_FRIENDS_SQL =
            "SELECT u.id, u.display_name, u.avatar_id, u.country, ds.score AS today_score, " +
                "COALESCE(a.total_stars, 0) AS total_stars " +
                "FROM friends f " +
                "JOIN users u ON f.friend_id = u.id " +
                "LEFT JOIN all_time a ON a.user_id = u.id " +
                "LEFT JOIN daily_scores ds ON ds.user_id = u.id AND ds.date_utc = ? " +
                "WHERE f.user_id = ? AND u.banned = FALSE AND u.shadow_banned = FALSE " +
                "ORDER BY u.display_name ASC"
        private const val SELECT_FRIEND_IDS_SQL = "SELECT friend_id FROM friends WHERE user_id = ?"
        private const val INSERT_FRIEND_SQL =
            "INSERT INTO friends (user_id, friend_id, created_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING"
        private const val DELETE_FRIEND_BIDIR_SQL =
            "DELETE FROM friends WHERE (user_id = ? AND friend_id = ?) OR (user_id = ? AND friend_id = ?)"
    }
}

public class PostgresReportRepository(
    private val db: PostgresDatabase,
) : ReportRepository {
    override fun recordReport(
        reporterId: String,
        targetUserId: String,
        reason: String,
        nowMs: Long,
    ): Int =
        db.inTransaction { conn ->
            val nowTs = Timestamp.from(Instant.ofEpochMilli(nowMs))
            conn.prepareStatement(INSERT_REPORT_SQL).use { stmt ->
                var idx = 1
                stmt.setString(idx++, UUID.randomUUID().toString())
                stmt.setString(idx++, reporterId)
                stmt.setString(idx++, targetUserId)
                stmt.setString(idx++, reason)
                stmt.setTimestamp(idx, nowTs)
                stmt.executeUpdate()
            }
            conn.prepareStatement(COUNT_REPORTS_SQL).use { stmt ->
                stmt.setString(1, targetUserId)
                stmt.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }
        }

    private companion object {
        private const val INSERT_REPORT_SQL =
            "INSERT INTO abuse_reports (id, reporter_id, target_user_id, reason, created_at) " +
                "VALUES (?, ?, ?, ?, ?) ON CONFLICT (reporter_id, target_user_id) DO NOTHING"
        private const val COUNT_REPORTS_SQL =
            "SELECT COUNT(*) FROM abuse_reports WHERE target_user_id = ?"
    }
}
