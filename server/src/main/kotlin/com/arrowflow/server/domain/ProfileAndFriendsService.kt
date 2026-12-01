package com.arrowflow.server.domain

import com.arrowflow.core.common.moderation.DisplayNameValidation
import com.arrowflow.core.common.moderation.ProfanityFilter
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.server.config.ServerConfig
import com.arrowflow.server.persistence.FriendsRepository
import com.arrowflow.server.persistence.LeaderboardStore
import com.arrowflow.server.persistence.ReportRepository
import com.arrowflow.server.persistence.UserRecord
import com.arrowflow.server.persistence.UserRepository
import io.ktor.http.HttpStatusCode
import java.util.Locale

public class ProfileAndFriendsService(
    private val config: ServerConfig,
    private val timeProvider: TimeProvider,
    private val profanityFilter: ProfanityFilter,
    private val userRepository: UserRepository,
    private val friendsRepository: FriendsRepository,
    private val reportRepository: ReportRepository,
    private val leaderboardStore: LeaderboardStore,
) {
    public fun updateProfile(
        user: UserRecord,
        request: ProfileUpdateRequest,
    ): ProfileUpdateResponse {
        val normalizedName = validateDisplayNameOrThrow(request.displayName)
        val normalizedCountry = validateAvatarAndCountry(request.avatarId, request.country)
        val updated =
            userRepository.updateProfile(
                userId = user.id,
                displayName = normalizedName,
                avatarId = request.avatarId,
                country = normalizedCountry,
                nowMs = timeProvider.nowEpochMs(),
            )
        leaderboardStore.invalidateReadCaches()
        return ProfileUpdateResponse(
            userId = updated.id,
            displayName = updated.displayName,
            avatarId = updated.avatarId,
            country = updated.country,
            friendCode = updated.friendCode,
        )
    }

    public fun reportProfile(
        reporter: UserRecord,
        request: ReportProfileRequest,
    ): AcceptedResponse {
        val reason = validateReportTarget(reporter.id, request)
        val nowMs = timeProvider.nowEpochMs()
        val totalReports = reportRepository.recordReport(reporter.id, request.targetUserId, reason, nowMs)
        if (totalReports >= config.reportShadowBanThreshold) {
            userRepository.markShadowBanned(request.targetUserId, nowMs)
            leaderboardStore.removeUser(request.targetUserId)
        }
        return AcceptedResponse(accepted = true)
    }

    public fun deleteProfile(user: UserRecord): DeleteProfileResponse {
        leaderboardStore.removeUser(user.id)
        userRepository.deleteUser(user.id)
        return DeleteProfileResponse(deleted = true)
    }

    public fun listFriends(user: UserRecord): FriendsListResponse {
        val todayUtc = DailyChallengeService.currentUtcDate(timeProvider.nowEpochMs()).toString()
        val friends =
            friendsRepository.listFriends(user.id, todayUtc).map { f ->
                FriendSummaryDto(
                    userId = f.userId,
                    displayName = f.displayName,
                    avatarId = f.avatarId,
                    country = f.country,
                    todayScore = f.todayScore,
                    totalStars = f.totalStars,
                )
            }
        return FriendsListResponse(
            friendCode = user.friendCode,
            inviteUrl = "https://arrowflow.app/invite/${user.friendCode}",
            friends = friends,
        )
    }

    public fun addFriend(
        user: UserRecord,
        request: AddFriendRequest,
    ): AddFriendResponse {
        val target = resolveFriendTarget(request)
        if (target.id == user.id) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "SELF_ACTION_NOT_ALLOWED",
                "Cannot add yourself as a friend",
            )
        }
        val added = friendsRepository.addFriendBidirectional(user.id, target.id, timeProvider.nowEpochMs())
        if (!added) {
            throw ApiException(
                HttpStatusCode.Conflict,
                "ALREADY_FRIENDS",
                "Already connected with friend ${target.id}",
            )
        }
        return AddFriendResponse(
            added = true,
            friend =
                FriendSummaryDto(
                    userId = target.id,
                    displayName = target.displayName,
                    avatarId = target.avatarId,
                    country = target.country,
                    todayScore = null,
                    totalStars = 0,
                ),
        )
    }

    public fun removeFriend(
        user: UserRecord,
        friendId: String,
    ): RemoveFriendResponse {
        val cleanId = friendId.trim()
        require(cleanId.isNotEmpty()) { "friendId cannot be blank" }
        val removed = friendsRepository.removeFriendBidirectional(user.id, cleanId)
        return RemoveFriendResponse(removed = removed)
    }

    private fun validateDisplayNameOrThrow(rawName: String): String =
        when (val validation = profanityFilter.validateDisplayName(rawName)) {
            is DisplayNameValidation.Valid -> validation.normalized
            is DisplayNameValidation.Invalid ->
                throw ApiException(
                    HttpStatusCode.BadRequest,
                    "INVALID_DISPLAY_NAME",
                    "Display name rejected: ${validation.reason.name}",
                    field = "displayName",
                )
        }

    private fun validateAvatarAndCountry(
        avatarId: Int,
        country: String,
    ): String {
        require(avatarId >= 0) { "avatarId must be >= 0" }
        val normalized = country.trim().uppercase(Locale.ROOT)
        require(ISO_COUNTRY_REGEX.matches(normalized)) {
            "country must be a 2-letter ISO-3166 alpha-2 code"
        }
        return normalized
    }

    private fun validateReportTarget(
        reporterId: String,
        request: ReportProfileRequest,
    ): String {
        val reason = request.reason.trim()
        require(reason.isNotEmpty() && reason.length <= MAX_REPORT_REASON_LEN) {
            "reason must be between 1 and $MAX_REPORT_REASON_LEN characters"
        }
        if (request.targetUserId == reporterId) {
            throw ApiException(
                HttpStatusCode.BadRequest,
                "SELF_ACTION_NOT_ALLOWED",
                "Cannot report your own profile",
                field = "targetUserId",
            )
        }
        userRepository.findById(request.targetUserId)
            ?: throw ApiException(
                HttpStatusCode.NotFound,
                "USER_NOT_FOUND",
                "Target user does not exist",
                field = "targetUserId",
            )
        return reason
    }

    private fun resolveFriendTarget(request: AddFriendRequest): UserRecord {
        val code = request.friendCode?.trim()?.takeIf { it.isNotEmpty() }
        val targetId = request.friendUserId?.trim()?.takeIf { it.isNotEmpty() }
        require(code != null || targetId != null) { "Provide friendCode or friendUserId" }
        val found =
            if (code != null) {
                userRepository.findByFriendCode(code)
            } else {
                userRepository.findById(targetId!!)
            }
        return found ?: throw ApiException(
            HttpStatusCode.NotFound,
            "FRIEND_CODE_NOT_FOUND",
            "No user found matching friend invite",
        )
    }

    private companion object {
        private val ISO_COUNTRY_REGEX = Regex("""^[A-Z]{2}$""")
        private const val MAX_REPORT_REASON_LEN: Int = 256
    }
}
