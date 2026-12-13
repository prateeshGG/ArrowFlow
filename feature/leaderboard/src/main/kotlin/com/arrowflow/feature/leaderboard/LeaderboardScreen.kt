package com.arrowflow.feature.leaderboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.data.remote.LeaderboardEntryDto
import com.arrowflow.core.designsystem.component.ArrowFlowIcon
import com.arrowflow.core.designsystem.component.ArrowFlowIconRes
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GameEmptyState
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameRow
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.GameTopBar
import com.arrowflow.core.designsystem.component.PaperBackground
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.GameTokens

@Composable
public fun LeaderboardRoute(
    modifier: Modifier = Modifier,
    viewModel: LeaderboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LeaderboardScreen(
        state = state,
        onSelectBoardType = viewModel::selectBoardType,
        onSelectScope = viewModel::selectScope,
        onRetry = viewModel::loadBoard,
        onOpenFriends = { viewModel.openFriendsDialog(true) },
        onDismissFriends = { viewModel.openFriendsDialog(false) },
        onAddFriend = viewModel::addFriendByCode,
        onRemoveFriend = viewModel::removeFriend,
        onReportUser = viewModel::reportUser,
        onShareInvite = viewModel::onInviteShared,
        onCopyCode = viewModel::onCodeCopied,
        modifier = modifier,
    )
}

@Composable
private fun LeaderboardBodyContent(
    state: LeaderboardUiState,
    onRetry: () -> Unit,
    onReportUser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    Box(modifier = modifier) {
        when {
            state.killSwitchActive ->
                GameEmptyState(
                    message = stringResource(R.string.lb_disabled_message),
                    iconRes = ArrowFlowIconRes.CloudOff,
                    modifier = Modifier.align(Alignment.Center),
                )
            state.isLoading ->
                CircularProgressIndicator(
                    color = colors.primaryButtonFill,
                    modifier = Modifier.align(Alignment.Center),
                )
            state.networkError ->
                GameEmptyState(
                    message = stringResource(R.string.lb_offline_message),
                    iconRes = ArrowFlowIconRes.CloudOff,
                    actionLabel = stringResource(R.string.lb_retry),
                    onActionClick = onRetry,
                    modifier = Modifier.align(Alignment.Center),
                )
            state.entries.isEmpty() ->
                GameEmptyState(
                    message = stringResource(R.string.lb_empty_message),
                    iconRes = ArrowFlowIconRes.Podium,
                    actionLabel = stringResource(R.string.lb_retry),
                    onActionClick = onRetry,
                    modifier = Modifier.align(Alignment.Center),
                )
            else ->
                LeaderboardListContent(
                    entries = state.entries,
                    myEntry = state.myEntry,
                    onReportUser = onReportUser,
                )
        }
    }
}

@Composable
private fun LeaderboardToast(
    toastKey: String,
    modifier: Modifier = Modifier,
) {
    val msg =
        when (toastKey) {
            "friend_added" -> stringResource(R.string.lb_friend_added)
            "report_sent" -> stringResource(R.string.lb_report_sent)
            "code_copied" -> stringResource(R.string.lb_code_copied)
            else -> stringResource(R.string.lb_action_failed)
        }
    GameToast(message = msg, modifier = modifier)
}

@Composable
public fun LeaderboardScreen(
    state: LeaderboardUiState,
    onSelectBoardType: (LeaderboardBoardType) -> Unit,
    onSelectScope: (LeaderboardScope) -> Unit,
    onRetry: () -> Unit,
    onOpenFriends: () -> Unit,
    onDismissFriends: () -> Unit,
    onAddFriend: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onReportUser: (String) -> Unit,
    onShareInvite: () -> Unit,
    onCopyCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PaperBackground(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .widthIn(max = GameTokens.Sizes.contentMaxWidth)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = GameTokens.Spacing.dp16),
        ) {
            GameTopBar(
                title = stringResource(R.string.lb_title),
            )
            LeaderboardFilterRow(
                boardType = state.boardType,
                scope = state.scope,
                onSelectBoardType = onSelectBoardType,
                onSelectScope = onSelectScope,
                onOpenFriends = onOpenFriends,
            )

            LeaderboardBodyContent(
                state = state,
                onRetry = onRetry,
                onReportUser = onReportUser,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }

        state.toastKey?.let { key ->
            LeaderboardToast(
                toastKey = key,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            )
        }
    }

    if (state.showFriendsDialog) {
        FriendsDialog(
            state = state,
            onDismiss = onDismissFriends,
            onAddFriend = onAddFriend,
            onRemoveFriend = onRemoveFriend,
            onShareInvite = onShareInvite,
            onCopyCode = onCopyCode,
        )
    }
}

