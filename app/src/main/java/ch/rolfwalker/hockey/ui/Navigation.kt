package ch.rolfwalker.hockey.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.notify.Tracker
import ch.rolfwalker.hockey.widget.Widgets
import ch.rolfwalker.hockey.update.Updater
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import ch.rolfwalker.hockey.ui.screens.AboutScreen
import ch.rolfwalker.hockey.ui.screens.DevicesScreen
import ch.rolfwalker.hockey.ui.screens.DiscoverScreen
import ch.rolfwalker.hockey.ui.screens.GameCenterScreen
import ch.rolfwalker.hockey.ui.screens.GamesScreen
import ch.rolfwalker.hockey.ui.screens.GlossaryScreen
import ch.rolfwalker.hockey.ui.screens.HomeScreen
import ch.rolfwalker.hockey.ui.screens.KnowledgeScreen
import ch.rolfwalker.hockey.ui.screens.LeagueScreen
import ch.rolfwalker.hockey.ui.screens.MoreScreen
import ch.rolfwalker.hockey.ui.screens.NotificationsScreen
import ch.rolfwalker.hockey.ui.screens.RinkScreen
import ch.rolfwalker.hockey.ui.screens.RuleDetailScreen
import ch.rolfwalker.hockey.ui.screens.RulesScreen
import ch.rolfwalker.hockey.ui.screens.StandingsScreen
import ch.rolfwalker.hockey.ui.screens.StatsScreen
import ch.rolfwalker.hockey.ui.screens.TeamScreen
import kotlinx.coroutines.launch

val LocalNav = staticCompositionLocalOf<NavHostController> { error("no nav") }

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("home", "Home", Icons.Filled.Home),
    TabItem("games", "Spiele", Icons.Filled.CalendarMonth),
    TabItem("standings", "Tabelle", Icons.Filled.FormatListNumbered),
    TabItem("stats", "Statistik", Icons.Filled.BarChart),
    TabItem("more", "Mehr", Icons.Filled.MoreHoriz),
)

fun NavHostController.openGame(id: String, tab: String? = null) = navigate("game/$id" + (tab?.let { "?tab=$it" } ?: ""))
fun NavHostController.openTeam(id: String) = navigate("team/$id")

@Composable
fun MainTabs() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route

    LaunchedEffect(Unit) {
        AppState.teams.load()
        AppState.publishTeams()
        Tracker.onAppStart(AppState.appContext)
        Widgets.updateAll(AppState.appContext)
        Updater.check()
    }
    LaunchedEffect(AppState.deepLink) {
        AppState.deepLink?.let { (id, tab) -> nav.openGame(id, tab); AppState.deepLink = null }
    }

    CompositionLocalProvider(LocalNav provides nav) {
        Scaffold(
            containerColor = Tok.background,
            bottomBar = {
                NavigationBar(containerColor = Tok.card) {
                    tabs.forEach { t ->
                        val selected = entry?.destination?.hierarchy?.any { it.route == t.route } == true || current == t.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                // red dot on "Mehr" when an app update is available
                                if (t.route == "more" && Updater.available != null) BadgedBox(badge = { Badge(containerColor = Tok.live) }) { Icon(t.icon, null) }
                                else Icon(t.icon, null)
                            },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = Tok.accent.copy(alpha = 0.2f)),
                        )
                    }
                }
            },
        ) { inner ->
            NavHost(nav, startDestination = "home", modifier = Modifier.padding(bottom = inner.calculateBottomPadding())) {
                composable("home") { HomeScreen() }
                composable("games") { GamesScreen() }
                composable("standings") { StandingsScreen() }
                composable("stats") { StatsScreen() }
                composable("more") { MoreScreen() }
                composable(
                    "game/{id}?tab={tab}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }, navArgument("tab") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { GameCenterScreen(it.arguments?.getString("id")!!, it.arguments?.getString("tab")) }
                composable("team/{id}") { TeamScreen(it.arguments?.getString("id")!!) }
                composable("notifications") { NotificationsScreen() }
                composable("devices") { DevicesScreen() }
                composable("discover") { DiscoverScreen() }
                composable("knowledge") { KnowledgeScreen() }
                composable("rules") { RulesScreen() }
                composable("rule/{id}") { RuleDetailScreen(it.arguments?.getString("id")!!) }
                composable("glossary") { GlossaryScreen() }
                composable("league") { LeagueScreen() }
                composable("rink") { RinkScreen() }
                composable("about") { AboutScreen() }
            }
        }
    }
}

private val androidx.navigation.NavDestination.hierarchy get() = generateSequence(this) { it.parent }

/** Top bar + pull-to-refresh + scrolling page – the shape of most screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    onRefresh: (suspend () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    scroll: Boolean = true,
    maxWidth: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(760f),
    content: @Composable ColumnScope.() -> Unit,
) {
    val nav = LocalNav.current
    val canBack = nav.previousBackStackEntry != null && nav.currentDestination?.route !in tabs.map { it.route }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = Tok.background,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { if (canBack) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Tok.background),
            )
        },
    ) { inner ->
        val body = @Composable {
            if (scroll) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Page(maxWidth = maxWidth, content = content) }
            } else {
                Column(Modifier.fillMaxSize(), content = content)
            }
        }
        Box(Modifier.padding(top = inner.calculateTopPadding()).fillMaxSize()) {
            if (onRefresh != null) {
                PullToRefreshBox(isRefreshing = refreshing, onRefresh = { scope.launch { refreshing = true; onRefresh(); refreshing = false } }) { body() }
            } else body()
        }
    }
}
