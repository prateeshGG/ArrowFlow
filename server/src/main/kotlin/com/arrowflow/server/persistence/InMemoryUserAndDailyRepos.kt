package com.arrowflow.server.persistence

import com.arrowflow.server.domain.InventoryDto
import com.arrowflow.server.domain.StreakDto
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal data class MutableAllTimeState(
    var totalStars: Int = 0,
    var maxLevel: Int = 1,
    var currentStreak: Int = 0,
    var bestStreak: Int = 0,
    var lastDailyDate: String? = null,
    var coins: Int = 0,
    var hints: Int = DEFAULT_INITIAL_HINTS,
    var undos: Int = DEFAULT_INITIAL_UNDOS,
    var lives: Int = DEFAULT_INITIAL_LIVES,
    var streakFreezes: Int = 0,
    val unlockedThemes: LinkedHashSet<String> = linkedSetOf("default"),
    var removeAds: Boolean = false,
    var starterPackOwned: Boolean = false,
    var updatedAtMs: Long = 0L,
) {
    fun toInventoryDto(): InventoryDto =
        InventoryDto(
            coins = coins,
            hints = hints,
            undos = undos,
            lives = lives,
            streakFreezes = streakFreezes,
            unlockedThemes = unlockedThemes.toList(),
        )

    fun toStreakDto(): StreakDto =
        StreakDto(
            current = currentStreak,
            best = bestStreak,
            lastCompletedDateUtc = lastDailyDate,
            freezesAvailable = streakFreezes,
        )

    private companion object {
        private const val DEFAULT_INITIAL_HINTS: Int = 3
        private const val DEFAULT_INITIAL_UNDOS: Int = 3
        private const val DEFAULT_INITIAL_LIVES: Int = 3
    }
}

public class InMemoryDatabaseState {
    internal val lock = ReentrantLock()
    internal val users = ConcurrentHashMap<String, UserRecord>()
    internal val challenges = ConcurrentHashMap<String, DailyChallengeRecord>()
    internal val dailyScores = ConcurrentHashMap<Pair<String, String>, DailyScoreRecord>()
    internal val allTime = ConcurrentHashMap<String, MutableAllTimeState>()
    internal val campaignStars = ConcurrentHashMap<String, MutableMap<Int, Int>>()
    internal val appliedDeltas = ConcurrentHashMap<String, MutableSet<String>>()
    internal val friends = ConcurrentHashMap<String, MutableSet<String>>()
    internal val purchasesByToken = ConcurrentHashMap<String, PurchaseRecord>()
    internal val reports = ConcurrentHashMap<String, MutableSet<String>>()
    internal val freezeBridgedDates = ConcurrentHashMap<String, MutableSet<LocalDate>>()
}

public class InMemoryUserRepository(
    private val state: InMemoryDatabaseState,
) : UserRepository {
    override fun ensureUser(
        uid: String,
        nowMs: Long,
    ): UserRecord =
        state.lock.withLock {
            state.users[uid]?.let { return it }
            val created =
                UserRecord(
                    id = uid,
                    firebaseUid = uid,
                    displayName = PersistenceHelpers.defaultDisplayName(uid),
                    avatarId = 1,
                    country = "US",
                    friendCode = PersistenceHelpers.deterministicFriendCode(uid),
                    shadowBanned = false,
                    banned = false,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                )
            state.users[uid] = created
            state.allTime.putIfAbsent(uid, MutableAllTimeState(updatedAtMs = nowMs))
            created
        }

    override fun findById(userId: String): UserRecord? = state.users[userId]

    override fun findByIds(userIds: Collection<String>): Map<String, UserRecord> {
        val result = HashMap<String, UserRecord>(userIds.size)
        for (id in userIds) {
            state.users[id]?.let { result[id] = it }
        }
        return result
    }

    override fun findByFriendCode(friendCode: String): UserRecord? =
        state.users.values.firstOrNull { it.friendCode == friendCode }

    override fun updateProfile(
        userId: String,
        displayName: String,
        avatarId: Int,
        country: String,
        nowMs: Long,
    ): UserRecord =
        state.lock.withLock {
            val existing = ensureUser(userId, nowMs)
            val updated =
                existing.copy(
                    displayName = displayName,
                    avatarId = avatarId,
                    country = country,
                    updatedAtMs = nowMs,
                )
            state.users[userId] = updated
            updated
        }

    override fun markShadowBanned(
        userId: String,
        nowMs: Long,
    ) {
        state.lock.withLock {
            state.users[userId]?.let { existing ->
                state.users[userId] = existing.copy(shadowBanned = true, updatedAtMs = nowMs)
            }
        }
    }

    override fun deleteUser(userId: String): Boolean =
        state.lock.withLock {
            val removed = state.users.remove(userId) != null
            state.allTime.remove(userId)
            state.campaignStars.remove(userId)
            state.appliedDeltas.remove(userId)
            state.friends.remove(userId)
            state.friends.values.forEach { it.remove(userId) }
            state.dailyScores.keys.removeIf { it.second == userId }
            state.purchasesByToken.entries.removeIf { it.value.userId == userId }
            state.reports.remove(userId)
            state.reports.values.forEach { it.remove(userId) }
            state.freezeBridgedDates.remove(userId)
            removed
        }
}

