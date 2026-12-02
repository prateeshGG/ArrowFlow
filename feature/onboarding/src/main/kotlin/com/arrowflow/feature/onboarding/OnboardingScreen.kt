package com.arrowflow.feature.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.designsystem.component.ArrowBoard
import com.arrowflow.core.designsystem.component.ArrowFlowDialog
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.ArrowFlowSheet
import com.arrowflow.core.designsystem.component.ArrowFlowWordmark
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameCard
import com.arrowflow.core.designsystem.component.GameProgress
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.HeartsRow
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun OnboardingRoute(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnFinish by rememberUpdatedState(onFinish)

    LaunchedEffect(Unit) {
        viewModel.initialize()
    }
    LaunchedEffect(state.completed) {
        if (state.completed) {
            currentOnFinish()
        }
    }

    OnboardingScreen(
        state = state,
        onSelectAge = viewModel::selectAge,
        onAcceptConsent = { viewModel.submitConsent(personalizedAllowed = true) },
        onDeclineConsent = { viewModel.submitConsent(personalizedAllowed = false) },
        onOpenManageConsent = viewModel::openManageConsent,
        onOpenLegal = viewModel::openLegal,
        onTapTutorialArrow = viewModel::tapTutorialArrow,
        onSkipTutorials = viewModel::skipTutorials,
        modifier = modifier,
    )
}

@Composable
public fun OnboardingScreen(
    state: OnboardingUiState,
    onSelectAge: (AgeBracket) -> Unit,
    onAcceptConsent: () -> Unit,
    onDeclineConsent: () -> Unit,
    onOpenManageConsent: (Boolean) -> Unit,
    onOpenLegal: (String?) -> Unit,
    onTapTutorialArrow: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onSkipTutorials: () -> Unit = {},
) {
    PaperBackground(modifier = modifier.fillMaxSize()) {
        when (state.stage) {
            OnboardingStage.SPLASH -> SplashContent()
            OnboardingStage.AGE_AND_CONSENT ->
                AgeAndConsentContent(
                    state = state,
                    onSelectAge = onSelectAge,
                    onAcceptConsent = onAcceptConsent,
                    onOpenManageConsent = { onOpenManageConsent(true) },
                    onOpenLegal = onOpenLegal,
                )
            OnboardingStage.TUTORIAL_PLAY ->
                TutorialPlayContent(
                    state = state,
                    onTapArrow = onTapTutorialArrow,
                    onSkipTutorials = onSkipTutorials,
                )
        }
    }

    if (state.showManageConsentDialog) {
        ManageConsentDialog(
            onAccept = onAcceptConsent,
            onDecline = onDeclineConsent,
            onDismiss = { onOpenManageConsent(false) },
        )
    }
    if (state.legalDialogType != null) {
        LegalInfoDialog(
            type = state.legalDialogType,
            onDismiss = { onOpenLegal(null) },
        )
    }
}

@Composable
private fun SplashContent() {
    val colors = ArrowFlowTheme.colors
    val motion = ArrowFlowTheme.motion
    val loadProgress = remember { Animatable(if (motion.reducedMotion) 0.85f else 0.15f) }
    LaunchedEffect(Unit) {
        if (!motion.reducedMotion) {
            loadProgress.animateTo(0.88f, tween(durationMillis = 900))
        }
    }
    val pulseTransition = rememberInfiniteTransition(label = "splashPulse")
    val emblemScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (motion.reducedMotion) 1f else 1.05f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "emblemScale",
    )
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(GameTokens.Spacing.dp32),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ArrowFlowWordmark(title = "ArrowFlow")
        Spacer(modifier = Modifier.height(GameTokens.Spacing.dp24))
        InterlockingArrowsEmblem(modifier = Modifier.size(140.dp).scale(emblemScale))
        Spacer(modifier = Modifier.height(GameTokens.Spacing.dp32))
        Text(
            text = stringResource(R.string.onboarding_loading),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textMuted,
        )
        Spacer(modifier = Modifier.height(GameTokens.Spacing.dp12))
        GameProgress(
            progress = loadProgress.value,
            modifier = Modifier.widthIn(max = 260.dp),
        )
        Spacer(modifier = Modifier.height(GameTokens.Spacing.dp24))
        Text(
            text = stringResource(R.string.onboarding_version, "1.0.0"),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textMuted,
        )
    }
}

