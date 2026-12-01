package com.arrowflow.core.billing

import com.arrowflow.core.analytics.RemoteConfigProvider
import com.arrowflow.core.common.result.AppError
import com.arrowflow.core.common.result.AppResult
import com.arrowflow.core.data.local.db.InventoryEntity
import com.arrowflow.core.data.repository.InventoryDeltaRequest
import com.arrowflow.core.data.repository.ProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

public data class EconomyState(
    public val coins: Int = 0,
    public val hints: Int = InventoryEntity.DEFAULT_HINTS,
    public val undos: Int = InventoryEntity.DEFAULT_UNDOS,
    public val lives: Int = InventoryEntity.DEFAULT_LIVES,
    public val streakFreezes: Int = 0,
    public val unlockedThemes: Set<String> = setOf(Entitlements.DEFAULT_THEME_ID),
    public val selectedTheme: String = Entitlements.DEFAULT_THEME_ID,
    public val hintCoinPrice: Int = DEFAULT_HINT_COIN_PRICE,
    public val undoCoinPrice: Int = DEFAULT_UNDO_COIN_PRICE,
) {
    public companion object {
        public const val DEFAULT_HINT_COIN_PRICE: Int = 50
        public const val DEFAULT_UNDO_COIN_PRICE: Int = 30
    }
}

/**
 * Single soft-currency (`coins`) and consumables repository emitting idempotent [InventoryDeltaEntity]s.
 */