@Composable
private fun LeaderboardFilterRow(
    boardType: LeaderboardBoardType,
    scope: LeaderboardScope,
    onSelectBoardType: (LeaderboardBoardType) -> Unit,
    onSelectScope: (LeaderboardScope) -> Unit,
    onOpenFriends: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        PeriodSegments(
            selected = boardType,
            onSelect = onSelectBoardType,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameChip(
                label = stringResource(R.string.lb_scope_global),
                selected = scope == LeaderboardScope.GLOBAL,
                onClick = { onSelectScope(LeaderboardScope.GLOBAL) },
            )
            GameChip(
                label = stringResource(R.string.lb_scope_country),
                selected = scope == LeaderboardScope.COUNTRY,
                onClick = { onSelectScope(LeaderboardScope.COUNTRY) },
            )
            GameChip(
                label = stringResource(R.string.lb_scope_friends),
                selected = scope == LeaderboardScope.FRIENDS,
                onClick = { onSelectScope(LeaderboardScope.FRIENDS) },
            )
            GameChip(
                label = stringResource(R.string.lb_invite_friends),
                selected = false,
                onClick = onOpenFriends,
            )
        }
    }
}

/** Wide segmented control for the board period; the selected segment is a coral pill (see leaderboard reference). */
@Composable
private fun PeriodSegments(
    selected: LeaderboardBoardType,
    onSelect: (LeaderboardBoardType) -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.pill)
    val options =
        listOf(
            LeaderboardBoardType.DAILY to stringResource(R.string.lb_tab_daily),
            LeaderboardBoardType.ALL_TIME to stringResource(R.string.lb_tab_alltime),
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface, shape)
                .border(BorderStroke(2.dp, colors.boardBorder), shape)
                .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (type, label) ->
            val isSelected = type == selected
            val segmentBg by androidx.compose.animation.animateColorAsState(
                targetValue = if (isSelected) colors.dangerCoral else Color.Transparent,
                animationSpec = androidx.compose.animation.core.tween(200),
                label = "segmentBg",
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(shape)
                        .background(segmentBg, shape)
                        .clickable(role = androidx.compose.ui.semantics.Role.Tab) { onSelect(type) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isSelected) colors.onPrimaryButton else colors.navInk,
                )
            }
        }
    }
}

@Composable
private fun LeaderboardListContent(
    entries: List<LeaderboardEntryDto>,
    myEntry: LeaderboardEntryDto?,
    onReportUser: (String) -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val top3 = entries.take(3)
    val rest = entries.drop(3)
    val panelShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(modifier = Modifier.fillMaxSize()) {
        if (top3.isNotEmpty()) {
            PodiumRow(top3 = top3)
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(panelShape)
                    .background(colors.boardBorder.copy(alpha = 0.45f), panelShape),
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(rest, key = { "${it.rank}_${it.userId}" }) { entry ->
                    LeaderboardEntryRow(entry = entry, onReportUser = onReportUser)
                }
            }
            if (myEntry != null) {
                MyRankRow(
                    entry = myEntry,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Pinned teal "You" pill that stays visible while the list scrolls. */
@Composable
private fun MyRankRow(
    entry: LeaderboardEntryDto,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.pill)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(shape)
                .background(colors.primaryButtonFill, shape)
                .border(BorderStroke(2.dp, colors.primaryButtonLip), shape)
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AvatarDot(size = 34.dp)
        Text(
            text = stringResource(R.string.lb_you_row, entry.rank),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.onPrimaryButton,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = entry.score.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.onPrimaryButton,
        )
    }
}

@Composable
private fun AvatarDot(size: Dp) {
    val colors = ArrowFlowTheme.colors
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(colors.surfaceRaised, CircleShape)
                .border(BorderStroke(1.5.dp, colors.boardBorder), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        ArrowFlowIcon(resId = ArrowFlowIconRes.Avatar, contentDescription = null, size = size * 0.78f)
    }
}

@Composable
private fun PodiumRow(top3: List<LeaderboardEntryDto>) {
    val first = top3.getOrNull(0)
    val second = top3.getOrNull(1)
    val third = top3.getOrNull(2)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (second != null) {
            PodiumSlot(entry = second, height = 84.dp, modifier = Modifier.weight(1f))
        }
        if (first != null) {
            PodiumSlot(entry = first, height = 104.dp, modifier = Modifier.weight(1f))
        }
        if (third != null) {
            PodiumSlot(entry = third, height = 74.dp, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PodiumSlot(
    entry: LeaderboardEntryDto,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = ArrowFlowTheme.colors
    val tint =
        when (entry.rank) {
            1 -> colors.star
            2 -> colors.ctaInfo
            else -> colors.ctaReward
        }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ArrowFlowIcon(
            resId = if (entry.rank == 1) ArrowFlowIconRes.Crown else ArrowFlowIconRes.Medal,
            contentDescription = null,
            size = 24.dp,
        )
        Box(
            modifier =
                Modifier
                    .size(if (entry.rank == 1) 46.dp else 38.dp)
                    .clip(CircleShape)
                    .background(colors.surface, CircleShape)
                    .border(BorderStroke(2.dp, tint), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            ArrowFlowIcon(
                resId = ArrowFlowIconRes.Avatar,
                contentDescription = null,
                size = if (entry.rank == 1) 34.dp else 28.dp,
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(height),
            contentAlignment = Alignment.Center,
        ) {
            // Cylinder pedestal: body, then a lighter elliptical top for the reference's drum look.
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val topH = 22.dp.toPx()
                val stroke = 1.5.dp.toPx()
                val outline = colors.boardBorder
                val bodyTop = topH / 2f
                drawRoundRect(
                    color = tint.copy(alpha = 0.32f),
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, bodyTop),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - bodyTop),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                )
                drawRoundRect(
                    color = outline,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, bodyTop),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - bodyTop),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                )
                drawOval(
                    color = tint.copy(alpha = 0.55f),
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, 0f),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, topH),
                )
                drawOval(
                    color = outline,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, 0f),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, topH),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 20.dp),
            ) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.navInk,
                    maxLines = 1,
                )
                Text(
                    text = entry.score.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.navInk,
                )
            }
        }
    }
}

