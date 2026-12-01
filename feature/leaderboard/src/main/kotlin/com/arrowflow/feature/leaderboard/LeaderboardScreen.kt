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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrowflow.core.data.remote.LeaderboardEntryDto
import com.arrowflow.core.designsystem.component.CandyButton
import com.arrowflow.core.designsystem.component.CandyButtonVariant
import com.arrowflow.core.designsystem.component.DotGridBackground
import com.arrowflow.core.designsystem.component.GameButton
import com.arrowflow.core.designsystem.component.GameChip
import com.arrowflow.core.designsystem.component.GamePopup
import com.arrowflow.core.designsystem.component.GameRow
import com.arrowflow.core.designsystem.component.GameSecondaryButton
import com.arrowflow.core.designsystem.component.GameTextButton
import com.arrowflow.core.designsystem.component.GameToast
import com.arrowflow.core.designsystem.component.GameTopBar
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
                EmptyStateMessage(
                    message = stringResource(R.string.lb_disabled_message),
                    showRetry = false,
                    onRetry = onRetry,
                )
            state.isLoading ->
                CircularProgressIndicator(
                    color = colors.ctaPrimary,
                    modifier = Modifier.align(Alignment.Center),
                )
            state.networkError ->
                EmptyStateMessage(
                    message = stringResource(R.string.lb_offline_message),
                    showRetry = true,
                    onRetry = onRetry,
                )
            state.entries.isEmpty() ->
                EmptyStateMessage(
                    message = stringResource(R.string.lb_empty_message),
                    showRetry = true,
                    onRetry = onRetry,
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
    val colors = ArrowFlowTheme.colors
    DotGridBackground(modifier = modifier.fillMaxSize()) {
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
                actions = {
                    GameChip(
                        label = stringResource(R.string.lb_invite_friends),
                        selected = false,
                        onClick = onOpenFriends,
                    )
                },
            )
            LeaderboardFilterRow(
                boardType = state.boardType,
                scope = state.scope,
                onSelectBoardType = onSelectBoardType,
                onSelectScope = onSelectScope,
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
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            GameChip(
                label = stringResource(R.string.lb_tab_daily),
                selected = boardType == LeaderboardBoardType.DAILY,
                onClick = { onSelectBoardType(LeaderboardBoardType.DAILY) },
            )
            GameChip(
                label = stringResource(R.string.lb_tab_alltime),
                selected = boardType == LeaderboardBoardType.ALL_TIME,
                onClick = { onSelectBoardType(LeaderboardBoardType.ALL_TIME) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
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
        }
    }
}

@Composable
private fun LeaderboardListContent(
    entries: List<LeaderboardEntryDto>,
    myEntry: LeaderboardEntryDto?,
    onReportUser: (String) -> Unit,
) {
    val top3 = entries.take(3)
    val rest = entries.drop(3)
    Column(modifier = Modifier.fillMaxSize()) {
        if (top3.isNotEmpty()) {
            PodiumRow(top3 = top3)
            Spacer(modifier = Modifier.height(10.dp))
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(rest, key = { "${it.rank}_${it.userId}" }) { entry ->
                LeaderboardEntryRow(entry = entry, onReportUser = onReportUser)
            }
        }
        if (myEntry != null) {
            Spacer(modifier = Modifier.height(8.dp))
            GameRow(
                title = stringResource(R.string.lb_you_row, myEntry.rank),
                subtitle = myEntry.country,
                highlighted = true,
                trailing = {
                    Text(
                        text = myEntry.score.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = ArrowFlowTheme.colors.textPrimary,
                    )
                },
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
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
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            imageVector = Icons.Rounded.WorkspacePremium,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(height)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(tint.copy(alpha = 0.25f))
                    .border(
                        BorderStroke(1.dp, colors.boardBorder),
                        RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                    ).padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = entry.score.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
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
    GameRow(
        title = entry.displayName,
        subtitle = entry.country,
        highlighted = entry.isMe,
        leading = {
            Box(
                modifier =
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceRaised),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "#${entry.rank}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                )
            }
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = entry.score.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                if (!entry.isMe) {
                    IconButton(onClick = { onReportUser(entry.userId) }) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = stringResource(R.string.lb_report),
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun EmptyStateMessage(
    message: String,
    showRetry: Boolean,
    onRetry: () -> Unit,
) {
    val colors = ArrowFlowTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textMuted,
            textAlign = TextAlign.Center,
        )
        if (showRetry) {
            Spacer(modifier = Modifier.height(16.dp))
            CandyButton(
                text = stringResource(R.string.lb_retry),
                onClick = onRetry,
                variant = CandyButtonVariant.DANGER,
            )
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
            color = ArrowFlowTheme.colors.textPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GameSecondaryButton(
                text = stringResource(R.string.lb_copy_code),
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("friend_code", state.friendCode))
                    onCopyCode()
                },
                leadingIcon = Icons.Rounded.ContentCopy,
                modifier = Modifier.weight(1f),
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
                leadingIcon = Icons.Rounded.Share,
                modifier = Modifier.weight(1f),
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
            leadingIcon = Icons.Rounded.PersonAdd,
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
