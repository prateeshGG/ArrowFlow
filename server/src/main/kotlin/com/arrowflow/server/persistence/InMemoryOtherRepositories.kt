package com.arrowflow.server.persistence

import com.arrowflow.server.domain.ApiException
import com.arrowflow.server.domain.InventoryDeltaDto
import io.ktor.http.HttpStatusCode
import java.util.UUID
import kotlin.concurrent.withLock

public class InMemoryProgressRepository(
    private val state: InMemoryDatabaseState,
) : ProgressRepository {
    override fun getProgress(userId: String): UserProgressRecord =
        state.lock.withLock {
            val userAllTime = state.allTime.computeIfAbsent(userId) { MutableAllTimeState() }
            val stars = state.campaignStars[userId]?.toMap().orEmpty()
            UserProgressRecord(
                maxLevel = userAllTime.maxLevel,
                levelStars = stars,
                inventory = userAllTime.toInventoryDto(),
                streak = userAllTime.toStreakDto(),
                totalStars = userAllTime.totalStars,
                removeAds = userAllTime.removeAds,
                starterPackOwned = userAllTime.starterPackOwned,
            )
        }

    override fun syncProgress(
        userId: String,
        maxLevel: Int,
        levelStars: Map<Int, Int>,
        inventoryDeltas: List<InventoryDeltaDto>,
        nowMs: Long,
    ): ProgressSyncOutcome =
        state.lock.withLock {
            val current = state.allTime.computeIfAbsent(userId) { MutableAllTimeState(updatedAtMs = nowMs) }
            val appliedSet = state.appliedDeltas.computeIfAbsent(userId) { HashSet() }
            val acc =
                InventoryAccumulator(
                    coins = current.coins,
                    hints = current.hints,
                    undos = current.undos,
                    lives = current.lives,
                    streakFreezes = current.streakFreezes,
                    unlockedThemes = LinkedHashSet(current.unlockedThemes),
                )
            val newDeltaIds = ArrayList<String>()
            for (delta in inventoryDeltas) {
                if (delta.deltaId !in appliedSet && delta.deltaId !in newDeltaIds) {
                    acc.apply(delta)
                    newDeltaIds.add(delta.deltaId)
                }
            }

            val starsMap = state.campaignStars.computeIfAbsent(userId) { HashMap() }
            for ((levelIndex, stars) in levelStars) {
                val prev = starsMap[levelIndex] ?: 0
                if (stars > prev) {
                    starsMap[levelIndex] = stars
                }
            }

            current.maxLevel = maxOf(current.maxLevel, maxLevel)
            current.coins = acc.coins
            current.hints = acc.hints
            current.undos = acc.undos
            current.lives = acc.lives
            current.streakFreezes = acc.streakFreezes
            current.unlockedThemes.clear()
            current.unlockedThemes.addAll(acc.unlockedThemes)
            appliedSet.addAll(newDeltaIds)

            val campaignSum = starsMap.values.sum()
            val dailySum =
                state.dailyScores.values
                    .filter { it.userId == userId }
                    .sumOf { it.stars }
            current.totalStars = campaignSum + dailySum
            current.updatedAtMs = nowMs

            ProgressSyncOutcome(
                mergedMaxLevel = current.maxLevel,
                mergedLevelStars = starsMap.toMap(),
                inventory = current.toInventoryDto(),
                totalStars = current.totalStars,
            )
        }

    override fun listPublicAllTimeRanks(
        countryFilter: String?,
        userIdsFilter: Set<String>?,
    ): List<AllTimeRankRow> =
        state.lock.withLock {
            state.allTime.entries
                .asSequence()
                .filter { userIdsFilter == null || it.key in userIdsFilter }
                .mapNotNull { (uid, st) ->
                    val user = state.users[uid] ?: return@mapNotNull null
                    if (user.banned || user.shadowBanned) return@mapNotNull null
                    if (countryFilter != null && user.country != countryFilter) return@mapNotNull null
                    AllTimeRankRow(
                        userId = user.id,
                        displayName = user.displayName,
                        avatarId = user.avatarId,
                        country = user.country,
                        totalStars = st.totalStars,
                        updatedAtMs = st.updatedAtMs,
                    )
                }.sortedWith(
                    compareByDescending<AllTimeRankRow> { it.totalStars }
                        .thenBy { it.updatedAtMs }
                        .thenBy { it.userId },
                ).toList()
        }
}

