package com.arrowflow.app

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.arrowflow.core.common.deeplink.DeepLinkParser
import com.arrowflow.core.common.deeplink.DeepLinkRoute
import com.arrowflow.core.data.local.settings.UserSettings
import com.arrowflow.core.data.local.settings.UserSettingsRepository
import com.arrowflow.core.data.repository.DailyChallengeRepository
import com.arrowflow.core.designsystem.component.ArrowFlowNavTab
import com.arrowflow.core.designsystem.component.BottomNavTabItem
import com.arrowflow.core.designsystem.component.GameTabBar
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeCatalog
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.arrowflow.feature.daily.DailyResultRoute
import com.arrowflow.feature.daily.DailyRoute
import com.arrowflow.feature.daily.StreakRoute
import com.arrowflow.feature.game.GameRoute
import com.arrowflow.feature.home.HomeRoute
import com.arrowflow.feature.home.LevelsRoute
import com.arrowflow.feature.home.MissionsRoute
import com.arrowflow.feature.leaderboard.LeaderboardRoute
import com.arrowflow.feature.onboarding.OnboardingRoute
import com.arrowflow.feature.settings.ProfileRoute
import com.arrowflow.feature.settings.SettingsRoute
import com.arrowflow.feature.shop.ShopRoute
import com.arrowflow.feature.shop.ShopTab
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import javax.inject.Inject
import com.arrowflow.core.data.local.settings.ColorblindMode as SettingsColorblindMode

private object AppRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val LEVELS = "levels"
    const val MISSIONS = "missions"
    const val DAILY = "daily"
    const val DAILY_RESULT = "daily_result"
    const val STREAK = "streak"
    const val LEADERBOARD = "leaderboard"
    const val SHOP = "shop?tab={tab}"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"
    const val GAME = "game/{levelIndex}?daily={daily}&dateUtc={dateUtc}&ranked={ranked}"

    fun shopRoute(tab: ShopTab = ShopTab.STORE): String = "shop?tab=${tab.name}"

    fun gameCampaignRoute(levelIndex: Int): String = "game/$levelIndex?daily=false&dateUtc=&ranked=false"

    fun gameDailyRoute(
        dateUtc: String,
        isRanked: Boolean,
    ): String = "game/0?daily=true&dateUtc=$dateUtc&ranked=$isRanked"
}

