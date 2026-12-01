package com.arrowflow.server.domain

import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.engine.GameState
import com.arrowflow.core.engine.Level
import com.arrowflow.core.engine.ReplayValidator
import com.arrowflow.core.engine.TapEvent
import com.arrowflow.core.levelgen.DifficultyBand
import com.arrowflow.core.levelgen.GeneratorConfig
import com.arrowflow.core.levelgen.LevelGenerator
import com.arrowflow.core.levelgen.SeedHasher
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.persistence.DailyChallengeRecord
import com.arrowflow.server.persistence.DailyRepository
import com.arrowflow.server.persistence.DailyScoreRecord
import com.arrowflow.server.persistence.LeaderboardScope
import com.arrowflow.server.persistence.LeaderboardStore
import com.arrowflow.server.persistence.UserRecord
import io.ktor.http.HttpStatusCode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

public class DailyChallengeService(
    private val config: ServerConfig,
    private val timeProvider: TimeProvider,
    private val dailyRepository: DailyRepository,
    private val leaderboardStore: LeaderboardStore,
) {
    private data class CachedDaily(
        val record: DailyChallengeRecord,
        val level: Level,
    )

    private val levelCache = ConcurrentHashMap<String, CachedDaily>()

    public fun getToday(): DailyTodayResponse {
        val nowMs = timeProvider.nowEpochMs()
        val todayUtc = currentUtcDate(nowMs).toString()
        val (challenge, _) = getOrGenerateDaily(todayUtc)
        return DailyTodayResponse(
            dateUtc = challenge.dateUtc,
            seed = challenge.seed,
            difficultyTag = challenge.difficultyTag,
            generatorVersion = challenge.generatorVersion,
            parMoves = challenge.parMoves,
            parTimeMs = challenge.parTimeMs,
            serverTimeMs = nowMs,
        )
    }

    public fun submit(
        user: UserRecord,
        request: DailySubmitRequest,
    ): DailySubmitResponse {
        val nowMs = timeProvider.nowEpochMs()
        val parsedDate = parseDateOrThrow(request.dateUtc)
        validateSubmissionWindow(parsedDate, nowMs)

        val (challenge, level) = getOrGenerateDaily(request.dateUtc)
        val tapEvents = validateAndConvertTaps(level, request.taps)
        val replay = ReplayValidator.replay(level, tapEvents)
        if (!replay.won || replay.lost) {
            throw ApiException(
                HttpStatusCode.UnprocessableEntity,
                "REPLAY_INCOMPLETE",
                "Submitted replay does not complete the daily puzzle",
            )
        }
        val minTotalElapsedMs =
            (challenge.parMoves - 1).coerceAtLeast(0).toLong() * ReplayValidator.DEFAULT_MIN_TAP_INTERVAL_MS
        if (replay.elapsedMs < minTotalElapsedMs) {
            throw ApiException(
                HttpStatusCode.UnprocessableEntity,
                "REPLAY_IMPLAUSIBLE_TIMING",
                "Total completion time ${replay.elapsedMs}ms is below physical lower bound ${minTotalElapsedMs}ms",
            )
        }

        val score = computeScore(replay.mistakes, replay.elapsedMs, challenge.parTimeMs)
        val scoreRecord =
            DailyScoreRecord(
                dateUtc = challenge.dateUtc,
                userId = user.id,
                score = score,
                mistakes = replay.mistakes,
                moves = replay.moves,
                stars = replay.stars,
                timeMs = replay.elapsedMs,
                replayHash = replay.replayHash,
                submittedAtMs = nowMs,
            )

        val outcome = dailyRepository.recordDailySubmission(scoreRecord, nowMs)
        if (!outcome.alreadyRanked && !user.shadowBanned && !user.banned) {
            leaderboardStore.recordDailyScore(
                dateUtc = challenge.dateUtc,
                userId = user.id,
                score = outcome.record.score,
                submittedAtMs = outcome.record.submittedAtMs,
            )
            leaderboardStore.recordAllTimeStars(
                userId = user.id,
                totalStars = outcome.totalStars,
                updatedAtMs = nowMs,
            )
        }

        val rank =
            if (user.shadowBanned) {
                1
            } else {
                leaderboardStore
                    .getDailyLeaderboard(
                        dateUtc = challenge.dateUtc,
                        scope = LeaderboardScope.GLOBAL,
                        callerUser = user,
                        friendIds = emptySet(),
                        limit = 1,
                        aroundMe = false,
                    ).myEntry
                    ?.rank ?: 1
            }

        return DailySubmitResponse(
            accepted = true,
            rank = rank,
            score = outcome.record.score,
            mistakes = outcome.record.mistakes,
            moves = outcome.record.moves,
            timeMs = outcome.record.timeMs,
            streak = outcome.currentStreak,
            replayHash = outcome.record.replayHash,
            alreadyRanked = outcome.alreadyRanked,
        )
    }

    private fun getOrGenerateDaily(dateUtc: String): CachedDaily {
        levelCache[dateUtc]?.let { return it }
        val existing = dailyRepository.findChallenge(dateUtc)
        val cached =
            if (existing != null) {
                val band = bandFromDifficultyTag(existing.difficultyTag)
                val generated =
                    LevelGenerator.generateFromSeed(
                        seed = existing.seed,
                        band = band,
                        id = "daily-${existing.dateUtc}",
                        config = GeneratorConfig(generatorVersion = existing.generatorVersion),
                    )
                CachedDaily(existing, generated.level)
            } else {
                val parsedDate = LocalDate.parse(dateUtc)
                val (band, tag) = scheduleForWeekday(parsedDate.dayOfWeek)
                val seed = SeedHasher.dailySeed(dateUtc, config.dailySeedSalt, config.generatorVersion)
                val generated =
                    LevelGenerator.generateFromSeed(
                        seed = seed,
                        band = band,
                        id = "daily-$dateUtc",
                        config = GeneratorConfig(generatorVersion = config.generatorVersion),
                    )
                val parMoves = generated.level.arrows.size
                val parTimeMs = max(MIN_PAR_TIME_MS, parMoves.toLong() * msPerArrow(band))
                val candidate =
                    DailyChallengeRecord(
                        dateUtc = dateUtc,
                        seed = seed,
                        difficultyTag = tag,
                        generatorVersion = config.generatorVersion,
                        parMoves = parMoves,
                        parTimeMs = parTimeMs,
                    )
                val persisted = dailyRepository.getOrCreateChallenge(candidate)
                val finalLevel =
                    if (persisted.seed == candidate.seed && persisted.generatorVersion == candidate.generatorVersion) {
                        generated.level
                    } else {
                        LevelGenerator
                            .generateFromSeed(
                                seed = persisted.seed,
                                band = bandFromDifficultyTag(persisted.difficultyTag),
                                id = "daily-${persisted.dateUtc}",
                                config = GeneratorConfig(generatorVersion = persisted.generatorVersion),
                            ).level
                    }
                CachedDaily(persisted, finalLevel)
            }
        levelCache.putIfAbsent(dateUtc, cached)
        return levelCache[dateUtc] ?: cached
    }

    private fun parseDateOrThrow(rawDate: String): LocalDate =
        runCatching { LocalDate.parse(rawDate) }.getOrElse {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "INVALID_DATE",
                "dateUtc must be valid ISO-8601 yyyy-MM-dd",
                field = "dateUtc",
            )
        }

    private fun validateSubmissionWindow(
        parsedDate: LocalDate,
        nowMs: Long,
    ) {
        val todayUtc = currentUtcDate(nowMs)
        if (parsedDate.isAfter(todayUtc)) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "SUBMISSION_WINDOW_EXPIRED",
                "Cannot submit daily challenge for future date $parsedDate",
                field = "dateUtc",
            )
        }
        val dayEndEpochMs =
            parsedDate
                .plusDays(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        val graceDeadlineMs = dayEndEpochMs + GRACE_WINDOW_HOURS * MILLIS_PER_HOUR
        if (nowMs > graceDeadlineMs) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "SUBMISSION_WINDOW_EXPIRED",
                "24-hour offline submission grace window expired for $parsedDate",
                field = "dateUtc",
            )
        }
    }

    private fun validateAndConvertTaps(
        level: Level,
        taps: List<DailyTapDto>,
    ): List<TapEvent> {
        val events = parseTapEvents(level, taps)
        if (!ReplayValidator.hasPlausibleTiming(events, ReplayValidator.DEFAULT_MIN_TAP_INTERVAL_MS)) {
            throw ApiException(
                HttpStatusCode.UnprocessableEntity,
                "REPLAY_IMPLAUSIBLE_TIMING",
                "Consecutive taps faster than ${ReplayValidator.DEFAULT_MIN_TAP_INTERVAL_MS}ms are implausible",
                field = "taps",
            )
        }
        if (containsPostTerminalTap(level, events)) {
            throw ApiException(
                HttpStatusCode.UnprocessableEntity,
                "REPLAY_INVALID",
                "Replay contains taps after terminal game state",
                field = "taps",
            )
        }
        return events
    }

    private fun parseTapEvents(
        level: Level,
        taps: List<DailyTapDto>,
    ): List<TapEvent> {
        if (taps.isEmpty()) {
            throw ApiException(
                HttpStatusCode.UnprocessableEntity,
                "REPLAY_INVALID",
                "Tap log cannot be empty",
                field = "taps",
            )
        }
        val validArrowIds = level.arrows.mapTo(HashSet(level.arrows.size)) { it.id }
        val events = ArrayList<TapEvent>(taps.size)
        var prevT = 0L
        for (tap in taps) {
            if (tap.tMs < 0L || tap.tMs < prevT || tap.arrowId !in validArrowIds) {
                throw ApiException(
                    HttpStatusCode.UnprocessableEntity,
                    "REPLAY_INVALID",
                    "Invalid tap timestamp or unknown arrowId ${tap.arrowId}",
                    field = "taps",
                )
            }
            prevT = tap.tMs
            events.add(TapEvent(tMs = tap.tMs, arrowId = tap.arrowId))
        }
        return events
    }

    private fun containsPostTerminalTap(
        level: Level,
        events: List<TapEvent>,
    ): Boolean {
        val state = GameState(level)
        for (event in events) {
            if (state.isWon() || state.isLost()) {
                return true
            }
            state.tap(event.arrowId)
        }
        return false
    }

    public companion object {
        private const val MIN_PAR_TIME_MS: Long = 5_000L
        private const val GRACE_WINDOW_HOURS: Long = 24L
        private const val MILLIS_PER_HOUR: Long = 3_600_000L
        private const val BASE_SCORE: Int = 1_000
        private const val MISTAKE_PENALTY: Int = 40
        private const val MAX_TIME_PENALTY: Int = 400
        private const val PERFECT_BONUS: Int = 150
        private const val PERCENT_SCALE: Double = 100.0
        private const val MS_PER_ARROW_EASY: Long = 1_500L
        private const val MS_PER_ARROW_MEDIUM: Long = 1_800L
        private const val MS_PER_ARROW_HARD: Long = 2_200L
        private const val MS_PER_ARROW_EXPERT: Long = 2_600L

        public fun currentUtcDate(nowMs: Long): LocalDate =
            Instant.ofEpochMilli(nowMs).atOffset(ZoneOffset.UTC).toLocalDate()

        public fun scheduleForWeekday(dayOfWeek: DayOfWeek): Pair<DifficultyBand, String> =
            when (dayOfWeek) {
                DayOfWeek.MONDAY -> DifficultyBand.EASY to "EASY"
                DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY -> DifficultyBand.MEDIUM to "MEDIUM"
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY -> DifficultyBand.HARD to "HARD"
                DayOfWeek.SATURDAY -> DifficultyBand.EXPERT to "EXPERT"
                DayOfWeek.SUNDAY -> DifficultyBand.EXPERT to "EXPERT_SHOWCASE"
            }

        public fun bandFromDifficultyTag(tag: String): DifficultyBand =
            when (tag.uppercase()) {
                "TUTORIAL" -> DifficultyBand.TUTORIAL
                "EASY" -> DifficultyBand.EASY
                "MEDIUM" -> DifficultyBand.MEDIUM
                "HARD" -> DifficultyBand.HARD
                "EXPERT", "EXPERT_SHOWCASE", "SHOWCASE" -> DifficultyBand.EXPERT
                else -> DifficultyBand.MEDIUM
            }

        public fun msPerArrow(band: DifficultyBand): Long =
            when (band) {
                DifficultyBand.TUTORIAL, DifficultyBand.EASY -> MS_PER_ARROW_EASY
                DifficultyBand.MEDIUM -> MS_PER_ARROW_MEDIUM
                DifficultyBand.HARD -> MS_PER_ARROW_HARD
                DifficultyBand.EXPERT -> MS_PER_ARROW_EXPERT
            }

        public fun computeScore(
            mistakes: Int,
            timeMs: Long,
            parTimeMs: Long,
        ): Int {
            val safePar = parTimeMs.coerceAtLeast(1L)
            val rawRatio = ((timeMs - safePar).toDouble() / safePar.toDouble()) * PERCENT_SCALE
            val timePenalty = min(MAX_TIME_PENALTY, max(0, floor(rawRatio).toInt()))
            val perfectBonus = if (mistakes == 0) PERFECT_BONUS else 0
            return (BASE_SCORE - MISTAKE_PENALTY * mistakes - timePenalty + perfectBonus).coerceAtLeast(0)
        }
    }
}