public class InMemoryBillingRepository(
    private val state: InMemoryDatabaseState,
) : BillingRepository {
    override fun findPurchaseByToken(purchaseToken: String): PurchaseRecord? = state.purchasesByToken[purchaseToken]

    override fun applyVerification(
        userId: String,
        productId: String,
        purchaseToken: String,
        newState: BillingState,
        nowMs: Long,
    ): BillingApplyOutcome =
        state.lock.withLock {
            val existing = state.purchasesByToken[purchaseToken]
            if (existing != null) {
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

            val allTime = state.allTime.computeIfAbsent(userId) { MutableAllTimeState(updatedAtMs = nowMs) }
            val record =
                existing?.copy(state = newState, updatedAtMs = nowMs)
                    ?: PurchaseRecord(
                        id = UUID.randomUUID().toString(),
                        userId = userId,
                        productId = productId,
                        purchaseToken = purchaseToken,
                        state = newState,
                        grantedAtMs = nowMs,
                        updatedAtMs = nowMs,
                    )
            state.purchasesByToken[purchaseToken] = record

            val wasPurchased = existing?.state == BillingState.PURCHASED
            val entitlements = PersistenceHelpers.entitlementsForProduct(productId)

            return when (newState) {
                BillingState.PENDING -> {
                    BillingApplyOutcome(
                        verified = false,
                        state = BillingState.PENDING,
                        grantedEntitlements = emptyList(),
                        coinsGranted = 0,
                    )
                }
                BillingState.PURCHASED -> {
                    if (!wasPurchased) {
                        grantProductItems(allTime, productId)
                    }
                    recomputeNonConsumableEntitlements(userId, allTime)
                    allTime.updatedAtMs = nowMs
                    BillingApplyOutcome(
                        verified = true,
                        state = BillingState.PURCHASED,
                        grantedEntitlements = entitlements,
                        coinsGranted = 0,
                    )
                }
                BillingState.VOIDED -> {
                    recomputeNonConsumableEntitlements(userId, allTime)
                    allTime.updatedAtMs = nowMs
                    BillingApplyOutcome(
                        verified = false,
                        state = BillingState.VOIDED,
                        grantedEntitlements = emptyList(),
                        coinsGranted = 0,
                    )
                }
            }
        }

    private fun grantProductItems(
        allTime: MutableAllTimeState,
        productId: String,
    ) {
        when (productId) {
            "starter_pack" -> {
                allTime.hints += PersistenceHelpers.STARTER_PACK_GRANTS_COUNT
                allTime.undos += PersistenceHelpers.STARTER_PACK_GRANTS_COUNT
            }
            "hint_pack_small" -> allTime.hints += PersistenceHelpers.CONSUMABLE_PACK_GRANTS_COUNT
            "undo_pack_small" -> allTime.undos += PersistenceHelpers.CONSUMABLE_PACK_GRANTS_COUNT
        }
    }

    private fun recomputeNonConsumableEntitlements(
        userId: String,
        allTime: MutableAllTimeState,
    ) {
        val activePurchases =
            state.purchasesByToken.values.filter {
                it.userId == userId && it.state == BillingState.PURCHASED
            }
        val hasStarter = activePurchases.any { it.productId == "starter_pack" }
        val hasRemoveAds = hasStarter || activePurchases.any { it.productId == "remove_ads" }
        val hasThemePack = activePurchases.any { it.productId == "theme_pack" }

        allTime.starterPackOwned = hasStarter
        allTime.removeAds = hasRemoveAds
        if (hasStarter) {
            allTime.unlockedThemes.add("midnight_neon")
        } else {
            allTime.unlockedThemes.remove("midnight_neon")
        }
        if (hasThemePack) {
            allTime.unlockedThemes.add("theme_pack")
        } else {
            allTime.unlockedThemes.remove("theme_pack")
        }
    }
}

public class InMemoryFriendsRepository(
    private val state: InMemoryDatabaseState,
) : FriendsRepository {
    override fun listFriends(
        userId: String,
        todayUtc: String,
    ): List<FriendRecord> =
        state.lock.withLock {
            val friendIds = state.friends[userId].orEmpty()
            friendIds
                .mapNotNull { fid ->
                    val friend = state.users[fid] ?: return@mapNotNull null
                    if (friend.banned || friend.shadowBanned) return@mapNotNull null
                    val todayScore = state.dailyScores[todayUtc to fid]?.score
                    val totalStars = state.allTime[fid]?.totalStars ?: 0
                    FriendRecord(
                        userId = friend.id,
                        displayName = friend.displayName,
                        avatarId = friend.avatarId,
                        country = friend.country,
                        todayScore = todayScore,
                        totalStars = totalStars,
                    )
                }.sortedBy { it.displayName }
        }

    override fun getFriendIds(userId: String): Set<String> =
        state.lock.withLock { state.friends[userId]?.toSet().orEmpty() }

    override fun addFriendBidirectional(
        userId: String,
        friendId: String,
        nowMs: Long,
    ): Boolean =
        state.lock.withLock {
            val setA = state.friends.computeIfAbsent(userId) { HashSet() }
            val setB = state.friends.computeIfAbsent(friendId) { HashSet() }
            val addedA = setA.add(friendId)
            setB.add(userId)
            addedA
        }

    override fun removeFriendBidirectional(
        userId: String,
        friendId: String,
    ): Boolean =
        state.lock.withLock {
            val removedA = state.friends[userId]?.remove(friendId) ?: false
            val removedB = state.friends[friendId]?.remove(userId) ?: false
            removedA || removedB
        }
}

public class InMemoryReportRepository(
    private val state: InMemoryDatabaseState,
) : ReportRepository {
    override fun recordReport(
        reporterId: String,
        targetUserId: String,
        reason: String,
        nowMs: Long,
    ): Int =
        state.lock.withLock {
            val reporters = state.reports.computeIfAbsent(targetUserId) { HashSet() }
            reporters.add(reporterId)
            reporters.size
        }
}