@Composable
private fun AgeAndConsentContent(
    state: OnboardingUiState,
    onSelectAge: (AgeBracket) -> Unit,
    onAcceptConsent: () -> Unit,
    onOpenManageConsent: () -> Unit,
    onOpenLegal: (String) -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(GameTokens.Spacing.dp16),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GameCard(
            modifier = Modifier.widthIn(max = GameTokens.Sizes.contentMaxWidth).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(GameTokens.Spacing.dp24),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp16),
            ) {
                InterlockingArrowsEmblem(modifier = Modifier.size(72.dp))
                Text(
                    text = stringResource(R.string.onboarding_before_we_start),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.navInk,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.onboarding_consent_summary),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                )
                AgeSelectorBox(selected = state.selectedAge, onSelectAge = onSelectAge)
                GameButton(
                    text = stringResource(R.string.onboarding_accept_continue),
                    onClick = onAcceptConsent,
                    enabled = state.selectedAge != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                GameSecondaryButton(
                    text = stringResource(R.string.onboarding_manage_choices),
                    onClick = onOpenManageConsent,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp12)) {
                    GameTextButton(
                        text = stringResource(R.string.onboarding_privacy_policy),
                        onClick = { onOpenLegal("privacy") },
                        color = colors.textMuted,
                    )
                    GameTextButton(
                        text = stringResource(R.string.onboarding_terms),
                        onClick = { onOpenLegal("terms") },
                        color = colors.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun AgeSelectorBox(
    selected: AgeBracket?,
    onSelectAge: (AgeBracket) -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val options =
        listOf(
            AgeBracket.UNDER_13 to stringResource(R.string.onboarding_age_under_13),
            AgeBracket.AGE_13_TO_17 to stringResource(R.string.onboarding_age_13_to_17),
            AgeBracket.AGE_18_PLUS to stringResource(R.string.onboarding_age_18_plus),
        )
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(GameTokens.Radius.md))
                .background(colors.surfaceRaised)
                .padding(GameTokens.Spacing.dp12),
        verticalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp8),
    ) {
        Text(
            text = stringResource(R.string.onboarding_age_question),
            style = MaterialTheme.typography.titleMedium,
            color = colors.navInk,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        options.forEach { (bracket, label) ->
            val isSelected = bracket == selected
            val shape = RoundedCornerShape(GameTokens.Radius.pill)
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = GameTokens.Sizes.secondaryButtonHeight)
                        .clip(shape)
                        .background(if (isSelected) colors.primaryButtonFill else colors.surface, shape)
                        .border(
                            BorderStroke(2.dp, if (isSelected) colors.primaryButtonLip else colors.boardBorder),
                            shape,
                        ).clickable(role = Role.RadioButton) { onSelectAge(bracket) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isSelected) colors.onPrimaryButton else colors.navInk,
                )
            }
        }
    }
}

@Composable
private fun TutorialPlayContent(
    state: OnboardingUiState,
    onTapArrow: (Int) -> Unit,
    onSkipTutorials: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(GameTokens.Spacing.dp16),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeartsRow(lives = state.lives, contentDescription = "${state.lives} hearts")
            Text(
                text =
                    stringResource(
                        R.string.onboarding_tutorial_level_title,
                        state.tutorialLevelIndex,
                        state.tutorialTotalCount,
                    ),
                style = MaterialTheme.typography.titleLarge,
                color = colors.navInk,
            )
            GameTextButton(
                text = stringResource(R.string.onboarding_skip),
                onClick = onSkipTutorials,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GameTokens.Spacing.dp12),
        ) {
            GameCard {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val handMotion = ArrowFlowTheme.motion
                    val handTransition = rememberInfiniteTransition(label = "handBounce")
                    val handOffsetY by handTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = if (handMotion.reducedMotion) 0f else -4f,
                        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
                        label = "handY",
                    )
                    ArrowFlowIcon(
                        resId = if (state.bumpMessageVisible) ArrowFlowIconRes.Warning else ArrowFlowIconRes.TouchHand,
                        contentDescription = null,
                        size = 28.dp,
                        modifier = Modifier.offset(y = handOffsetY.dp),
                    )
                    val coachRes =
                        when (state.tutorialLevelIndex) {
                            1 -> R.string.onboarding_tutorial_coach
                            2 -> R.string.onboarding_tutorial_coach_2
                            else -> R.string.onboarding_tutorial_coach_3
                        }
                    Text(
                        text =
                            if (state.bumpMessageVisible) {
                                stringResource(R.string.onboarding_tutorial_bump)
                            } else {
                                stringResource(coachRes)
                            },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.navInk,
                    )
                }
            }
            ArrowBoard(
                board = state.board,
                onArrowTap = onTapArrow,
                boardContentDescription = stringResource(R.string.onboarding_tutorial_board_desc),
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.height(GameTokens.Spacing.dp24))
    }
}

