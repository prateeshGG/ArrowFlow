package com.arrowflow.feature.game

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.ArrowFlowSheet
import com.arrowflow.core.designsystem.component.CandyButton
import com.arrowflow.core.designsystem.component.CandyButtonVariant
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.HeartsRow
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.component.RoundIconButton
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

private const val NANOS_PER_MILLI = 1_000_000L
private const val FRAME_DROP_THRESHOLD_MS = 34L

@Composable
public fun GameRoute(
    levelIndex: Int,
    isDaily: Boolean,
    dailyDateUtc: String?,
    isRankedDaily: Boolean,
    onNavigateHome: () -> Unit,
    onNavigateToDaily: () -> Unit,
    modifier: Modifier = Modifier,
    renderer: BoardRenderer = ComposeCanvasBoardRenderer(),
    viewModel: GameViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { granted ->
            viewModel.onNotificationResponse(granted)
        }

    LaunchedEffect(levelIndex, isDaily, dailyDateUtc, isRankedDaily) {
        if (isDaily) {
            viewModel.startDaily(dateUtc = dailyDateUtc, isRanked = isRankedDaily)
        } else {
            viewModel.startCampaign(levelIndex = levelIndex)
        }
    }

    ObserveFrameDrops(
        levelIndex = state.levelIndex,
        isLoading = state.isLoading,
        onFrameDrop = viewModel::onFrameDrop,
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    viewModel.setPaused(true)
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = state.popup == GamePopupState.NONE) {
        viewModel.setPaused(true)
    }

    GameScreen(
        state = state,
        renderer = renderer,
        onTapArrow = viewModel::onTapArrow,
        onPauseClick = { viewModel.setPaused(true) },
        onResumeClick = { viewModel.setPaused(false) },
        onRestartClick = viewModel::onRestartLevel,
        onHomeClick = {
            viewModel.onQuitLevel()
            onNavigateHome()
        },
        onHintClick = viewModel::onUseHint,
        onUndoClick = viewModel::onUseUndo,
        onToggleSound = viewModel::toggleSound,
        onToggleHaptics = viewModel::toggleHaptics,
        onToggleMusic = viewModel::toggleMusic,
        onNextLevel = viewModel::onNextLevel,
        onWatchDoubleCoins = viewModel::onWatchRewardedDoubleCoins,
        onChallengeFriend = viewModel::openChallengeFriend,
        onBackToDaily = onNavigateToDaily,
        onWatchAdHeart = viewModel::onWatchRewardedExtraLife,
        onUseCoinsHeart = viewModel::onBuyExtraLifeWithCoins,
        onWatchAdHint = viewModel::onWatchRewardedForHint,
        onUseCoinsHint = viewModel::onBuyHintWithCoins,
        onWatchAdUndo = viewModel::onWatchRewardedForUndo,
        onUseCoinsUndo = viewModel::onBuyUndoWithCoins,
        onDismissSubPopup = viewModel::dismissSubPopup,
        onNotificationResponse = { wantAllow ->
            if (!wantAllow) {
                viewModel.onNotificationResponse(false)
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                viewModel.onNotificationResponse(true)
            } else if (
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.onNotificationResponse(true)
            } else {
                runCatching {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }.onFailure {
                    viewModel.onNotificationResponse(false)
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
public fun GameScreen(
    state: GameUiState,
    renderer: BoardRenderer,
    onTapArrow: (Int) -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onRestartClick: () -> Unit,
    onHomeClick: () -> Unit,
    onHintClick: () -> Unit,
    onUndoClick: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleMusic: (Boolean) -> Unit = {},
    onNextLevel: () -> Unit,
    onWatchDoubleCoins: () -> Unit,
    onChallengeFriend: () -> Unit,
    onBackToDaily: () -> Unit,
    onWatchAdHeart: () -> Unit,
    onUseCoinsHeart: () -> Unit,
    onWatchAdHint: () -> Unit,
    onUseCoinsHint: () -> Unit,
    onWatchAdUndo: () -> Unit,
    onUseCoinsUndo: () -> Unit,
    onDismissSubPopup: () -> Unit,
    onNotificationResponse: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    PaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16, vertical = GameTokens.Spacing.dp12),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            GameHudBar(state = state, onPauseClick = onPauseClick)

            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = GameTokens.Spacing.dp12),
                contentAlignment = Alignment.Center,
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(color = colors.primaryButtonFill)
                } else {
                    renderer.Render(
                        board = state.board,
                        colorblindMode = state.colorblindMode,
                        escapingProgress = state.escapingProgress,
                        bumpedArrowId = state.bumpedArrowId,
                        onArrowTap = onTapArrow,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            GameActionBar(
                hintsAvailable = state.hintsAvailable,
                undosAvailable = state.undosAvailable,
                onHintClick = onHintClick,
                onUndoClick = onUndoClick,
            )
        }

        state.toastMessage?.let { key ->
            val msg =
                when (key) {
                    "blocked" -> stringResource(R.string.game_blocked_toast)
                    "ad_unavailable" -> stringResource(R.string.game_ad_unavailable)
                    "not_enough_coins" -> stringResource(R.string.game_not_enough_coins)
                    else -> key
                }
            GameToast(
                message = msg,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp),
            )
        }

        WinConfettiOverlay(
            visible = state.popup == GamePopupState.WIN,
            reducedMotion = ArrowFlowTheme.motion.reducedMotion || state.batterySaverMode,
        )
    }

    RenderGamePopup(
        state = state,
        onResumeClick = onResumeClick,
        onRestartClick = onRestartClick,
        onHomeClick = onHomeClick,
        onToggleSound = onToggleSound,
        onToggleHaptics = onToggleHaptics,
        onToggleMusic = onToggleMusic,
        onNextLevel = onNextLevel,
        onWatchDoubleCoins = onWatchDoubleCoins,
        onChallengeFriend = onChallengeFriend,
        onBackToDaily = onBackToDaily,
        onWatchAdHeart = onWatchAdHeart,
        onUseCoinsHeart = onUseCoinsHeart,
        onWatchAdHint = onWatchAdHint,
        onUseCoinsHint = onUseCoinsHint,
        onWatchAdUndo = onWatchAdUndo,
        onUseCoinsUndo = onUseCoinsUndo,
        onDismissSubPopup = onDismissSubPopup,
        onNotificationResponse = onNotificationResponse,
    )
}

@Composable
private fun GameHudBar(
    state: GameUiState,
    onPauseClick: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeartsRow(
            lives = state.lives,
            maxLives = state.maxLives,
            contentDescription = stringResource(R.string.game_hearts_desc, state.lives, state.maxLives),
            breakingIndex = if (state.bumpedArrowId != null) state.lives else null,
        )
        Text(
            text =
                if (state.isDaily) {
                    stringResource(R.string.game_daily_title)
                } else {
                    stringResource(R.string.game_level_title, state.levelIndex)
                },
            style = MaterialTheme.typography.titleLarge,
            color = colors.navInk,
        )
        RoundIconButton(
            iconRes = ArrowFlowIconRes.Pause,
            contentDescription = stringResource(R.string.game_pause_desc),
            onClick = onPauseClick,
        )
    }
}