@Composable
private fun LeaderboardEntryRow(
    entry: LeaderboardEntryDto,
    onReportUser: (String) -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    val shape = RoundedCornerShape(GameTokens.Radius.pill)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(shape)
                .background(if (entry.isMe) colors.primaryButtonFill.copy(alpha = 0.18f) else colors.surface, shape)
                .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "#${entry.rank}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.navInk,
            modifier = Modifier.width(40.dp),
        )
        AvatarDot(size = 32.dp)
        Text(
            text = "${entry.displayName} ${entry.country}",
            style = MaterialTheme.typography.titleMedium,
            color = colors.navInk,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = entry.score.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.navInk,
        )
        if (!entry.isMe) {
            IconButton(onClick = { onReportUser(entry.userId) }, modifier = Modifier.size(36.dp)) {
                ArrowFlowIcon(
                    resId = ArrowFlowIconRes.Flag,
                    contentDescription = stringResource(R.string.lb_report),
                    size = 18.dp,
                )
            }
        } else {
            Spacer(modifier = Modifier.width(36.dp))
        }
    }
}

@Composable
private fun FriendsDialog(
    state: LeaderboardUiState,
    onDismiss: () -> Unit,
    onAddFriend: (String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onShareInvite: () -> Unit,
    onCopyCode: () -> Unit,
) {
    val context = LocalContext.current
    var codeInput by remember { mutableStateOf("") }
    val shareText = stringResource(R.string.lb_invite_share_text, state.friendCode, state.inviteUrl)
    GamePopup(
        title = stringResource(R.string.lb_friends_title),
        closeContentDescription = stringResource(R.string.lb_close),
        onDismiss = onDismiss,
    ) {
        Text(
            text = stringResource(R.string.lb_your_code, state.friendCode.ifEmpty { "----" }),
            style = MaterialTheme.typography.titleMedium,
            color = ArrowFlowTheme.colors.navInk,
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GameSecondaryButton(
                text = stringResource(R.string.lb_copy_code),
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("friend_code", state.friendCode))
                    onCopyCode()
                },
                leadingIconRes = ArrowFlowIconRes.CopyLink,
                modifier = Modifier.fillMaxWidth(),
            )
            GameButton(
                text = stringResource(R.string.lb_share_invite),
                onClick = {
                    val intent =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                    runCatching { context.startActivity(Intent.createChooser(intent, shareText)) }
                    onShareInvite()
                },
                leadingIconRes = ArrowFlowIconRes.Share,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        OutlinedTextField(
            value = codeInput,
            onValueChange = { codeInput = it },
            label = { Text(stringResource(R.string.lb_enter_friend_code)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        GameButton(
            text = stringResource(R.string.lb_add_friend),
            onClick = {
                onAddFriend(codeInput)
                codeInput = ""
            },
            leadingIconRes = ArrowFlowIconRes.Friends,
            modifier = Modifier.fillMaxWidth(),
        )
        state.friends.take(4).forEach { friend ->
            GameRow(
                title = friend.displayName,
                subtitle = "${friend.todayScore ?: 0} pts",
                trailing = {
                    GameTextButton(
                        text = stringResource(R.string.lb_remove),
                        onClick = { onRemoveFriend(friend.userId) },
                        color = ArrowFlowTheme.colors.danger,
                    )
                },
            )
        }
    }
}