public class InMemoryDailyRepository(
    private val state: InMemoryDatabaseState,
) : DailyRepository {
    override fun getOrCreateChallenge(challenge: DailyChallengeRecord): DailyChallengeRecord =
        state.challenges.putIfAbsent(challenge.dateUtc, challenge) ?: challenge

    override fun findChallenge(dateUtc: String): DailyChallengeRecord? = state.challenges[dateUtc]

    override fun findUserScore(
        dateUtc: String,
        userId: String,
    ): DailyScoreRecord? = state.dailyScores[dateUtc to userId]

    override fun recordDailySubmission(
        score: DailyScoreRecord,
        nowMs: Long,
    ): DailySubmissionOutcome =
        state.lock.withLock {
            val key = score.dateUtc to score.userId
            val existing = state.dailyScores[key]
            val userAllTime = state.allTime.computeIfAbsent(score.userId) { MutableAllTimeState(updatedAtMs = nowMs) }
            if (existing != null) {
                return DailySubmissionOutcome(
                    alreadyRanked = true,
                    record = existing,
                    currentStreak = userAllTime.currentStreak,
                    totalStars = userAllTime.totalStars,
                )
            }
            state.dailyScores[key] = score
            val streakUpdate =
                PersistenceHelpers.computeStreakUpdate(
                    currentStreak = userAllTime.currentStreak,
                    bestStreak = userAllTime.bestStreak,
                    lastDailyDate = userAllTime.lastDailyDate,
                    freezesAvailable = userAllTime.streakFreezes,
                    submittedDateUtc = score.dateUtc,
                    completedDatesProvider = {
                        state.dailyScores.values
                            .asSequence()
                            .filter { it.userId == score.userId }
                            .mapTo(HashSet()) { LocalDate.parse(it.dateUtc) }
                    },
                    freezeBridgedDatesProvider = {
                        state.freezeBridgedDates[score.userId]?.toSet().orEmpty()
                    },
                )
            streakUpdate.addedFreezeBridgeDate?.let { bridged ->
                state.freezeBridgedDates.computeIfAbsent(score.userId) { HashSet() }.add(bridged)
            }
            streakUpdate.refundedFreezeBridgeDate?.let { refunded ->
                state.freezeBridgedDates[score.userId]?.remove(refunded)
            }
            userAllTime.currentStreak = streakUpdate.newCurrent
            userAllTime.bestStreak = streakUpdate.newBest
            userAllTime.lastDailyDate = streakUpdate.newLastDate
            userAllTime.streakFreezes = streakUpdate.newFreezesAvailable
            userAllTime.totalStars = recomputeTotalStarsLocked(score.userId)
            userAllTime.updatedAtMs = nowMs

            DailySubmissionOutcome(
                alreadyRanked = false,
                record = score,
                currentStreak = userAllTime.currentStreak,
                totalStars = userAllTime.totalStars,
            )
        }

    override fun listPublicDailyScores(
        dateUtc: String,
        countryFilter: String?,
        userIdsFilter: Set<String>?,
    ): List<DailyScoreRankRow> =
        state.lock.withLock {
            state.dailyScores.values
                .asSequence()
                .filter { it.dateUtc == dateUtc }
                .filter { userIdsFilter == null || it.userId in userIdsFilter }
                .mapNotNull { score ->
                    val user = state.users[score.userId] ?: return@mapNotNull null
                    if (user.banned || user.shadowBanned) return@mapNotNull null
                    if (countryFilter != null && user.country != countryFilter) return@mapNotNull null
                    DailyScoreRankRow(
                        dateUtc = score.dateUtc,
                        userId = user.id,
                        displayName = user.displayName,
                        avatarId = user.avatarId,
                        country = user.country,
                        score = score.score,
                        submittedAtMs = score.submittedAtMs,
                    )
                }.sortedWith(
                    compareByDescending<DailyScoreRankRow> { it.score }
                        .thenBy { it.submittedAtMs }
                        .thenBy { it.userId },
                ).toList()
        }

    override fun listAllPublicDailyScoresSince(minDateUtc: String): List<DailyScoreRankRow> =
        state.lock.withLock {
            state.dailyScores.values
                .asSequence()
                .filter { it.dateUtc >= minDateUtc }
                .mapNotNull { score ->
                    val user = state.users[score.userId] ?: return@mapNotNull null
                    if (user.banned || user.shadowBanned) return@mapNotNull null
                    DailyScoreRankRow(
                        dateUtc = score.dateUtc,
                        userId = user.id,
                        displayName = user.displayName,
                        avatarId = user.avatarId,
                        country = user.country,
                        score = score.score,
                        submittedAtMs = score.submittedAtMs,
                    )
                }.toList()
        }

    private fun recomputeTotalStarsLocked(userId: String): Int {
        val campaignSum = state.campaignStars[userId]?.values?.sum() ?: 0
        val dailySum =
            state.dailyScores.values
                .filter { it.userId == userId }
                .sumOf { it.stars }
        return campaignSum + dailySum
    }
}