@Singleton
public class EconomyRepository
    @Inject
    constructor(
        private val progressRepository: ProgressRepository,
        private val remoteConfigProvider: RemoteConfigProvider,
    ) {
        public fun observeEconomy(): Flow<EconomyState> =
            progressRepository.observeInventory().map { entity ->
                val rc = remoteConfigProvider.config.value.sanitized()
                EconomyState(
                    coins = entity.coins,
                    hints = entity.hints,
                    undos = entity.undos,
                    lives = entity.lives,
                    streakFreezes = entity.streakFreezes,
                    unlockedThemes =
                        ProgressRepository
                            .decodeCsv(entity.unlockedThemesCsv)
                            .ifEmpty { setOf(Entitlements.DEFAULT_THEME_ID) },
                    selectedTheme = entity.selectedTheme,
                    hintCoinPrice = rc.hintCoinPrice,
                    undoCoinPrice = rc.undoCoinPrice,
                )
            }

        public suspend fun earnCoinsForLevelWin(
            levelIndex: Int,
            stars: Int,
            doubledByRewardedAd: Boolean = false,
        ): AppResult<InventoryEntity> {
            val clampedStars = stars.coerceIn(1, MAX_STARS)
            val baseCoins = BASE_COINS_PER_STAR * clampedStars
            val totalCoins = if (doubledByRewardedAd) baseCoins * 2 else baseCoins
            val suffix = if (doubledByRewardedAd) "x2" else "base"
            return progressRepository.applyInventoryDelta(
                itemType = ProgressRepository.ITEM_COINS,
                amount = totalCoins,
                reason = "level_win:$levelIndex:$suffix",
            )
        }

        public suspend fun earnDailyBonusCoins(
            dateUtc: String,
            amount: Int = DAILY_COMPLETION_COINS,
        ): AppResult<InventoryEntity> {
            require(amount > 0) { "amount must be positive" }
            return progressRepository.applyInventoryDelta(
                itemType = ProgressRepository.ITEM_COINS,
                amount = amount,
                reason = "daily_win:$dateUtc",
            )
        }

        public suspend fun buyHintWithCoins(): AppResult<InventoryEntity> {
            val price =
                remoteConfigProvider.config.value
                    .sanitized()
                    .hintCoinPrice
            val deltas =
                buildList {
                    if (price > 0) {
                        add(
                            InventoryDeltaRequest(
                                itemType = ProgressRepository.ITEM_COINS,
                                amount = -price,
                                reason = "buy_hint",
                            ),
                        )
                    }
                    add(
                        InventoryDeltaRequest(
                            itemType = ProgressRepository.ITEM_HINTS,
                            amount = 1,
                            reason = "buy_hint",
                        ),
                    )
                }
            return progressRepository.applyInventoryDeltasAtomic(deltas)
        }

        public suspend fun buyUndoWithCoins(): AppResult<InventoryEntity> {
            val price =
                remoteConfigProvider.config.value
                    .sanitized()
                    .undoCoinPrice
            val deltas =
                buildList {
                    if (price > 0) {
                        add(
                            InventoryDeltaRequest(
                                itemType = ProgressRepository.ITEM_COINS,
                                amount = -price,
                                reason = "buy_undo",
                            ),
                        )
                    }
                    add(
                        InventoryDeltaRequest(
                            itemType = ProgressRepository.ITEM_UNDOS,
                            amount = 1,
                            reason = "buy_undo",
                        ),
                    )
                }
            return progressRepository.applyInventoryDeltasAtomic(deltas)
        }

        public suspend fun buyStreakFreezeWithCoins(
            coinCost: Int = STREAK_FREEZE_COIN_PRICE,
        ): AppResult<InventoryEntity> {
            require(coinCost >= 0) { "coinCost must be >= 0" }
            val deltas =
                buildList {
                    if (coinCost > 0) {
                        add(
                            InventoryDeltaRequest(
                                itemType = ProgressRepository.ITEM_COINS,
                                amount = -coinCost,
                                reason = "buy_streak_freeze",
                            ),
                        )
                    }
                    add(
                        InventoryDeltaRequest(
                            itemType = ProgressRepository.ITEM_STREAK_FREEZES,
                            amount = 1,
                            reason = "buy_streak_freeze",
                        ),
                    )
                }
            return progressRepository.applyInventoryDeltasAtomic(deltas)
        }

        public suspend fun unlockThemeWithCoins(
            themeId: String,
            coinCost: Int,
        ): AppResult<InventoryEntity> {
            require(coinCost >= 0) { "coinCost must be >= 0" }
            val cleanTheme = themeId.trim()
            if (cleanTheme.isEmpty()) {
                return AppResult.Error(AppError.Validation(field = "themeId", message = "Blank themeId"))
            }
            val current = progressRepository.getOrCreateInventory()
            val alreadyUnlocked = cleanTheme in ProgressRepository.decodeCsv(current.unlockedThemesCsv)
            if (alreadyUnlocked) {
                return AppResult.Success(progressRepository.updateEntitlements(selectedTheme = cleanTheme))
            }
            val deltas =
                buildList {
                    if (coinCost > 0) {
                        add(
                            InventoryDeltaRequest(
                                itemType = ProgressRepository.ITEM_COINS,
                                amount = -coinCost,
                                reason = "unlock_theme:$cleanTheme",
                            ),
                        )
                    }
                    add(
                        InventoryDeltaRequest(
                            itemType = ProgressRepository.ITEM_THEME_UNLOCK,
                            amount = 1,
                            reason = "theme:$cleanTheme",
                        ),
                    )
                }
            return progressRepository.applyInventoryDeltasAtomic(deltas, selectedTheme = cleanTheme)
        }

        public suspend fun consumeHint(): AppResult<InventoryEntity> =
            progressRepository.applyInventoryDelta(
                itemType = ProgressRepository.ITEM_HINTS,
                amount = -1,
                reason = "use_hint",
            )

        public suspend fun consumeUndo(): AppResult<InventoryEntity> =
            progressRepository.applyInventoryDelta(
                itemType = ProgressRepository.ITEM_UNDOS,
                amount = -1,
                reason = "use_undo",
            )

        public suspend fun grantRewardedHint(): AppResult<InventoryEntity> =
            progressRepository.applyInventoryDelta(
                itemType = ProgressRepository.ITEM_HINTS,
                amount = 1,
                reason = "rewarded_hint",
            )

        public suspend fun grantRewardedUndo(): AppResult<InventoryEntity> =
            progressRepository.applyInventoryDelta(
                itemType = ProgressRepository.ITEM_UNDOS,
                amount = 1,
                reason = "rewarded_undo",
            )

        public suspend fun grantRewardedStreakFreeze(): AppResult<InventoryEntity> =
            progressRepository.applyInventoryDelta(
                itemType = ProgressRepository.ITEM_STREAK_FREEZES,
                amount = 1,
                reason = "rewarded_streak_freeze",
            )

        public companion object {
            private const val MAX_STARS: Int = 3
            private const val BASE_COINS_PER_STAR: Int = 10
            public const val DAILY_COMPLETION_COINS: Int = 50
            public const val STREAK_FREEZE_COIN_PRICE: Int = 100
        }
    }
