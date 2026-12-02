package com.arrowflow.feature.leaderboard

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arrowflow.core.analytics.AnalyticsEvent
import com.arrowflow.core.analytics.AnalyticsTracker
import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.local.db.FriendCacheEntity
import com.arrowflow.core.data.remote.LeaderboardEntryDto
import com.arrowflow.core.data.repository.LeaderboardAndSocialRepository
import com.arrowflow.core.data.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

public enum class LeaderboardBoardType {
    DAILY,
    ALL_TIME,
}

public enum class LeaderboardScope(
    public val apiValue: String,
) {
    GLOBAL(LeaderboardAndSocialRepository.SCOPE_GLOBAL),
    COUNTRY(LeaderboardAndSocialRepository.SCOPE_COUNTRY),
    FRIENDS(LeaderboardAndSocialRepository.SCOPE_FRIENDS),
}

@Immutable
public data class LeaderboardUiState(
    public val isLoading: Boolean = true,
    public val killSwitchActive: Boolean = false,
    public val boardType: LeaderboardBoardType = LeaderboardBoardType.DAILY,
    public val scope: LeaderboardScope = LeaderboardScope.GLOBAL,
    public val entries: List<LeaderboardEntryDto> = emptyList(),
    public val myEntry: LeaderboardEntryDto? = null,
    public val networkError: Boolean = false,
    public val showFriendsDialog: Boolean = false,
    public val friendCode: String = "",
    public val inviteUrl: String = "",
    public val friends: List<FriendCacheEntity> = emptyList(),
    public val toastKey: String? = null,
)

@HiltViewModel
public class LeaderboardViewModel
    @Inject
    constructor(
        private val socialRepository: LeaderboardAndSocialRepository,
        private val profileRepository: ProfileRepository,
        private val remoteConfigProvider: RemoteConfigProvider,
        private val analyticsTracker: AnalyticsTracker,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(LeaderboardUiState())
        private var loadJob: Job? = null
        public val uiState: StateFlow<LeaderboardUiState> = mutableState.asStateFlow()

        init {
            observeSupporting()
            loadBoard()
        }

        private fun observeSupporting() {
            viewModelScope.launch {
                socialRepository.observeFriends().collectLatest { list ->
                    mutableState.value = mutableState.value.copy(friends = list)
                }
            }
            viewModelScope.launch {
                profileRepository.observeProfile().collectLatest { profile ->
                    if (profile != null) {
                        mutableState.value =
                            mutableState.value.copy(
                                friendCode = profile.friendCode,
                                inviteUrl = profile.inviteUrl,
                            )
                    }
                }
            }
            viewModelScope.launch {
                remoteConfigProvider.config.collectLatest { cfg ->
                    mutableState.value = mutableState.value.copy(killSwitchActive = cfg.leaderboardKillSwitch)
                }
            }
        }

        public fun selectBoardType(type: LeaderboardBoardType) {
            mutableState.value = mutableState.value.copy(boardType = type)
            loadBoard()
        }

        public fun selectScope(scope: LeaderboardScope) {
            mutableState.value = mutableState.value.copy(scope = scope)
            loadBoard()
        }

        public fun loadBoard() {
            val cur = mutableState.value
            if (cur.killSwitchActive) {
                mutableState.value = cur.copy(isLoading = false, entries = emptyList(), myEntry = null)
                return
            }
            loadJob?.cancel()
            loadJob = viewModelScope.launch {
                mutableState.value = mutableState.value.copy(isLoading = true, networkError = false)
                when (cur.boardType) {
                    LeaderboardBoardType.DAILY -> {
                        when (val res = socialRepository.getDailyLeaderboard(scope = cur.scope.apiValue)) {
                            is AppResult.Success ->
                                mutableState.value =
                                    mutableState.value.copy(
                                        isLoading = false,
                                        entries = res.value.entries,
                                        myEntry = res.value.myEntry,
                                        networkError = false,
                                    )
                            is AppResult.Error ->
                                mutableState.value =
                                    mutableState.value.copy(isLoading = false, networkError = true)
                        }
                    }
                    LeaderboardBoardType.ALL_TIME -> {
                        when (val res = socialRepository.getAllTimeLeaderboard(scope = cur.scope.apiValue)) {
                            is AppResult.Success ->
                                mutableState.value =
                                    mutableState.value.copy(
                                        isLoading = false,
                                        entries = res.value.entries,
                                        myEntry = res.value.myEntry,
                                        networkError = false,
                                    )
                            is AppResult.Error ->
                                mutableState.value =
                                    mutableState.value.copy(isLoading = false, networkError = true)
                        }
                    }
                }
            }
        }

        public fun openFriendsDialog(open: Boolean) {
            mutableState.value = mutableState.value.copy(showFriendsDialog = open)
            if (open) {
                viewModelScope.launch {
                    val res = socialRepository.refreshFriends()
                    if (res is AppResult.Success) {
                        mutableState.value =
                            mutableState.value.copy(
                                friendCode = res.value.friendCode,
                                inviteUrl = res.value.inviteUrl,
                            )
                    }
                }
            }
        }

        public fun addFriendByCode(code: String) {
            if (code.isBlank()) return
            viewModelScope.launch {
                when (socialRepository.addFriendByCode(code)) {
                    is AppResult.Success -> showToast("friend_added")
                    is AppResult.Error -> showToast("action_failed")
                }
            }
        }

        public fun removeFriend(friendId: String) {
            viewModelScope.launch {
                socialRepository.removeFriend(friendId)
            }
        }

        public fun reportUser(userId: String) {
            viewModelScope.launch {
                when (profileRepository.reportProfile(userId, "inappropriate_name")) {
                    is AppResult.Success -> showToast("report_sent")
                    is AppResult.Error -> showToast("action_failed")
                }
            }
        }

        public fun onInviteShared() {
            analyticsTracker.track(AnalyticsEvent.ShareClick("friends_invite"))
        }

        public fun onCodeCopied() {
            showToast("code_copied")
        }

        private fun showToast(key: String) {
            mutableState.value = mutableState.value.copy(toastKey = key)
            viewModelScope.launch {
                delay(TOAST_DURATION_MS)
                mutableState.value = mutableState.value.copy(toastKey = null)
            }
        }
    }

private const val TOAST_DURATION_MS = 2_000L
