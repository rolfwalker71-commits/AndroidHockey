package ch.rolfwalker.hockey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.AutoRefresh
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Chip
import ch.rolfwalker.hockey.ui.ChipRow
import ch.rolfwalker.hockey.ui.Divider
import ch.rolfwalker.hockey.ui.EmptyHint
import ch.rolfwalker.hockey.ui.ErrorBanner
import ch.rolfwalker.hockey.ui.GameRow
import ch.rolfwalker.hockey.ui.Logo
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.Segmented
import ch.rolfwalker.hockey.ui.Tok
import ch.rolfwalker.hockey.ui.UpdatedAgo
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

private enum class Scope { FAVORITE, ALL, HOME, AWAY }
private enum class When(val label: String) { ALL("Alle"), UPCOMING("Kommende"), PAST("Vergangene") }

@Composable
fun GamesScreen() {
    var scope by rememberSaveable { mutableStateOf(Scope.FAVORITE) }
    var whenSel by rememberSaveable { mutableStateOf(When.ALL) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.now(Fmt.zurich)) }
    var teamFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var dayFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }

    val effectiveTeam = teamFilter ?: if (scope == Scope.ALL) null else AppState.favoriteTeamId
    val query = buildMap {
        effectiveTeam?.let { put("team", it) }
        if (teamFilter == null && scope == Scope.HOME) put("venue", "home")
        if (teamFilter == null && scope == Scope.AWAY) put("venue", "away")
        when (whenSel) { When.UPCOMING -> put("when", "upcoming"); When.PAST -> put("when", "past"); else -> {} }
    }
    val games = rememberResource("api/games", ListSerializer(Game.serializer()), query)
    AutoRefresh(query, { if (games.value.orEmpty().any { it.isLive }) 15 else 120 }) { games.load() }

    val list = games.value.orEmpty().let { g -> dayFilter?.let { d -> g.filter { it.date == d } } ?: g }
    val groups = list.groupBy { it.date }.toSortedMap(if (whenSel == When.PAST) reverseOrder() else naturalOrder()).toList()
    val today = Fmt.todayZurich()

    Screen(
        "Spiele", scroll = false, onRefresh = { games.load() },
        actions = {
            IconButton(onClick = { calendar = !calendar }) {
                Icon(if (calendar) Icons.AutoMirrored.Filled.List else Icons.Filled.CalendarMonth, if (calendar) "Liste" else "Kalender")
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.FilterList, "Team") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Alle Teams") }, { teamFilter = null; scope = Scope.ALL; menu = false })
                    HorizontalDivider()
                    AppState.teams.value.orEmpty().forEach { t -> DropdownMenuItem({ Text(t.name) }, { teamFilter = t.id; dayFilter = null; menu = false }) }
                }
            }
        },
    ) {
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipRow {
                Chip("Favorit", scope == Scope.FAVORITE && teamFilter == null) { scope = Scope.FAVORITE; teamFilter = null; dayFilter = null }
                Chip("Alle Teams", scope == Scope.ALL && teamFilter == null) { scope = Scope.ALL; teamFilter = null; dayFilter = null }
                Chip("Heim", scope == Scope.HOME && teamFilter == null) { scope = Scope.HOME; teamFilter = null }
                Chip("Auswärts", scope == Scope.AWAY && teamFilter == null) { scope = Scope.AWAY; teamFilter = null }
                teamFilter?.let { t -> AppState.team(t)?.let { Chip(it.abbreviation + "  ✕", true) { teamFilter = null } } }
            }
            Segmented(When.entries.map { it to it.label }, whenSel, { whenSel = it }, Modifier.padding(horizontal = 16.dp))
            dayFilter?.let { d ->
                TextButton(onClick = { dayFilter = null }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Filled.Close, null, Modifier.size(16.dp)); Text(" ${Fmt.dateLong(d)} – Filter entfernen")
                }
            }
        }
        if (calendar) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CalendarCard(games.value.orEmpty(), effectiveTeam, month, { month = it }) { day -> dayFilter = day; calendar = false }
            }
        } else {
            val state = rememberLazyListState()
            // Jump to today (or the next game day) once the list is there.
            LaunchedEffect(groups.firstOrNull()?.first, groups.size, whenSel) {
                if (whenSel != When.PAST && dayFilter == null) {
                    val idx = groups.indexOfFirst { it.first >= today }
                    if (idx > 0) state.scrollToItem(idx)
                }
            }
            LazyColumn(state = state, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (groups.isEmpty() && games.value != null) item { EmptyHint("Keine Spiele gefunden") }
                if (games.errorMessage != null && games.value == null) item { ErrorBanner(games.errorMessage!!) { AppState.scope.launch { games.load() } } }
                items(groups, key = { it.first }) { (day, gs) ->
                    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                        Text(
                            if (day == today) "Heute" else Fmt.dateLong(day),
                            Modifier.padding(top = 14.dp, bottom = 6.dp),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                            color = if (day == today) Tok.accent else Tok.fg2,
                        )
                        Card(padding = 12.dp) {
                            gs.forEachIndexed { i, g -> GameRow(g, effectiveTeam); if (i < gs.lastIndex) Divider() }
                        }
                    }
                }
                if (games.isOffline) item { UpdatedAgo(null, offline = true) }
            }
        }
    }
}

@Composable
private fun CalendarCard(games: List<Game>, teamId: String?, month: YearMonth, setMonth: (YearMonth) -> Unit, pickDay: (String) -> Unit) {
    val byDay = games.groupBy { it.date }
    val first = month.atDay(1)
    val lead = (first.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val days: List<LocalDate?> = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val today = Fmt.todayZurich()
    Card(Modifier.widthIn(max = 760.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { setMonth(month.minusMonths(1)) }) { Icon(Icons.Filled.ChevronLeft, "Vorheriger Monat") }
            Text(Fmt.monthTitle(first), Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { setMonth(month.plusMonths(1)) }) { Icon(Icons.Filled.ChevronRight, "Nächster Monat") }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach { Caption(it, Modifier.weight(1f).padding(vertical = 4.dp), Tok.fg2) }
        }
        days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).heightIn(min = 58.dp)) {
                        if (d != null) {
                            val key = d.toString()
                            val gs = byDay[key].orEmpty()
                            val isToday = key == today
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (isToday) Tok.accent.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable(enabled = gs.isNotEmpty()) { pickDay(key) }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("${d.dayOfMonth}", fontSize = 12.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal, color = if (isToday) Tok.accent else Color.Unspecified)
                                val g = gs.firstOrNull()
                                if (teamId != null && g != null) {
                                    Logo(g.opponent(teamId).logo, 20.dp)
                                    val txt = if (g.status == Status.FINISHED && g.homeScore != null && g.awayScore != null) {
                                        if (g.isHome(teamId)) "${g.homeScore}:${g.awayScore}" else "${g.awayScore}:${g.homeScore}"
                                    } else if (g.isHome(teamId)) "H" else "A"
                                    Text(txt, fontSize = 9.sp, color = Tok.fg2)
                                } else if (gs.isNotEmpty()) {
                                    Text("${gs.size}", Modifier.clip(CircleShape).background(Tok.accent.copy(alpha = 0.2f)).padding(horizontal = 6.dp), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
