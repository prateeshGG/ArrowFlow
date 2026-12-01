package com.arrowflow.server.persistence

import com.arrowflow.server.domain.LeaderboardEntryDto
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import redis.clients.jedis.Jedis
import redis.clients.jedis.JedisPool
import redis.clients.jedis.params.ScanParams
import java.io.Closeable
import java.net.URI
import kotlin.math.floor

/**
 * Redis-backed [LeaderboardStore] managing `lb:daily:{yyyy-MM-dd}` (35-day TTL),
 * `lb:alltime`, 60-second read caches, shadow-ban exclusion, and Postgres rebuild.
 */
public class RedisLeaderboardCache(
    redisUrl: String,
    private val userRepository: UserRepository,
    private val dailyRepository: DailyRepository,
    private val progressRepository: ProgressRepository,
    private val json: Json =
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        },
) : LeaderboardStore,
    Closeable {
    public val jedisPool: JedisPool = JedisPool(URI.create(redisUrl))

    override fun recordDailyScore(
        dateUtc: String,
        userId: String,
        score: Int,
        submittedAtMs: Long,
    ) {
        val key = dailyKey(dateUtc)
        val composite = PersistenceHelpers.toCompositeZsetScore(score, submittedAtMs)
        jedisPool.resource.use { jedis ->
            jedis.zadd(key, composite, userId)
            jedis.expire(key, DAILY_TTL_SECONDS)
            deleteMatchingKeys(jedis, "$CACHE_PREFIX:daily:$dateUtc:*")
        }
    }

    override fun recordAllTimeStars(
        userId: String,
        totalStars: Int,
        updatedAtMs: Long,
    ) {
        val composite = PersistenceHelpers.toCompositeZsetScore(totalStars, updatedAtMs)
        jedisPool.resource.use { jedis ->
            jedis.zadd(ALLTIME_KEY, composite, userId)
            deleteMatchingKeys(jedis, "$CACHE_PREFIX:alltime:*")
        }
    }

    override fun getDailyLeaderboard(
        dateUtc: String,
        scope: LeaderboardScope,
        callerUser: UserRecord,
        friendIds: Set<String>,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult {
        if (scope == LeaderboardScope.GLOBAL) {
            return queryGlobalFromZset(
                zsetKey = dailyKey(dateUtc),
                cacheKey = if (!aroundMe) "$CACHE_PREFIX:daily:$dateUtc:global:$limit" else null,
                callerUser = callerUser,
                limit = limit,
                aroundMe = aroundMe,
            )
        }
        val rows =
            when (scope) {
                LeaderboardScope.COUNTRY ->
                    dailyRepository.listPublicDailyScores(dateUtc, countryFilter = callerUser.country)
                LeaderboardScope.FRIENDS ->
                    dailyRepository.listPublicDailyScores(dateUtc, userIdsFilter = friendIds + callerUser.id)
                LeaderboardScope.GLOBAL -> emptyList()
            }
        val ranked =
            rows.mapIndexed { idx, row ->
                LeaderboardEntryDto(
                    rank = idx + 1,
                    userId = row.userId,
                    displayName = row.displayName,
                    avatarId = row.avatarId,
                    country = row.country,
                    score = row.score,
                    isMe = row.userId == callerUser.id,
                )
            }
        return PersistenceHelpers.sliceAroundOrTop(ranked, callerUser.id, limit, aroundMe)
    }

    override fun getAllTimeLeaderboard(
        scope: LeaderboardScope,
        callerUser: UserRecord,
        friendIds: Set<String>,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult {
        if (scope == LeaderboardScope.GLOBAL) {
            return queryGlobalFromZset(
                zsetKey = ALLTIME_KEY,
                cacheKey = if (!aroundMe) "$CACHE_PREFIX:alltime:global:$limit" else null,
                callerUser = callerUser,
                limit = limit,
                aroundMe = aroundMe,
            )
        }
        val rows =
            when (scope) {
                LeaderboardScope.COUNTRY ->
                    progressRepository.listPublicAllTimeRanks(countryFilter = callerUser.country)
                LeaderboardScope.FRIENDS ->
                    progressRepository.listPublicAllTimeRanks(userIdsFilter = friendIds + callerUser.id)
                LeaderboardScope.GLOBAL -> emptyList()
            }
        val ranked =
            rows.mapIndexed { idx, row ->
                LeaderboardEntryDto(
                    rank = idx + 1,
                    userId = row.userId,
                    displayName = row.displayName,
                    avatarId = row.avatarId,
                    country = row.country,
                    score = row.totalStars,
                    isMe = row.userId == callerUser.id,
                )
            }
        return PersistenceHelpers.sliceAroundOrTop(ranked, callerUser.id, limit, aroundMe)
    }

    override fun removeUser(userId: String) {
        jedisPool.resource.use { jedis ->
            jedis.zrem(ALLTIME_KEY, userId)
            scanKeys(jedis, "$DAILY_KEY_PREFIX*").forEach { key ->
                jedis.zrem(key, userId)
            }
            deleteMatchingKeys(jedis, "$CACHE_PREFIX:*")
        }
    }

    override fun invalidateReadCaches() {
        jedisPool.resource.use { jedis ->
            deleteMatchingKeys(jedis, "$CACHE_PREFIX:*")
        }
    }

    override fun rebuildFromPostgres(
        dailyScores: List<DailyScoreRankRow>,
        allTimeRows: List<AllTimeRankRow>,
    ) {
        jedisPool.resource.use { jedis ->
            deleteMatchingKeys(jedis, "$DAILY_KEY_PREFIX*")
            jedis.del(ALLTIME_KEY)
            deleteMatchingKeys(jedis, "$CACHE_PREFIX:*")

            val touchedDailyKeys = HashSet<String>()
            dailyScores.forEach { row ->
                val key = dailyKey(row.dateUtc)
                val composite = PersistenceHelpers.toCompositeZsetScore(row.score, row.submittedAtMs)
                jedis.zadd(key, composite, row.userId)
                touchedDailyKeys.add(key)
            }
            touchedDailyKeys.forEach { key ->
                jedis.expire(key, DAILY_TTL_SECONDS)
            }
            allTimeRows.forEach { row ->
                val composite = PersistenceHelpers.toCompositeZsetScore(row.totalStars, row.updatedAtMs)
                jedis.zadd(ALLTIME_KEY, composite, row.userId)
            }
        }
    }

    override fun isHealthy(): Boolean =
        runCatching {
            jedisPool.resource.use { jedis -> jedis.ping().equals("PONG", ignoreCase = true) }
        }.getOrDefault(false)

    override fun close() {
        jedisPool.close()
    }

    private fun queryGlobalFromZset(
        zsetKey: String,
        cacheKey: String?,
        callerUser: UserRecord,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult {
        jedisPool.resource.use { jedis ->
            val myZeroRank = jedis.zrevrank(zsetKey, callerUser.id)
            val myEntry = buildMyEntry(jedis, zsetKey, callerUser, myZeroRank)
            if (cacheKey != null) {
                readCachedGlobal(jedis, cacheKey, callerUser.id)?.let { entries ->
                    return LeaderboardQueryResult(entries = entries, myEntry = myEntry)
                }
            }
            val total = jedis.zcard(zsetKey).toInt()
            if (total == 0) {
                return LeaderboardQueryResult(entries = emptyList(), myEntry = null)
            }
            val entries = fetchGlobalSlice(jedis, zsetKey, callerUser.id, myZeroRank, total, limit, aroundMe)
            if (cacheKey != null) {
                val normalized = entries.map { it.copy(isMe = false) }
                jedis.setex(cacheKey, READ_CACHE_TTL_SECONDS, json.encodeToString(normalized))
            }
            return LeaderboardQueryResult(entries = entries, myEntry = myEntry)
        }
    }

    private fun buildMyEntry(
        jedis: Jedis,
        zsetKey: String,
        callerUser: UserRecord,
        myZeroRank: Long?,
    ): LeaderboardEntryDto? {
        if (myZeroRank == null || callerUser.shadowBanned) return null
        val myCompositeScore = jedis.zscore(zsetKey, callerUser.id) ?: return null
        return LeaderboardEntryDto(
            rank = myZeroRank.toInt() + 1,
            userId = callerUser.id,
            displayName = callerUser.displayName,
            avatarId = callerUser.avatarId,
            country = callerUser.country,
            score = floor(myCompositeScore).toInt(),
            isMe = true,
        )
    }

    private fun readCachedGlobal(
        jedis: Jedis,
        cacheKey: String,
        callerUserId: String,
    ): List<LeaderboardEntryDto>? {
        val cachedJson = jedis.get(cacheKey)
        if (cachedJson.isNullOrBlank()) return null
        val cached = runCatching { json.decodeFromString<List<LeaderboardEntryDto>>(cachedJson) }.getOrNull()
        return cached?.map { it.copy(isMe = it.userId == callerUserId) }
    }

    private fun fetchGlobalSlice(
        jedis: Jedis,
        zsetKey: String,
        callerUserId: String,
        myZeroRank: Long?,
        total: Int,
        limit: Int,
        aroundMe: Boolean,
    ): List<LeaderboardEntryDto> {
        val start =
            if (aroundMe && myZeroRank != null && total > limit) {
                val maxStart = (total - limit).coerceAtLeast(0)
                (myZeroRank.toInt() - limit / 2).coerceIn(0, maxStart)
            } else {
                0
            }
        val stop = (start + limit - 1).coerceAtMost(total - 1)
        val tuples = jedis.zrevrangeWithScores(zsetKey, start.toLong(), stop.toLong())
        val users = userRepository.findByIds(tuples.map { it.element })
        return tuples.mapIndexedNotNull { idx, tuple ->
            val user = users[tuple.element] ?: return@mapIndexedNotNull null
            if (user.banned || user.shadowBanned) return@mapIndexedNotNull null
            LeaderboardEntryDto(
                rank = start + idx + 1,
                userId = user.id,
                displayName = user.displayName,
                avatarId = user.avatarId,
                country = user.country,
                score = floor(tuple.score).toInt(),
                isMe = user.id == callerUserId,
            )
        }
    }

    private fun scanKeys(
        jedis: Jedis,
        pattern: String,
    ): List<String> {
        val keys = ArrayList<String>()
        var cursor = ScanParams.SCAN_POINTER_START
        val params = ScanParams().match(pattern).count(SCAN_BATCH_SIZE)
        do {
            val result = jedis.scan(cursor, params)
            keys.addAll(result.result)
            cursor = result.cursor
        } while (cursor != ScanParams.SCAN_POINTER_START)
        return keys
    }

    private fun deleteMatchingKeys(
        jedis: Jedis,
        pattern: String,
    ) {
        val keys = scanKeys(jedis, pattern)
        if (keys.isNotEmpty()) {
            jedis.del(*keys.toTypedArray())
        }
    }

    public companion object {
        public const val DAILY_KEY_PREFIX: String = "lb:daily:"
        public const val ALLTIME_KEY: String = "lb:alltime"
        public const val CACHE_PREFIX: String = "cache:lb"
        public const val DAILY_TTL_SECONDS: Long = 35L * 86_400L
        public const val READ_CACHE_TTL_SECONDS: Long = 60L
        private const val SCAN_BATCH_SIZE: Int = 200

        public fun dailyKey(dateUtc: String): String = "$DAILY_KEY_PREFIX$dateUtc"
    }
}
