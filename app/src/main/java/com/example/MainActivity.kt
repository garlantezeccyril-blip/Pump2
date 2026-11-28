package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.ai.IsabellePromptMode
import com.example.ui.ScannerUiState
import com.example.ui.ScannerViewModel
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.BacktestScreen
import com.example.ui.screens.CryptoDetailScreen
import com.example.ui.screens.IsabelleAiScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldImpulse
import com.example.ui.theme.IsabellePulseTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

private const val ROUTE_SCANNER = "scanner"
private const val ROUTE_DETAIL = "detail/{symbol}"
private const val ROUTE_AI = "ai"
private const val ROUTE_BACKTEST = "backtest"
private const val ROUTE_ALERTS = "alerts"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val mainTabs = listOf(
    NavTab(ROUTE_SCANNER, R.string.nav_scanner, Icons.Filled.Radar, Icons.Outlined.Radar, "nav_scanner"),
    NavTab(ROUTE_AI, R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai"),
    NavTab(ROUTE_BACKTEST, R.string.nav_backtest, Icons.Filled.Science, Icons.Outlined.Science, "nav_backtest"),
    NavTab(ROUTE_ALERTS, R.string.nav_alerts, Icons.Filled.Notifications, Icons.Outlined.Notifications, "nav_alerts")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            IsabellePulseTheme {
                IsabellePulseApp()
            }
        }
    }
}

@Composable
fun IsabellePulseApp(
    viewModel: ScannerViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val autoRefreshEnabled by viewModel.autoRefreshEnabled.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedAssetSymbol by viewModel.selectedAssetSymbol.collectAsStateWithLifecycle()
    val selectedEngine by viewModel.selectedEngine.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val backtestConfig by viewModel.backtestConfig.collectAsStateWithLifecycle()
    val backtestState by viewModel.backtestState.collectAsStateWithLifecycle()
    val alertRules by viewModel.alertRules.collectAsStateWithLifecycle()
    val detectionHistory by viewModel.detectionHistory.collectAsStateWithLifecycle()
    val backtestHistory by viewModel.backtestHistory.collectAsStateWithLifecycle()

    val showBottomBar = currentRoute != ROUTE_DETAIL

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showBottomBar && !useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldImpulse,
                                    selectedTextColor = EmeraldImpulse,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showBottomBar && useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = EmeraldImpulse,
                                    selectedTextColor = EmeraldImpulse,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_SCANNER
                    ) {
                        composable(ROUTE_SCANNER) {
                            ScannerScreen(
                                scannerState = scannerState,
                                isRefreshing = isRefreshing,
                                autoRefreshEnabled = autoRefreshEnabled,
                                searchQuery = searchQuery,
                                selectedFilter = selectedFilter,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onFilterChange = viewModel::setFilter,
                                onRefreshClick = { viewModel.refreshMarketScan() },
                                onAutoRefreshToggle = viewModel::toggleAutoRefresh,
                                onAssetClick = { asset ->
                                    viewModel.selectAsset(asset.baseAsset)
                                    navController.navigate("detail/${asset.baseAsset}")
                                },
                                filterResults = viewModel::filteredResults
                            )
                        }

                        composable(
                            route = ROUTE_DETAIL,
                            arguments = listOf(navArgument("symbol") { type = NavType.StringType })
                        ) { entry ->
                            val symbol = entry.arguments?.getString("symbol").orEmpty()
                            val asset = viewModel.getAssetBySymbol(symbol)
                            if (asset != null) {
                                CryptoDetailScreen(
                                    asset = asset,
                                    onBack = { navController.popBackStack() },
                                    onAnalyzeWithIsabelle = { clicked ->
                                        viewModel.selectAsset(clicked.baseAsset)
                                        viewModel.runIsabelleAnalysis(
                                            mode = IsabellePromptMode.ANALYZE_ASSET,
                                            focusSymbol = clicked.baseAsset
                                        )
                                        navigateTab(ROUTE_AI)
                                    },
                                    onRunBacktest = { clicked ->
                                        viewModel.selectAsset(clicked.baseAsset)
                                        viewModel.runBacktest(clicked.baseAsset)
                                        navigateTab(ROUTE_BACKTEST)
                                    }
                                )
                            } else {
                                Text(
                                    text = "Actif $symbol introuvable dans le scan actuel.",
                                    color = TextMuted,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        }

                        composable(ROUTE_AI) {
                            val focused = selectedAssetSymbol?.let { viewModel.getAssetBySymbol(it) }
                            IsabelleAiScreen(
                                selectedEngine = selectedEngine,
                                aiState = aiState,
                                focusedAsset = focused,
                                openAiConfigured = viewModel.openAiConfigured,
                                groqConfigured = viewModel.groqConfigured,
                                onSelectEngine = viewModel::setAiEngine,
                                onRunPrompt = { mode, custom ->
                                    viewModel.runIsabelleAnalysis(mode, custom)
                                }
                            )
                        }

                        composable(ROUTE_BACKTEST) {
                            val assets = (scannerState as? ScannerUiState.Ready)?.snapshot?.results.orEmpty()
                            BacktestScreen(
                                config = backtestConfig,
                                backtestState = backtestState,
                                availableAssets = assets,
                                backtestHistory = backtestHistory,
                                onUpdateConfig = viewModel::updateBacktestConfig,
                                onRunBacktest = { viewModel.runBacktest() }
                            )
                        }

                        composable(ROUTE_ALERTS) {
                            AlertsScreen(
                                rules = alertRules,
                                history = detectionHistory,
                                onAddRule = viewModel::addAlertRule,
                                onToggleRule = viewModel::toggleAlertRule,
                                onDeleteRule = viewModel::deleteAlertRule,
                                onClearHistory = viewModel::clearDetectionHistory
                            )
                        }
                    }
                }
            }
        }
    }
}
