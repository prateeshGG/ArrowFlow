package com.arrowflow.server.persistence

import com.arrowflow.server.domain.ApiException
import com.arrowflow.server.domain.InventoryDeltaDto
import com.arrowflow.server.domain.InventoryDto
import com.arrowflow.server.domain.LeaderboardEntryDto
import io.ktor.http.HttpStatusCode
import java.security.MessageDigest
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal data class StreakUpdateResult(
    val newCurrent: Int,
    val newBest: Int,
    val newLastDate: String,
    val newFreezesAvailable: Int,
    val addedFreezeBridgeDate: LocalDate? = null,
    val refundedFreezeBridgeDate: LocalDate? = null,
)

internal class InventoryAccumulator(
    var coins: Int,
    var hints: Int,
    var undos: Int,
    var lives: Int,
    var streakFreezes: Int,
    val unlockedThemes: LinkedHashSet<String>,
) {
    fun apply(delta: InventoryDeltaDto) {
        when (delta.itemType.uppercase()) {
            "COINS" -> coins += delta.amount
            "HINTS" -> hints += delta.amount
            "UNDOS" -> undos += delta.amount
            "LIVES" -> lives += delta.amount
            "STREAK_FREEZES" -> streakFreezes += delta.amount
            "THEME_UNLOCK" -> unlockedThemes.add(PersistenceHelpers.parseThemeId(delta.reason))
            else ->
                throw ApiException(
                    HttpStatusCode.BadRequest,
                    "INVALID_REQUEST",
                    "Unsupported inventory itemType: ${delta.itemType}",
                    field = "inventoryDeltas",
                )
        }
        val anyNegative = listOf(coins, hints, undos, lives, streakFreezes).any { it < 0 }
        if (anyNegative) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "INVALID_REQUEST",
                "Inventory balance cannot become negative",
                field = "inventoryDeltas",
            )
        }
    }

    fun toDto(): InventoryDto =
        InventoryDto(
            coins = coins,
            hints = hints,
            undos = undos,
            lives = lives,
            streakFreezes = streakFreezes,
            unlockedThemes = unlockedThemes.toList(),
        )
}

internal object PersistenceHelpers {
    private const val FRIEND_CODE_HASH_HEX_LEN: Int = 8
    private const val MAX_EPOCH_SEC: Long = 4_102_444_800L
    private const val TIE_DIVISOR: Double = 10_000_000_000.0
    private const val MILLIS_PER_SECOND: Long = 1_000L
    private const val BYTE_MASK: Int = 0xFF
    private const val NIBBLE_SHIFT: Int = 4
    private const val HEX_CHARS: String = "0123456789ABCDEF"

    const val STARTER_PACK_GRANTS_COUNT: Int = 5
    const val CONSUMABLE_PACK_GRANTS_COUNT: Int = 5
    const val STREAK_FREEZE_REASON_PREFIX: String = "streak_freeze:"
    const val STREAK_FREEZE_DELTA_PREFIX: String = "streak_freeze_used:"

    fun deterministicFriendCode(uid: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(uid.toByteArray(Charsets.UTF_8))
        val hex =
            buildString(FRIEND_CODE_HASH_HEX_LEN) {
                for (i in 0 until FRIEND_CODE_HASH_HEX_LEN / 2) {
                    val v = digest[i].toInt() and BYTE_MASK
                    append(HEX_CHARS[v ushr NIBBLE_SHIFT])
                    append(HEX_CHARS[v and 0x0F])
                }
            }
        return "AF_$hex"
    }

    fun defaultDisplayName(uid: String): String {
        val safe = uid.replace(Regex("""[^A-Za-z0-9_-]"""), "").takeLast(6).ifEmpty { "User" }
        return "Player_$safe"
    }

    fun computeStreakUpdate(
        currentStreak: Int,
        bestStreak: Int,
        lastDailyDate: String?,
        freezesAvailable: Int,
        submittedDateUtc: String,
        completedDatesProvider: () -> Set<LocalDate> = { emptySet() },
        freezeBridgedDatesProvider: () -> Set<LocalDate> = { emptySet() },
    ): StreakUpdateResult {
        val submittedDate = LocalDate.parse(submittedDateUtc)
        if (lastDailyDate.isNullOrBlank()) {
            val updated = 1
            return StreakUpdateResult(updated, maxOf(bestStreak, updated), submittedDateUtc, freezesAvailable)
        }
        val lastDate = LocalDate.parse(lastDailyDate)
        val gapDays = ChronoUnit.DAYS.between(lastDate, submittedDate)
        return when {
            gapDays == 0L ->
                StreakUpdateResult(currentStreak, maxOf(bestStreak, currentStreak), lastDailyDate, freezesAvailable)
            gapDays < 0L ->
                recomputeOutOfOrderStreak(
                    bestStreak = bestStreak,
                    lastDailyDate = lastDailyDate,
                    lastDate = lastDate,
                    submittedDate = submittedDate,
                    freezesAvailable = freezesAvailable,
                    completedDates = completedDatesProvider(),
                    bridgedDates = freezeBridgedDatesProvider(),
                )
            gapDays == 1L -> {
                val updated = currentStreak + 1
                StreakUpdateResult(updated, maxOf(bestStreak, updated), submittedDateUtc, freezesAvailable)
            }
            gapDays == 2L && freezesAvailable > 0 -> {
                val updated = currentStreak + 1
                StreakUpdateResult(
                    newCurrent = updated,
                    newBest = maxOf(bestStreak, updated),
                    newLastDate = submittedDateUtc,
                    newFreezesAvailable = freezesAvailable - 1,
                    addedFreezeBridgeDate = lastDate.plusDays(1),
                )
            }
            else -> {
                val updated = 1
                StreakUpdateResult(updated, maxOf(bestStreak, updated), submittedDateUtc, freezesAvailable)
            }
        }
    }

