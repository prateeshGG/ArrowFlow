package com.arrowflow.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.arrowflow.core.designsystem.R
import com.arrowflow.core.designsystem.theme.GameTokens

/**
 * Illustrated two-color VectorDrawable icon IDs from the ArrowFlow custom icon set (UI Alignment §2).
 * Always render untinted via [ArrowFlowIcon] so flat pastel fills and #4B3437 ink outlines remain intact.
 */
public object ArrowFlowIconRes {
    @DrawableRes public val NavHome: Int = R.drawable.ic_nav_home
    @DrawableRes public val NavHomeSelected: Int = R.drawable.ic_nav_home_selected
    @DrawableRes public val NavDaily: Int = R.drawable.ic_nav_daily
    @DrawableRes public val NavDailySelected: Int = R.drawable.ic_nav_daily_selected
    @DrawableRes public val NavRanks: Int = R.drawable.ic_nav_ranks
    @DrawableRes public val NavRanksSelected: Int = R.drawable.ic_nav_ranks_selected
    @DrawableRes public val NavShop: Int = R.drawable.ic_nav_shop
    @DrawableRes public val NavShopSelected: Int = R.drawable.ic_nav_shop_selected

    @DrawableRes public val HeartFull: Int = R.drawable.ic_heart_full
    @DrawableRes public val HeartEmpty: Int = R.drawable.ic_heart_empty
    @DrawableRes public val Coin: Int = R.drawable.ic_coin
    @DrawableRes public val Flame: Int = R.drawable.ic_flame
    @DrawableRes public val StarFull: Int = R.drawable.ic_star_full
    @DrawableRes public val StarEmpty: Int = R.drawable.ic_star_empty
    @DrawableRes public val Pause: Int = R.drawable.ic_pause
    @DrawableRes public val Settings: Int = R.drawable.ic_settings
    @DrawableRes public val Hint: Int = R.drawable.ic_hint
    @DrawableRes public val Undo: Int = R.drawable.ic_undo
    @DrawableRes public val Skip: Int = R.drawable.ic_skip
    @DrawableRes public val Shield: Int = R.drawable.ic_shield
    @DrawableRes public val Crown: Int = R.drawable.ic_crown

    @DrawableRes public val PlayReward: Int = R.drawable.ic_play_reward
    @DrawableRes public val Play: Int = R.drawable.ic_play
    @DrawableRes public val Gift: Int = R.drawable.ic_gift
    @DrawableRes public val ChestClosed: Int = R.drawable.ic_chest_closed
    @DrawableRes public val ChestOpen: Int = R.drawable.ic_chest_open
    @DrawableRes public val CoinPile: Int = R.drawable.ic_coin_pile

    @DrawableRes public val CloudOff: Int = R.drawable.ic_cloud_off
    @DrawableRes public val UploadPending: Int = R.drawable.ic_upload_pending
    @DrawableRes public val Lock: Int = R.drawable.ic_lock
    @DrawableRes public val CheckCircle: Int = R.drawable.ic_check_circle
    @DrawableRes public val Warning: Int = R.drawable.ic_warning
    @DrawableRes public val Retry: Int = R.drawable.ic_retry
    @DrawableRes public val OfflineBolt: Int = R.drawable.ic_offline_bolt
    @DrawableRes public val Close: Int = R.drawable.ic_close
    @DrawableRes public val Back: Int = R.drawable.ic_back

    @DrawableRes public val Share: Int = R.drawable.ic_share
    @DrawableRes public val CopyLink: Int = R.drawable.ic_copy_link
    @DrawableRes public val Podium: Int = R.drawable.ic_podium
    @DrawableRes public val Clock: Int = R.drawable.ic_clock
    @DrawableRes public val Friends: Int = R.drawable.ic_friends
    @DrawableRes public val Avatar: Int = R.drawable.ic_avatar
    @DrawableRes public val Flag: Int = R.drawable.ic_flag

    @DrawableRes public val Missions: Int = R.drawable.ic_missions
    @DrawableRes public val Calendar: Int = R.drawable.ic_calendar
    @DrawableRes public val Medal: Int = R.drawable.ic_medal
    @DrawableRes public val Palette: Int = R.drawable.ic_palette
    @DrawableRes public val Globe: Int = R.drawable.ic_globe
    @DrawableRes public val Bell: Int = R.drawable.ic_bell
    @DrawableRes public val Sound: Int = R.drawable.ic_sound
    @DrawableRes public val Haptics: Int = R.drawable.ic_haptics
    @DrawableRes public val Music: Int = R.drawable.ic_music
    @DrawableRes public val MusicOff: Int = R.drawable.ic_music_off
    @DrawableRes public val NoAds: Int = R.drawable.ic_no_ads
    @DrawableRes public val TouchHand: Int = R.drawable.ic_touch_hand
}

/**
 * Renders an untinted illustrated ArrowFlow vector icon.
 */
@Composable
public fun ArrowFlowIcon(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = GameTokens.Sizes.iconDefault,
) {
    Image(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
    )
}