@Composable
private fun ManageConsentDialog(
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onDismiss: () -> Unit,
) {
    ArrowFlowDialog(
        title = stringResource(R.string.onboarding_consent_title),
        closeContentDescription = stringResource(R.string.onboarding_close),
        onDismiss = onDismiss,
    ) {
        Text(
            text = stringResource(R.string.onboarding_consent_body),
            style = MaterialTheme.typography.bodyLarge,
            color = ArrowFlowTheme.colors.textMuted,
        )
        GameButton(
            text = stringResource(R.string.onboarding_consent_accept),
            onClick = onAccept,
            modifier = Modifier.fillMaxWidth(),
        )
        GameSecondaryButton(
            text = stringResource(R.string.onboarding_consent_decline),
            onClick = onDecline,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LegalInfoDialog(
    type: String,
    onDismiss: () -> Unit,
) {
    val isPrivacy = type == "privacy"
    ArrowFlowDialog(
        title =
            stringResource(
                if (isPrivacy) R.string.onboarding_privacy_policy else R.string.onboarding_terms,
            ),
        closeContentDescription = stringResource(R.string.onboarding_close),
        onDismiss = onDismiss,
    ) {
        Text(
            text =
                stringResource(
                    if (isPrivacy) R.string.onboarding_legal_privacy_body else R.string.onboarding_legal_terms_body,
                ),
            style = MaterialTheme.typography.bodyLarge,
            color = ArrowFlowTheme.colors.textMuted,
        )
    }
}

@Composable
public fun NotificationPermissionSheet(
    onAllow: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    ArrowFlowSheet(
        title = stringResource(R.string.onboarding_notif_title),
        closeContentDescription = stringResource(R.string.onboarding_close),
        onDismiss = onNotNow,
        modifier = modifier,
    ) {
        ArrowFlowIcon(
            resId = ArrowFlowIconRes.Bell,
            contentDescription = null,
            size = 44.dp,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Text(
            text = stringResource(R.string.onboarding_notif_body),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
        )
        GameButton(
            text = stringResource(R.string.onboarding_notif_allow),
            onClick = onAllow,
            modifier = Modifier.fillMaxWidth(),
        )
        GameSecondaryButton(
            text = stringResource(R.string.onboarding_notif_not_now),
            onClick = onNotNow,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
public fun InterlockingArrowsEmblem(modifier: Modifier = Modifier) {
    val palette = ArrowFlowTheme.palette
    Canvas(modifier = modifier) {
        val tokens = palette.arrowTokens
        val blue =
            tokens.getOrNull(0)?.fill ?: androidx.compose.ui.graphics
                .Color(0xFF3C6E9F)
        val teal =
            tokens.getOrNull(1)?.fill ?: androidx.compose.ui.graphics
                .Color(0xFF62B0A8)
        val coral =
            tokens.getOrNull(2)?.fill ?: androidx.compose.ui.graphics
                .Color(0xFFFF7E67)
        val stroke = size.minDimension * 0.14f

        val p1 =
            Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.65f)
                lineTo(size.width * 0.2f, size.height * 0.25f)
                lineTo(size.width * 0.6f, size.height * 0.25f)
            }
        val p2 =
            Path().apply {
                moveTo(size.width * 0.8f, size.height * 0.35f)
                lineTo(size.width * 0.8f, size.height * 0.75f)
                lineTo(size.width * 0.4f, size.height * 0.75f)
            }
        val p3 =
            Path().apply {
                moveTo(size.width * 0.35f, size.height * 0.50f)
                lineTo(size.width * 0.70f, size.height * 0.50f)
            }
        drawPath(p1, blue, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p2, teal, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p3, coral, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(coral, radius = stroke * 0.45f, center = Offset(size.width * 0.74f, size.height * 0.50f))
    }
}