    private fun recomputeOutOfOrderStreak(
        bestStreak: Int,
        lastDailyDate: String,
        lastDate: LocalDate,
        submittedDate: LocalDate,
        freezesAvailable: Int,
        completedDates: Set<LocalDate>,
        bridgedDates: Set<LocalDate>,
    ): StreakUpdateResult {
        val wasBridged = submittedDate in bridgedDates
        val effectiveBridges = if (wasBridged) bridgedDates - submittedDate else bridgedDates
        val adjustedFreezes = if (wasBridged) freezesAvailable + 1 else freezesAvailable
        val recomputed = computeContiguousStreakEndingAt(lastDate, completedDates, effectiveBridges)
        return StreakUpdateResult(
            newCurrent = recomputed,
            newBest = maxOf(bestStreak, recomputed),
            newLastDate = lastDailyDate,
            newFreezesAvailable = adjustedFreezes,
            refundedFreezeBridgeDate = submittedDate.takeIf { wasBridged },
        )
    }

    fun computeContiguousStreakEndingAt(
        endDate: LocalDate,
        completedDates: Set<LocalDate>,
        freezeBridgedDates: Set<LocalDate>,
    ): Int {
        var streak = 0
        var cursor = endDate
        while (true) {
            when {
                cursor in completedDates -> {
                    streak += 1
                    cursor = cursor.minusDays(1)
                }
                cursor in freezeBridgedDates -> {
                    cursor = cursor.minusDays(1)
                }
                else -> break
            }
        }
        return streak
    }

    fun toCompositeZsetScore(
        score: Int,
        submittedAtMs: Long,
    ): Double {
        val epochSec = (submittedAtMs / MILLIS_PER_SECOND).coerceIn(0L, MAX_EPOCH_SEC)
        val tieFraction = (MAX_EPOCH_SEC - epochSec).toDouble() / TIE_DIVISOR
        return score.toDouble() + tieFraction
    }

    fun sliceAroundOrTop(
        rankedEntries: List<LeaderboardEntryDto>,
        callerUserId: String,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult {
        val myEntry = rankedEntries.firstOrNull { it.userId == callerUserId }
        if (!aroundMe || myEntry == null || rankedEntries.size <= limit) {
            return LeaderboardQueryResult(
                entries = rankedEntries.take(limit),
                myEntry = myEntry,
            )
        }
        val myIdx = rankedEntries.indexOfFirst { it.userId == callerUserId }
        val half = limit / 2
        val maxStart = (rankedEntries.size - limit).coerceAtLeast(0)
        val start = (myIdx - half).coerceIn(0, maxStart)
        val endExclusive = (start + limit).coerceAtMost(rankedEntries.size)
        return LeaderboardQueryResult(
            entries = rankedEntries.subList(start, endExclusive),
            myEntry = myEntry,
        )
    }

    fun parseThemeId(reason: String): String {
        val cleaned = reason.removePrefix("theme:").trim()
        return cleaned.ifEmpty { "midnight_neon" }
    }

    fun entitlementsForProduct(productId: String): List<String> =
        when (productId) {
            "remove_ads" -> listOf("remove_ads")
            "starter_pack" -> listOf("remove_ads", "starter_pack", "theme:midnight_neon")
            "hint_pack_small" -> listOf("hint_pack_small")
            "undo_pack_small" -> listOf("undo_pack_small")
            "theme_pack" -> listOf("theme_pack")
            else -> throw ApiException(HttpStatusCode.BadRequest, "UNSUPPORTED_PRODUCT", "Unknown product: $productId")
        }

    fun decodeThemes(raw: String): LinkedHashSet<String> {
        val set = LinkedHashSet<String>()
        raw
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { set.add(it) }
        if (set.isEmpty()) {
            set.add("default")
        }
        return set
    }

    fun encodeThemes(themes: Set<String>): String = if (themes.isEmpty()) "default" else themes.joinToString(",")
}
