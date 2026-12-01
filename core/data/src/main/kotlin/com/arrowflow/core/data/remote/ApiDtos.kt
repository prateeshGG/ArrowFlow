package com.arrowflow.core.data.remote

import kotlinx.serialization.Serializable

@Serializable
public data class ErrorDetailDto(
    public val code: String,
    public val message: String,
    public val field: String? = null,
    public val retryAfterSeconds: Int? = null,
)

@Serializable
public data class ErrorResponseDto(
    public val error: ErrorDetailDto,
)

@Serializable
public data class HealthResponseDto(
    public val status: String,
    public val service: String,
    public val serverTimeMs: Long,
)

@Serializable
public data class ReadyResponseDto(
    public val status: String,
    public val postgres: String,
    public val redis: String,
)

@Serializable
public data class DailyTodayResponseDto(
    public val dateUtc: String,
    public val seed: Long,
    public val difficultyTag: String,
    public val generatorVersion: Int,
    public val parMoves: Int,
    public val parTimeMs: Long,
    public val serverTimeMs: Long,
)

@Serializable
public data class DailyTapDto(
    public val tMs: Long,
    public val arrowId: Int,
)

@Serializable
public data class DailySubmitRequestDto(
    public val dateUtc: String,
    public val taps: List<DailyTapDto>,
    public val integrityToken: String? = null,
)

@Serializable
public data class DailySubmitResponseDto(
    public val accepted: Boolean,
    public val rank: Int,
    public val score: Int,
    public val mistakes: Int,
    public val moves: Int,
    public val timeMs: Long,
    public val streak: Int,
    public val replayHash: String,
    public val alreadyRanked: Boolean,
)

@Serializable
public data class LeaderboardEntryDto(
    public val rank: Int,
    public val userId: String,
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
    public val score: Int,
    public val isMe: Boolean,
)

@Serializable
public data class DailyLeaderboardResponseDto(
    public val dateUtc: String,
    public val scope: String,
    public val entries: List<LeaderboardEntryDto>,
    public val myEntry: LeaderboardEntryDto? = null,
)

@Serializable
public data class AllTimeLeaderboardResponseDto(
    public val scope: String,
    public val entries: List<LeaderboardEntryDto>,
    public val myEntry: LeaderboardEntryDto? = null,
)

@Serializable
public data class InventoryDeltaDto(
    public val deltaId: String,
    public val itemType: String,
    public val amount: Int,
    public val reason: String,
    public val createdAtMs: Long,
)

@Serializable
public data class ProgressSyncRequestDto(
    public val maxLevel: Int,
    public val levelStars: Map<Int, Int>,
    public val inventoryDeltas: List<InventoryDeltaDto> = emptyList(),
)

@Serializable
public data class InventoryDto(
    public val coins: Int,
    public val hints: Int,
    public val undos: Int,
    public val lives: Int,
    public val streakFreezes: Int,
    public val unlockedThemes: List<String>,
)

@Serializable
public data class StreakDto(
    public val current: Int,
    public val best: Int,
    public val lastCompletedDateUtc: String? = null,
    public val freezesAvailable: Int,
)

@Serializable
public data class ProgressSyncResponseDto(
    public val mergedMaxLevel: Int,
    public val mergedLevelStars: Map<Int, Int>,
    public val inventory: InventoryDto,
)

@Serializable
public data class ProgressGetResponseDto(
    public val maxLevel: Int,
    public val levelStars: Map<Int, Int>,
    public val inventory: InventoryDto,
    public val streak: StreakDto,
)

@Serializable
public data class ProfileUpdateRequestDto(
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
)

@Serializable
public data class ProfileUpdateResponseDto(
    public val userId: String,
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
    public val friendCode: String,
)

@Serializable
public data class ReportProfileRequestDto(
    public val targetUserId: String,
    public val reason: String,
)

@Serializable
public data class AcceptedResponseDto(
    public val accepted: Boolean,
)

@Serializable
public data class DeleteProfileResponseDto(
    public val deleted: Boolean,
)

@Serializable
public data class FriendSummaryDto(
    public val userId: String,
    public val displayName: String,
    public val avatarId: Int,
    public val country: String,
    public val todayScore: Int? = null,
    public val totalStars: Int,
)

@Serializable
public data class FriendsListResponseDto(
    public val friendCode: String,
    public val inviteUrl: String,
    public val friends: List<FriendSummaryDto>,
)

@Serializable
public data class AddFriendRequestDto(
    public val friendCode: String? = null,
    public val friendUserId: String? = null,
)

@Serializable
public data class AddFriendResponseDto(
    public val added: Boolean,
    public val friend: FriendSummaryDto,
)

@Serializable
public data class RemoveFriendResponseDto(
    public val removed: Boolean,
)

@Serializable
public data class BillingVerifyRequestDto(
    public val productId: String,
    public val purchaseToken: String,
    public val integrityToken: String? = null,
)

@Serializable
public data class BillingVerifyResponseDto(
    public val verified: Boolean,
    public val state: String,
    public val grantedEntitlements: List<String>,
    public val coinsGranted: Int,
)

@Serializable
public data class FeatureFlagsDto(
    public val adsKillSwitch: Boolean,
    public val iapKillSwitch: Boolean,
    public val leaderboardKillSwitch: Boolean,
    public val arrowPassEnabled: Boolean,
)

@Serializable
public data class ConfigResponseDto(
    public val minSupportedVersion: Int,
    public val maintenanceMode: Boolean,
    public val featureFlags: FeatureFlagsDto,
)
