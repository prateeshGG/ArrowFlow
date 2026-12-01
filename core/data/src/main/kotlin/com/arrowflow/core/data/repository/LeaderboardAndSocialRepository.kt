package com.arrowflow.core.data.repository

import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.db.FriendCacheEntity
import com.arrowflow.core.data.local.db.SocialAndPurchaseDao
import com.arrowflow.core.data.remote.AddFriendRequestDto
import com.arrowflow.core.data.remote.AddFriendResponseDto
import com.arrowflow.core.data.remote.AllTimeLeaderboardResponseDto
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.DailyLeaderboardResponseDto
import com.arrowflow.core.data.remote.FriendsListResponseDto
import com.arrowflow.core.data.remote.RemoveFriendResponseDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
public class LeaderboardAndSocialRepository
    @Inject
    constructor(
        private val socialDao: SocialAndPurchaseDao,
        private val apiClient: ArrowFlowApiClient,
        private val dispatchers: DispatcherProvider,
        private val timeProvider: TimeProvider,
    ) {
        public fun observeFriends(): Flow<List<FriendCacheEntity>> = socialDao.observeFriends()

        public suspend fun getDailyLeaderboard(
            dateUtc: String? = null,
            scope: String = SCOPE_GLOBAL,
            limit: Int = DEFAULT_LIMIT,
            around: String? = "me",
        ): AppResult<DailyLeaderboardResponseDto> =
            apiClient.getDailyLeaderboard(date = dateUtc, scope = scope, limit = limit, around = around)

        public suspend fun getAllTimeLeaderboard(
            scope: String = SCOPE_GLOBAL,
            limit: Int = DEFAULT_LIMIT,
            around: String? = "me",
        ): AppResult<AllTimeLeaderboardResponseDto> =
            apiClient.getAllTimeLeaderboard(scope = scope, limit = limit, around = around)

        public suspend fun refreshFriends(): AppResult<FriendsListResponseDto> =
            withContext(dispatchers.io) {
                val result = apiClient.getFriends()
                if (result is AppResult.Success) {
                    val now = timeProvider.nowEpochMs()
                    val entities =
                        result.value.friends.map { friend ->
                            FriendCacheEntity(
                                userId = friend.userId,
                                displayName = friend.displayName,
                                avatarId = friend.avatarId,
                                country = friend.country,
                                todayScore = friend.todayScore,
                                totalStars = friend.totalStars,
                                cachedAtMs = now,
                            )
                        }
                    socialDao.clearFriends()
                    socialDao.upsertFriends(entities)
                    val cachedProfile = socialDao.getProfile()
                    if (cachedProfile != null) {
                        socialDao.upsertProfile(
                            cachedProfile.copy(
                                friendCode = result.value.friendCode,
                                inviteUrl = result.value.inviteUrl,
                                cachedAtMs = now,
                            ),
                        )
                    }
                }
                result
            }

        public suspend fun addFriendByCode(friendCode: String): AppResult<AddFriendResponseDto> =
            withContext(dispatchers.io) {
                val result = apiClient.addFriend(AddFriendRequestDto(friendCode = friendCode.trim()))
                if (result is AppResult.Success && result.value.added) {
                    val friend = result.value.friend
                    socialDao.upsertFriends(
                        listOf(
                            FriendCacheEntity(
                                userId = friend.userId,
                                displayName = friend.displayName,
                                avatarId = friend.avatarId,
                                country = friend.country,
                                todayScore = friend.todayScore,
                                totalStars = friend.totalStars,
                                cachedAtMs = timeProvider.nowEpochMs(),
                            ),
                        ),
                    )
                }
                result
            }

        public suspend fun removeFriend(friendId: String): AppResult<RemoveFriendResponseDto> =
            withContext(dispatchers.io) {
                val result = apiClient.removeFriend(friendId)
                if (result is AppResult.Success && result.value.removed) {
                    socialDao.deleteFriend(friendId)
                }
                result
            }

        public companion object {
            public const val SCOPE_GLOBAL: String = "global"
            public const val SCOPE_COUNTRY: String = "country"
            public const val SCOPE_FRIENDS: String = "friends"
            public const val DEFAULT_LIMIT: Int = 50
        }
    }
