package com.arrowflow.server.persistence

import com.arrowflow.server.domain.LeaderboardEntryDto
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentSkipListSet

/**
 * Thread-safe in-memory [LeaderboardStore] matching Redis ZSET composite tie-breaking
 * and shadow-ban exclusion semantics for Docker-free tests and 500 sub/s load testing.
 */
public class InMemoryLeaderboardStore(
    private val dailyRepository: DailyRepository,
    private val progressRepository: ProgressRepository,
    private val userRepository: UserRepository,
) : LeaderboardStore {
    private data class RankedMember(
        val userId: String,
        val score: Int,
        val compositeScore: Double,
    ) : Comparable<RankedMember> {
        override fun compareTo(other: RankedMember): Int {
            val cmp = other.compositeScore.compareTo(compositeScore)
            if (cmp != 0) return cmp
            return userId.compareTo(other.userId)
        }
    }

    private val dailyZsets = ConcurrentHashMap<String, ConcurrentSkipListSet<RankedMember>>()
    private val dailyByUser = ConcurrentHashMap<String, ConcurrentHashMap<String, RankedMember>>()
    private val allTimeZset = ConcurrentSkipListSet<RankedMember>()
    private val allTimeByUser = ConcurrentHashMap<String, RankedMember>()

    override fun recordDailyScore(
        dateUtc: String,
        userId: String,
        score: Int,
        submittedAtMs: Long,
    ) {
        val zset = dailyZsets.computeIfAbsent(dateUtc) { ConcurrentSkipListSet() }
        val userMap = dailyByUser.computeIfAbsent(dateUtc) { ConcurrentHashMap() }
        val composite = PersistenceHelpers.toCompositeZsetScore(score, submittedAtMs)
        val newMember = RankedMember(userId = userId, score = score, compositeScore = composite)
        synchronized(zset) {
            userMap.put(userId, newMember)?.let { old -> zset.remove(old) }
            zset.add(newMember)
        }
    }

    override fun recordAllTimeStars(
        userId: String,
        totalStars: Int,
        updatedAtMs: Long,
    ) {
        val composite = PersistenceHelpers.toCompositeZsetScore(totalStars, updatedAtMs)
        val newMember = RankedMember(userId = userId, score = totalStars, compositeScore = composite)
        synchronized(allTimeZset) {
            allTimeByUser.put(userId, newMember)?.let { old -> allTimeZset.remove(old) }
            allTimeZset.add(newMember)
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
            val zset = dailyZsets[dateUtc]
            val snapshot = if (zset != null) synchronized(zset) { zset.toList() } else emptyList()
            return queryGlobalSnapshot(snapshot, callerUser, limit, aroundMe)
        }
        val rows =
            when (scope) {
                LeaderboardScope.COUNTRY -> {
                    val list = dailyRepository.listPublicDailyScores(dateUtc, countryFilter = callerUser.country)
                    val users = userRepository.findByIds(list.map { it.userId })
                    list.mapNotNull { row ->
                        val user = users[row.userId] ?: return@mapNotNull null
                        RankedMember(
                            row.userId,
                            row.score,
                            PersistenceHelpers.toCompositeZsetScore(row.score, row.submittedAtMs),
                        ) to user
                    }
                }
                LeaderboardScope.FRIENDS -> {
                    val allowed = friendIds + callerUser.id
                    val list = dailyRepository.listPublicDailyScores(dateUtc, userIdsFilter = allowed)
                    val users = userRepository.findByIds(list.map { it.userId })
                    list.mapNotNull { row ->
                        val user = users[row.userId] ?: return@mapNotNull null
                        RankedMember(
                            row.userId,
                            row.score,
                            PersistenceHelpers.toCompositeZsetScore(row.score, row.submittedAtMs),
                        ) to user
                    }
                }
                LeaderboardScope.GLOBAL -> emptyList()
            }

        val rankedEntries =
            rows.mapIndexed { idx, (member, user) ->
                LeaderboardEntryDto(
                    rank = idx + 1,
                    userId = user.id,
                    displayName = user.displayName,
                    avatarId = user.avatarId,
                    country = user.country,
                    score = member.score,
                    isMe = user.id == callerUser.id,
                )
            }
        return PersistenceHelpers.sliceAroundOrTop(rankedEntries, callerUser.id, limit, aroundMe)
    }

    private fun queryGlobalSnapshot(
        snapshot: List<RankedMember>,
        callerUser: UserRecord,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult {
        if (!aroundMe) {
            return queryGlobalTop(snapshot, callerUser, limit)
        }
        val publicRows = ArrayList<Pair<RankedMember, UserRecord>>(snapshot.size)
        var myIdx = -1
        for (member in snapshot) {
            val user = userRepository.findById(member.userId)
            if (user != null && !user.banned && !user.shadowBanned) {
                if (user.id == callerUser.id) {
                    myIdx = publicRows.size
                }
                publicRows.add(member to user)
            }
        }
        val myEntry =
            if (myIdx >= 0) {
                val (m, u) = publicRows[myIdx]
                toEntryDto(myIdx + 1, m, u, isMe = true)
            } else {
                null
            }
        if (publicRows.size <= limit || myIdx < 0) {
            val entries =
                publicRows.take(limit).mapIndexed { idx, (m, u) ->
                    toEntryDto(idx + 1, m, u, isMe = u.id == callerUser.id)
                }
            return LeaderboardQueryResult(entries = entries, myEntry = myEntry)
        }
        val maxStart = (publicRows.size - limit).coerceAtLeast(0)
        val start = (myIdx - limit / 2).coerceIn(0, maxStart)
        val endExclusive = (start + limit).coerceAtMost(publicRows.size)
        val entries =
            (start until endExclusive).map { idx ->
                val (m, u) = publicRows[idx]
                toEntryDto(idx + 1, m, u, isMe = u.id == callerUser.id)
            }
        return LeaderboardQueryResult(entries = entries, myEntry = myEntry)
    }

    private fun queryGlobalTop(
        snapshot: List<RankedMember>,
        callerUser: UserRecord,
        limit: Int,
    ): LeaderboardQueryResult {
        val entries = ArrayList<LeaderboardEntryDto>(limit.coerceAtLeast(0))
        var myEntry: LeaderboardEntryDto? = null
        var publicRank = 0
        val callerExcluded = callerUser.banned || callerUser.shadowBanned
        val iter = snapshot.iterator()
        var done = false
        while (iter.hasNext() && !done) {
            val member = iter.next()
            val user = userRepository.findById(member.userId)
            if (user != null && !user.banned && !user.shadowBanned) {
                publicRank += 1
                val isMe = user.id == callerUser.id
                if (entries.size < limit) {
                    entries.add(toEntryDto(publicRank, member, user, isMe))
                }
                if (isMe) {
                    myEntry = toEntryDto(publicRank, member, user, isMe = true)
                }
                done = entries.size >= limit && (myEntry != null || callerExcluded)
            }
        }
        return LeaderboardQueryResult(entries = entries, myEntry = myEntry)
    }

    private fun toEntryDto(
        rank: Int,
        member: RankedMember,
        user: UserRecord,
        isMe: Boolean,
    ): LeaderboardEntryDto =
        LeaderboardEntryDto(
            rank = rank,
            userId = user.id,
            displayName = user.displayName,
            avatarId = user.avatarId,
            country = user.country,
            score = member.score,
            isMe = isMe,
        )

    override fun getAllTimeLeaderboard(
        scope: LeaderboardScope,
        callerUser: UserRecord,
        friendIds: Set<String>,
        limit: Int,
        aroundMe: Boolean,
    ): LeaderboardQueryResult {
        val rows =
            when (scope) {
                LeaderboardScope.GLOBAL -> {
                    val snapshot = synchronized(allTimeZset) { allTimeZset.toList() }
                    val users = userRepository.findByIds(snapshot.map { it.userId })
                    snapshot.mapNotNull { member ->
                        val user = users[member.userId] ?: return@mapNotNull null
                        if (user.banned || user.shadowBanned) return@mapNotNull null
                        member to user
                    }
                }
                LeaderboardScope.COUNTRY -> {
                    val list = progressRepository.listPublicAllTimeRanks(countryFilter = callerUser.country)
                    val users = userRepository.findByIds(list.map { it.userId })
                    list.mapNotNull { row ->
                        val user = users[row.userId] ?: return@mapNotNull null
                        RankedMember(
                            row.userId,
                            row.totalStars,
                            PersistenceHelpers.toCompositeZsetScore(row.totalStars, row.updatedAtMs),
                        ) to user
                    }
                }
                LeaderboardScope.FRIENDS -> {
                    val allowed = friendIds + callerUser.id
                    val list = progressRepository.listPublicAllTimeRanks(userIdsFilter = allowed)
                    val users = userRepository.findByIds(list.map { it.userId })
                    list.mapNotNull { row ->
                        val user = users[row.userId] ?: return@mapNotNull null
                        RankedMember(
                            row.userId,
                            row.totalStars,
                            PersistenceHelpers.toCompositeZsetScore(row.totalStars, row.updatedAtMs),
                        ) to user
                    }
                }
            }

        val rankedEntries =
            rows.mapIndexed { idx, (member, user) ->
                LeaderboardEntryDto(
                    rank = idx + 1,
                    userId = user.id,
                    displayName = user.displayName,
                    avatarId = user.avatarId,
                    country = user.country,
                    score = member.score,
                    isMe = user.id == callerUser.id,
                )
            }
        return PersistenceHelpers.sliceAroundOrTop(rankedEntries, callerUser.id, limit, aroundMe)
    }

    override fun removeUser(userId: String) {
        synchronized(allTimeZset) {
            allTimeByUser.remove(userId)?.let { old -> allTimeZset.remove(old) }
        }
        dailyZsets.forEach { (date, zset) ->
            val userMap = dailyByUser[date]
            synchronized(zset) {
                userMap?.remove(userId)?.let { old -> zset.remove(old) }
            }
        }
    }

    override fun invalidateReadCaches() = Unit

    override fun rebuildFromPostgres(
        dailyScores: List<DailyScoreRankRow>,
        allTimeRows: List<AllTimeRankRow>,
    ) {
        dailyZsets.clear()
        dailyByUser.clear()
        synchronized(allTimeZset) {
            allTimeZset.clear()
            allTimeByUser.clear()
        }
        dailyScores.forEach { row ->
            recordDailyScore(row.dateUtc, row.userId, row.score, row.submittedAtMs)
        }
        allTimeRows.forEach { row ->
            recordAllTimeStars(row.userId, row.totalStars, row.updatedAtMs)
        }
    }

    override fun isHealthy(): Boolean = true
}
