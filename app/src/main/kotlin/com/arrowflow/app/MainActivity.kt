package com.arrowflow.app

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.arrowflow.core.designsystem.component.ArrowFlowNavTab
import com.arrowflow.core.designsystem.component.BottomNavTabItem
import com.arrowflow.core.designsystem.component.GameTabBar
import com.arrowflow.core.designsystem.theme.ArrowFlowTheme
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeCatalog
import com.arrowflow.core.designsystem.theme.ArrowFlowThemeId
import com.arrowflow.core.designsystem.theme.ColorblindMode
import com.arrowflow.feature.daily.DailyRoute
import com.arrowflow.feature.game.GameRoute
import com.arrowflow.feature.home.HomeRoute
import com.arrowflow.feature.leaderboard.LeaderboardRoute
import com.arrowflow.feature.onboarding.OnboardingRoute
import com.arrowflow.feature.settings.SettingsRoute
import com.arrowflow.feature.shop.ShopRoute
import com.arrowflow.feature.shop.ShopTab
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject
import com.arrowflow.core.data.local.settings.ColorblindMode as SettingsColorblindMode

private object AppRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val DAILY = "daily"
    const val LEADERBOARD = "leaderboard"
    const val SHOP = "shop?tab={tab}"
    const val SETTINGS = "settings"
    const val GAME = "game/{levelIndex}?daily={daily}&dateUtc={dateUtc}&ranked={ranked}"

    fun shopRoute(tab: ShopTab = ShopTab.STORE): String = "shop?tab=${tab.name}"

    fun gameCampaignRoute(levelIndex: Int): String = "game/$levelIndex?daily=false&dateUtc=&ranked=false"

    fun gameDailyRoute(
        dateUtc: String,
        isRanked: Boolean,
    ): String = "game/0?daily=true&dateUtc=$dateUtc&ranked=$isRanked"
}

@AndroidEntryPoint
public class MainActivity : ComponentActivity() {
    @Inject
    public lateinit var userSettingsRepository: UserSettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialDeepLink = DeepLinkParser.parse(intent?.dataString)
        enableEdgeToEdge()
        setContent {
            val settings by userSettingsRepository.settings.collectAsStateWithLifecycle(initialValue = UserSettings())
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
                    ArrowFlowAppRoot(initialDeepLink = initialDeepLink)
                }
            }
        }
    }
}

@Composable
private fun LocalizedContextWrapper(
    languageTag: String,
    content: @Composable () -> Unit,
) {
    val base = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val localized =
        remember(languageTag, base, baseConfig) {
            if (languageTag.isBlank()) {
                base
            } else {
                val locale = Locale.forLanguageTag(languageTag)
                val config = Configuration(baseConfig).apply { setLocale(locale) }
                base.createConfigurationContext(config)
            }
        }
    CompositionLocalProvider(LocalContext provides localized) {
        content()
    }
}

@Composable
public fun ArrowFlowAppRoot(
    modifier: Modifier = Modifier,
    initialDeepLink: DeepLinkRoute? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()
    val colors = ArrowFlowTheme.colors

    val selectedTab =
        when {
            currentRoute.startsWith("home") -> ArrowFlowNavTab.HOME
            currentRoute.startsWith("daily") -> ArrowFlowNavTab.DAILY
            currentRoute.startsWith("leaderboard") -> ArrowFlowNavTab.LEADERBOARD
            currentRoute.startsWith("shop") -> ArrowFlowNavTab.SHOP
            else -> null
        }

    Scaffold(
        modifier = modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        containerColor = colors.bg,
        contentColor = colors.textPrimary,
        bottomBar = {
            if (selectedTab != null) {
                MainBottomNavBar(
                    selectedTab = selectedTab,
                    onSelectTab = { tab ->
                        val target =
                            when (tab) {
                                ArrowFlowNavTab.HOME -> AppRoutes.HOME
                                ArrowFlowNavTab.DAILY -> AppRoutes.DAILY
                                ArrowFlowNavTab.LEADERBOARD -> AppRoutes.LEADERBOARD
                                ArrowFlowNavTab.SHOP -> AppRoutes.shopRoute(ShopTab.STORE)
                                ArrowFlowNavTab.SETTINGS -> AppRoutes.SETTINGS
                            }
                        navController.navigate(target) {
                            popUpTo(AppRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        ArrowFlowNavGraph(
            navController = navController,
            initialDeepLink = initialDeepLink,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
    }
}

@Composable
private fun MainBottomNavBar(
    selectedTab: ArrowFlowNavTab,
    onSelectTab: (ArrowFlowNavTab) -> Unit,
) {
    val items =
        listOf(
            BottomNavTabItem(ArrowFlowNavTab.HOME, stringResource(R.string.nav_home)),
            BottomNavTabItem(ArrowFlowNavTab.DAILY, stringResource(R.string.nav_daily)),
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
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = AppRoutes.ONBOARDING,
        modifier = modifier,
    ) {
        addPrimaryDestinations(navController, initialDeepLink)
        addSecondaryDestinations(navController)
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
            onOpenDaily = { navController.navigate(AppRoutes.DAILY) },
            onOpenLeaderboard = { navController.navigate(AppRoutes.LEADERBOARD) },
            onOpenShop = { navController.navigate(AppRoutes.shopRoute(ShopTab.STORE)) },
            onOpenThemes = { navController.navigate(AppRoutes.shopRoute(ShopTab.THEMES)) },
            onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
        )
    }
    composable(AppRoutes.DAILY) {
        DailyRoute(
            onPlayDaily = { dateUtc, isRanked ->
                navController.navigate(AppRoutes.gameDailyRoute(dateUtc, isRanked))
            },
        )
    }
    composable(AppRoutes.LEADERBOARD) {
        LeaderboardRoute()
    }
}

private fun NavGraphBuilder.addSecondaryDestinations(navController: NavHostController) {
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
        ShopRoute(initialTab = tab)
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
            onNavigateHome = {
                navController.navigate(AppRoutes.HOME) {
                    popUpTo(AppRoutes.HOME) { inclusive = true }
                }
            },
            onNavigateToDaily = {
                navController.navigate(AppRoutes.DAILY) {
                    popUpTo(AppRoutes.HOME)
                }
            },
        )
    }
}
