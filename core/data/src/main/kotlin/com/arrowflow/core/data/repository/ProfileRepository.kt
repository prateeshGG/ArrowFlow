package com.arrowflow.core.data.repository

import com.arrowflow.core.common.coroutines.DispatcherProvider
import com.arrowflow.core.common.moderation.DisplayNameValidation
import com.arrowflow.core.common.moderation.ProfanityFilter
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.common.time.TimeProvider
import com.arrowflow.core.data.local.db.ArrowFlowDatabase
import com.arrowflow.core.data.local.db.ProfileCacheEntity
import com.arrowflow.core.data.local.db.SocialAndPurchaseDao
import com.arrowflow.core.data.local.security.LocalSecurityMetadataStore
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.remote.AcceptedResponseDto
import com.arrowflow.core.data.remote.ArrowFlowApiClient
import com.arrowflow.core.data.remote.DeleteProfileResponseDto
import com.arrowflow.core.data.remote.ProfileUpdateRequestDto
import com.arrowflow.core.data.remote.ProfileUpdateResponseDto
import com.arrowflow.core.data.remote.ReportProfileRequestDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
public class ProfileRepository
    @Inject
    constructor(
        private val database: ArrowFlowDatabase,
        private val socialDao: SocialAndPurchaseDao,
        private val apiClient: ArrowFlowApiClient,
        private val profanityFilter: ProfanityFilter,
        private val userSettingsRepository: UserSettingsRepository,
        private val securityMetadataStore: LocalSecurityMetadataStore,
        private val dispatchers: DispatcherProvider,
        private val timeProvider: TimeProvider,
    ) {
        public fun observeProfile(): Flow<ProfileCacheEntity?> = socialDao.observeProfile()

        public suspend fun updateProfile(
            rawDisplayName: String,
            avatarId: Int,
            countryCode: String,
        ): AppResult<ProfileUpdateResponseDto> =
            withContext(dispatchers.io) {
                val validation = profanityFilter.validateDisplayName(rawDisplayName)
                if (validation is DisplayNameValidation.Invalid) {
                    return@withContext AppResult.Error(
                        AppError.Validation(
                            field = "displayName",
                            message = "Invalid display name: ${validation.reason}",
                        ),
                    )
                }
                val cleanName = (validation as DisplayNameValidation.Valid).normalized
                val normalizedCountry = countryCode.trim().uppercase()
                val result =
                    apiClient.updateProfile(
                        ProfileUpdateRequestDto(
                            displayName = cleanName,
                            avatarId = avatarId,
                            country = normalizedCountry,
                        ),
                    )
                if (result is AppResult.Success) {
                    val existing = socialDao.getProfile()
                    val resp = result.value
                    socialDao.upsertProfile(
                        ProfileCacheEntity(
                            userId = resp.userId,
                            displayName = resp.displayName,
                            avatarId = resp.avatarId,
                            country = resp.country,
                            friendCode = resp.friendCode,
                            inviteUrl = existing?.inviteUrl.orEmpty(),
                            cachedAtMs = timeProvider.nowEpochMs(),
                        ),
                    )
                }
                result
            }

        public suspend fun reportProfile(
            targetUserId: String,
            reason: String,
        ): AppResult<AcceptedResponseDto> =
            apiClient.reportProfile(ReportProfileRequestDto(targetUserId = targetUserId, reason = reason.trim()))

        public suspend fun deleteAccount(): AppResult<DeleteProfileResponseDto> =
            withContext(dispatchers.io) {
                val result = apiClient.deleteProfile()
                if (result is AppResult.Success && result.value.deleted) {
                    database.clearAllTables()
                    userSettingsRepository.clearAll()
                    securityMetadataStore.clear()
                }
                result
            }
    }