private fun navigateToHome(navController: NavHostController) {
    if (!navController.popBackStack(AppRoutes.HOME, inclusive = false)) {
        navController.navigate(AppRoutes.HOME) {
            popUpTo(navController.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}

private fun navigateToTopLevelTab(
    navController: NavHostController,
    target: String,
) {
    if (target == AppRoutes.HOME) {
        navigateToHome(navController)
        return
    }
    navController.navigate(target) {
        popUpTo(AppRoutes.HOME) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@AndroidEntryPoint
public class MainActivity : ComponentActivity() {
    @Inject
    public lateinit var userSettingsRepository: UserSettingsRepository

    @Inject
    public lateinit var dailyChallengeRepository: DailyChallengeRepository

    private val pendingDeepLink = MutableStateFlow<DeepLinkRoute?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        DeepLinkParser.parse(intent.dataString)?.let { pendingDeepLink.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialDeepLink = DeepLinkParser.parse(intent?.dataString)
        enableEdgeToEdge()
        setContent {
            val settings by userSettingsRepository.settings.collectAsStateWithLifecycle(initialValue = UserSettings())
            val liveDeepLink by pendingDeepLink.collectAsStateWithLifecycle()
            val dailyResults by dailyChallengeRepository.observeResults().collectAsStateWithLifecycle(initialValue = emptyList())
            val todayUtc by
                produceState(initialValue = "", key1 = dailyResults) {
                    value = dailyChallengeRepository.currentServerUtcDate().toString()
                }
            val dailyUnplayed =
                remember(dailyResults, todayUtc) {
                    todayUtc.isNotEmpty() && dailyResults.none { it.dateUtc == todayUtc && !it.isFreezeBridged }
                }
            val resolvedTheme = ArrowFlowThemeId.fromId(settings.themeId)
            val themeTokens = ArrowFlowThemeCatalog.tokensFor(resolvedTheme)
            val cbMode =
                if (settings.colorblindMode == SettingsColorblindMode.COLORBLIND) {
                    ColorblindMode.COLORBLIND
                } else {
                    ColorblindMode.DEFAULT
                }

            LaunchedEffect(resolvedTheme) {
                val bgArgb = themeTokens.bg.toArgb()
                val style =
                    if (themeTokens.isDark) {
                        SystemBarStyle.dark(bgArgb)
                    } else {
                        SystemBarStyle.light(bgArgb, bgArgb)
                    }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LocalizedContextWrapper(languageTag = settings.language) {
                ArrowFlowTheme(
                    themeId = settings.themeId,
                    colorblindMode = cbMode,
                    reducedMotion = settings.reducedMotion,
                    animationSpeedMultiplier = settings.animationSpeed,
                ) {
                    ArrowFlowAppRoot(
                        initialDeepLink = initialDeepLink,
                        liveDeepLink = liveDeepLink,
                        onConsumeLiveDeepLink = { pendingDeepLink.value = null },
                        showDailyBadge = dailyUnplayed,
                    )
                }
            }
        }
    }
}

private class LocalizedActivityContext(
    base: Context,
    private val localizedContext: Context,
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedContext.resources

    override fun getAssets(): AssetManager = localizedContext.assets
}

@Composable
private fun LocalizedContextWrapper(
    languageTag: String,
    content: @Composable () -> Unit,
) {
    val base = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val (localizedContext, localizedConfig) =
        remember(languageTag, base, baseConfig) {
            if (languageTag.isBlank()) {
                base to baseConfig
            } else {
                val locale = Locale.forLanguageTag(languageTag)
                val config = Configuration(baseConfig).apply { setLocale(locale) }
                val resContext = base.createConfigurationContext(config)
                LocalizedActivityContext(base = base, localizedContext = resContext) to config
            }
        }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
    ) {
        content()
    }
}

@Composable
public fun ArrowFlowAppRoot(
    modifier: Modifier = Modifier,
    initialDeepLink: DeepLinkRoute? = null,
    liveDeepLink: DeepLinkRoute? = null,
    onConsumeLiveDeepLink: () -> Unit = {},
    showDailyBadge: Boolean = false,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()
    // Set while the Arrow Pass page is open over the shop; hides the tab bar.
    var arrowPassOpen by remember { mutableStateOf(false) }
    val colors = ArrowFlowTheme.colors

    LaunchedEffect(liveDeepLink) {
        val route = liveDeepLink ?: return@LaunchedEffect
        when (route) {
            is DeepLinkRoute.DailyChallenge -> navigateToTopLevelTab(navController, AppRoutes.DAILY)
            is DeepLinkRoute.FriendInvite -> navigateToTopLevelTab(navController, AppRoutes.LEADERBOARD)
            is DeepLinkRoute.CampaignLevel -> navController.navigate(AppRoutes.gameCampaignRoute(route.levelIndex))
        }
        onConsumeLiveDeepLink()
    }

    // Canonical nav bar is visible ONLY on the 4 top-level screens: Home, Daily, Ranks, Shop (UI Alignment §1.2)
    val selectedTab =
        when {
            arrowPassOpen -> null
            currentRoute == AppRoutes.HOME -> ArrowFlowNavTab.HOME
            currentRoute == AppRoutes.DAILY -> ArrowFlowNavTab.DAILY
            currentRoute == AppRoutes.LEADERBOARD -> ArrowFlowNavTab.LEADERBOARD
            currentRoute.startsWith("shop") -> ArrowFlowNavTab.SHOP
            else -> null
        }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = colors.bg,
        contentColor = colors.textPrimary,
        bottomBar = {
            if (selectedTab != null) {
                MainBottomNavBar(
                    selectedTab = selectedTab,
                    showDailyBadge = showDailyBadge,
                    onSelectTab = { tab ->
                        if (tab == selectedTab) return@MainBottomNavBar
                        val target =
                            when (tab) {
                                ArrowFlowNavTab.HOME -> AppRoutes.HOME
                                ArrowFlowNavTab.DAILY -> AppRoutes.DAILY
                                ArrowFlowNavTab.LEADERBOARD -> AppRoutes.LEADERBOARD
                                ArrowFlowNavTab.SHOP -> AppRoutes.shopRoute(ShopTab.STORE)
                                ArrowFlowNavTab.SETTINGS -> AppRoutes.SETTINGS
                            }
                        navigateToTopLevelTab(navController, target)
                    },
                )
            }
        },
    ) { innerPadding ->
        val navHostModifier =
            if (selectedTab == null) {
                Modifier.fillMaxSize().padding(innerPadding).navigationBarsPadding()
            } else {
                Modifier.fillMaxSize().padding(innerPadding)
            }
        ArrowFlowNavGraph(
            navController = navController,
            initialDeepLink = initialDeepLink,
            onArrowPassOpenChanged = { arrowPassOpen = it },
            modifier = navHostModifier,
        )
    }
}

@Composable
private fun MainBottomNavBar(
    selectedTab: ArrowFlowNavTab,
    showDailyBadge: Boolean,
    onSelectTab: (ArrowFlowNavTab) -> Unit,
) {
    val items =
        listOf(
            BottomNavTabItem(ArrowFlowNavTab.HOME, stringResource(R.string.nav_home)),
            BottomNavTabItem(
                tab = ArrowFlowNavTab.DAILY,
                label = stringResource(R.string.nav_daily),
                showBadge = showDailyBadge,
            ),
            BottomNavTabItem(ArrowFlowNavTab.LEADERBOARD, stringResource(R.string.nav_ranks)),
            BottomNavTabItem(ArrowFlowNavTab.SHOP, stringResource(R.string.nav_shop)),
        )
    GameTabBar(
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
        items = items,
    )
}

@Composable
private fun ArrowFlowNavGraph(
    navController: NavHostController,
    initialDeepLink: DeepLinkRoute?,
    onArrowPassOpenChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = AppRoutes.ONBOARDING,
        enterTransition = { fadeIn(animationSpec = tween(200)) },
        exitTransition = { fadeOut(animationSpec = tween(160)) },
        popEnterTransition = { fadeIn(animationSpec = tween(200)) },
        popExitTransition = { fadeOut(animationSpec = tween(160)) },
        modifier = modifier,
    ) {
        addPrimaryDestinations(navController, initialDeepLink)
        addSecondaryDestinations(navController, onArrowPassOpenChanged)
        addGameDestination(navController)
    }
}

private fun NavGraphBuilder.addPrimaryDestinations(
    navController: NavHostController,
    initialDeepLink: DeepLinkRoute?,
) {
    composable(AppRoutes.ONBOARDING) {
        OnboardingRoute(
            onFinish = {
                val dest =
                    when (initialDeepLink) {
                        is DeepLinkRoute.DailyChallenge -> AppRoutes.DAILY
                        is DeepLinkRoute.FriendInvite -> AppRoutes.LEADERBOARD
                        is DeepLinkRoute.CampaignLevel -> AppRoutes.gameCampaignRoute(initialDeepLink.levelIndex)
                        null -> AppRoutes.HOME
                    }
                navController.navigate(dest) {
                    popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                }
            },
        )
    }
    composable(AppRoutes.HOME) {
        HomeRoute(
            onPlayLevel = { lvl -> navController.navigate(AppRoutes.gameCampaignRoute(lvl)) },
            onOpenDaily = { navigateToTopLevelTab(navController, AppRoutes.DAILY) },
            onOpenLeaderboard = { navigateToTopLevelTab(navController, AppRoutes.LEADERBOARD) },
            onOpenShop = { navigateToTopLevelTab(navController, AppRoutes.shopRoute(ShopTab.STORE)) },
            onOpenThemes = {
                navController.navigate(AppRoutes.shopRoute(ShopTab.THEMES)) {
                    popUpTo(AppRoutes.HOME) { saveState = true }
                    launchSingleTop = true
                }
            },
            onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
            onOpenLevels = { navController.navigate(AppRoutes.LEVELS) },
            onOpenStreak = { navController.navigate(AppRoutes.STREAK) },
            onOpenProfile = { navController.navigate(AppRoutes.PROFILE) },
            onOpenMissions = { navController.navigate(AppRoutes.MISSIONS) },
        )
    }
    composable(AppRoutes.DAILY) {
        DailyRoute(
            onPlayDaily = { dateUtc, isRanked ->
                navController.navigate(AppRoutes.gameDailyRoute(dateUtc, isRanked))
            },
            onOpenStreak = { navController.navigate(AppRoutes.STREAK) },
            onOpenResult = { navController.navigate(AppRoutes.DAILY_RESULT) },
            onOpenLeaderboard = { navigateToTopLevelTab(navController, AppRoutes.LEADERBOARD) },
        )
    }
    composable(AppRoutes.LEADERBOARD) {
        LeaderboardRoute()
    }
}

private fun NavGraphBuilder.addSecondaryDestinations(
    navController: NavHostController,
    onArrowPassOpenChanged: (Boolean) -> Unit,
) {
    composable(AppRoutes.LEVELS) {
        LevelsRoute(
            onBack = { navController.popBackStack() },
            onPlayLevel = { lvl -> navController.navigate(AppRoutes.gameCampaignRoute(lvl)) },
            onOpenShop = { navigateToTopLevelTab(navController, AppRoutes.shopRoute(ShopTab.STORE)) },
            onOpenStreak = { navController.navigate(AppRoutes.STREAK) },
            onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
        )
    }
    composable(AppRoutes.MISSIONS) {
        MissionsRoute(
            onBack = { navController.popBackStack() },
        )
    }
    composable(AppRoutes.STREAK) {
        StreakRoute(
            onBack = { navController.popBackStack() },
        )
    }
    composable(AppRoutes.DAILY_RESULT) {
        DailyResultRoute(
            onOpenLeaderboard = { navigateToTopLevelTab(navController, AppRoutes.LEADERBOARD) },
            onBackHome = { navigateToHome(navController) },
        )
    }
    composable(AppRoutes.PROFILE) {
        ProfileRoute(
            onBack = { navController.popBackStack() },
            onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
        )
    }
    composable(
        route = AppRoutes.SHOP,
        arguments =
            listOf(
                navArgument("tab") {
                    type = NavType.StringType
                    defaultValue = ShopTab.STORE.name
                },
            ),
    ) { entry ->
        val rawTab = entry.arguments?.getString("tab") ?: ShopTab.STORE.name
        val tab = runCatching { ShopTab.valueOf(rawTab) }.getOrDefault(ShopTab.STORE)
        ShopRoute(initialTab = tab, onArrowPassOpenChanged = onArrowPassOpenChanged)
    }
    composable(AppRoutes.SETTINGS) {
        SettingsRoute(
            onBack = { navController.popBackStack() },
            onLanguageChange = {},
            onDeleteAccount = {
                navController.navigate(AppRoutes.ONBOARDING) {
                    popUpTo(0) { inclusive = true }
                }
            },
        )
    }
}

private fun NavGraphBuilder.addGameDestination(navController: NavHostController) {
    composable(
        route = AppRoutes.GAME,
        arguments =
            listOf(
                navArgument("levelIndex") { type = NavType.IntType },
                navArgument("daily") {
                    type = NavType.BoolType
                    defaultValue = false
                },
                navArgument("dateUtc") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("ranked") {
                    type = NavType.BoolType
                    defaultValue = true
                },
            ),
    ) { entry ->
        val levelIndex = entry.arguments?.getInt("levelIndex") ?: 1
        val isDaily = entry.arguments?.getBoolean("daily") ?: false
        val dateUtc = entry.arguments?.getString("dateUtc")?.ifBlank { null }
        val isRanked = entry.arguments?.getBoolean("ranked") ?: true
        GameRoute(
            levelIndex = levelIndex,
            isDaily = isDaily,
            dailyDateUtc = dateUtc,
            isRankedDaily = isRanked,
            onNavigateHome = { navigateToHome(navController) },
            onNavigateToDaily = {
                navController.navigate(AppRoutes.DAILY_RESULT) {
                    popUpTo(AppRoutes.DAILY) { inclusive = false }
                }
            },
        )
    }
}