@Composable
private fun GameActionBar(
    hintsAvailable: Int,
    undosAvailable: Int,
    onHintClick: () -> Unit,
    onUndoClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = GameTokens.Spacing.dp8),
        horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp16, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CandyButton(
            text = stringResource(R.string.game_hint),
            onClick = onHintClick,
            variant = CandyButtonVariant.PRIMARY,
            leadingIconRes = ArrowFlowIconRes.Hint,
            badgeCount = hintsAvailable,
            contentDescription = "${stringResource(R.string.game_hint)} ($hintsAvailable)",
            modifier = Modifier.weight(1f),
        )
        CandyButton(
            text = stringResource(R.string.game_undo),
            onClick = onUndoClick,
            variant = CandyButtonVariant.DANGER,
            leadingIconRes = ArrowFlowIconRes.Undo,
            badgeCount = undosAvailable,
            contentDescription = "${stringResource(R.string.game_undo)} ($undosAvailable)",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun RenderGamePopup(
    state: GameUiState,
    onResumeClick: () -> Unit,
    onRestartClick: () -> Unit,
    onHomeClick: () -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleMusic: (Boolean) -> Unit = {},
    onNextLevel: () -> Unit,
    onWatchDoubleCoins: () -> Unit,
    onChallengeFriend: () -> Unit,
    onBackToDaily: () -> Unit,
    onWatchAdHeart: () -> Unit,
    onUseCoinsHeart: () -> Unit,
    onWatchAdHint: () -> Unit,
    onUseCoinsHint: () -> Unit,
    onWatchAdUndo: () -> Unit,
    onUseCoinsUndo: () -> Unit,
    onDismissSubPopup: () -> Unit,
    onNotificationResponse: (Boolean) -> Unit,
) {
    when (state.popup) {
        GamePopupState.NONE -> Unit
        GamePopupState.PAUSED ->
            PausePopup(
                state = state,
                onResume = onResumeClick,
                onRestart = onRestartClick,
                onHome = onHomeClick,
                onToggleSound = onToggleSound,
                onToggleHaptics = onToggleHaptics,
                onToggleMusic = onToggleMusic,
            )
        GamePopupState.WIN ->
            WinPopup(
                state = state,
                onNextLevel = onNextLevel,
                onWatchDoubleCoins = onWatchDoubleCoins,
                onReplay = onRestartClick,
                onChallengeFriend = onChallengeFriend,
                onBackToDaily = onBackToDaily,
            )
        GamePopupState.OUT_OF_HEARTS ->
            OutOfHeartsPopup(
                state = state,
                onWatchAdHeart = onWatchAdHeart,
                onUseCoinsHeart = onUseCoinsHeart,
                onTryAgain = onRestartClick,
            )
        GamePopupState.NEED_HINT ->
            NeedBoosterSheet(
                isHint = true,
                coinPrice = state.hintCoinPrice,
                onWatchAd = onWatchAdHint,
                onUseCoins = onUseCoinsHint,
                onDismiss = onDismissSubPopup,
            )
        GamePopupState.NEED_UNDO ->
            NeedBoosterSheet(
                isHint = false,
                coinPrice = state.undoCoinPrice,
                onWatchAd = onWatchAdUndo,
                onUseCoins = onUseCoinsUndo,
                onDismiss = onDismissSubPopup,
            )
        GamePopupState.CHALLENGE_FRIEND ->
            ChallengeFriendPopup(state = state, onDismiss = onDismissSubPopup)
        GamePopupState.NOTIFICATION_PROMPT ->
            FirstWinNotificationSheet(
                onAllow = { onNotificationResponse(true) },
                onNotNow = { onNotificationResponse(false) },
            )
    }
}

@Composable
private fun FirstWinNotificationSheet(
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    ArrowFlowSheet(
        title = stringResource(R.string.game_notif_title),
        closeContentDescription = stringResource(R.string.game_close),
        onDismiss = onNotNow,
    ) {
        ArrowFlowIcon(
            resId = ArrowFlowIconRes.Bell,
            contentDescription = null,
            size = 44.dp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Text(
            text = stringResource(R.string.game_notif_body),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
        )
        GameButton(
            text = stringResource(R.string.game_notif_allow),
            onClick = onAllow,
            modifier = Modifier.fillMaxWidth(),
        )
        GameSecondaryButton(
            text = stringResource(R.string.game_notif_not_now),
            onClick = onNotNow,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ObserveFrameDrops(
    levelIndex: Int,
    isLoading: Boolean,
    onFrameDrop: (Long) -> Unit,
) {
    val view = LocalView.current
    val activity = remember(view) { view.context.findActivity() }
    val currentOnFrameDrop by rememberUpdatedState(onFrameDrop)
    DisposableEffect(activity, levelIndex, isLoading) {
        if (activity == null || isLoading) {
            onDispose {}
        } else {
            val window = activity.window
            val listener =
                Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
                    val durationMs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION) / NANOS_PER_MILLI
                    if (durationMs > FRAME_DROP_THRESHOLD_MS) {
                        currentOnFrameDrop(durationMs)
                    }
                }
            val handler = Handler(Looper.getMainLooper())
            runCatching { window?.addOnFrameMetricsAvailableListener(listener, handler) }
            onDispose {
                runCatching { window?.removeOnFrameMetricsAvailableListener(listener) }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
