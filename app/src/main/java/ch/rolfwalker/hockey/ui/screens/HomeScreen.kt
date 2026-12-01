package ch.rolfwalker.hockey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsHockey
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.AutoRefresh
import ch.rolfwalker.hockey.core.EventType
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameDetail
import ch.rolfwalker.hockey.core.GameEvent
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.StandingsPayload
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.core.startInstant
import ch.rolfwalker.hockey.core.statusText
import ch.rolfwalker.hockey.core.timeText
import ch.rolfwalker.hockey.notify.Tracker
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Divider
import ch.rolfwalker.hockey.ui.EmptyHint
import ch.rolfwalker.hockey.ui.ErrorBanner
import ch.rolfwalker.hockey.ui.FormPips
import ch.rolfwalker.hockey.ui.GameRow
import ch.rolfwalker.hockey.ui.LiveBadge
import ch.rolfwalker.hockey.ui.LocalNav
import ch.rolfwalker.hockey.ui.Logo
import ch.rolfwalker.hockey.ui.ScoreHeader
import ch.rolfwalker.hockey.ui.ScoreText
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.SectionTitle
import ch.rolfwalker.hockey.ui.TeamLabel
import ch.rolfwalker.hockey.ui.Tok
import ch.rolfwalker.hockey.ui.UpdatedAgo
import ch.rolfwalker.hockey.ui.openGame
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import java.time.Instant

@Composable
fun HomeScreen() {
    val teamId = AppState.favoriteTeamId
    val next = rememberResource("api/games/next", ListSerializer(Game.serializer()), mapOf("team" to teamId, "limit" to "6"))
    val previous = rememberResource("api/games/previous", ListSerializer(Game.serializer()), mapOf("team" to teamId, "limit" to "5"))
    val standings = rememberResource("api/standings", StandingsPayload.serializer())

    val upcoming = next.value ?: emptyList()
    val liveGame = upcoming.firstOrNull { it.isLive }
    val nextList = upcoming.filter { it.id != liveGame?.id }
    val past = previous.value ?: emptyList()
    val rows = standings.value?.rows ?: emptyList()
    val standing = rows.firstOrNull { it.teamId == teamId }
    val form = past.mapNotNull { GameResult.code(it, teamId) }.reversed()
    val hasData = next.value != null || previous.value != null

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    suspend fun reload() = coroutineScope { listOf(async { next.load() }, async { previous.load() }, async { standings.load() }).awaitAll() }

    AutoRefresh(teamId, { if (liveGame != null) 15 else 120 }) { reload() }
    // A followed team is live: make sure the live tracking (notification + widgets) runs.
    LaunchedEffect(liveGame?.id) { if (liveGame != null) Tracker.ensureRunning(AppState.appContext) }

    Screen("Home", onRefresh = { reload() }) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Logo(AppState.favorite?.logo, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(AppState.favorite?.name ?: "Favorit", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                standing?.let { Caption("Rang ${it.rank} · ${it.points} Punkte") }
            }
        }
        if (next.errorMessage != null && !hasData) ErrorBanner(next.errorMessage!!) { scope.launch { reload() } }
        when {
            liveGame != null -> LiveHero(liveGame)
            nextList.isNotEmpty() -> NextHero(nextList.first(), teamId)
            hasData -> Card { EmptyHint("Keine kommenden Spiele") }
        }
        past.firstOrNull()?.let { LastGameCard(it) }
        if (nextList.isNotEmpty()) GamesCard("Nächste Spiele", nextList.take(5), teamId)
        if (past.size > 1) GamesCard("Letzte Spiele", past.take(5), teamId)
        if (rows.isNotEmpty()) MiniStandings(rows, teamId)
        if (form.isNotEmpty()) FormCard(past, form, teamId)
        UpdatedAgo(standings.fetchedAt ?: next.fetchedAt, next.isOffline && !next.isLoading)
    }
}


@Composable
private fun LastGameCard(g: Game) {
    val nav = LocalNav.current
    Card(onClick = { nav.openGame(g.id) }) {
        Caption("Letztes Spiel")
        Spacer(Modifier.size(10.dp))
        listOf(g.home to g.homeScore, g.away to g.awayScore).forEach { (t, s) ->
            val other = if (t == g.home) g.awayScore else g.homeScore
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { TeamLabel(t, bold = (s ?: 0) > (other ?: 0)) }
                ScoreText(s?.toString() ?: "–", 28.sp)
            }
        }
        if (g.periodScores.isNotEmpty()) Caption(g.periodScores.joinToString(" · ") { "${it.home}:${it.away}" } + Fmt.decisionSuffix(g.decision))
    }
}

@Composable
fun GamesCard(title: String, games: List<Game>, perspective: String?) {
    Column {
        SectionTitle(title)
        Spacer(Modifier.size(4.dp))
        Card(padding = 12.dp) {
            games.forEachIndexed { i, g ->
                GameRow(g, perspective)
                if (i < games.lastIndex) Divider()
            }
        }
    }
}

@Composable
private fun MiniStandings(rows: List<ch.rolfwalker.hockey.core.StandingRow>, teamId: String) {
    val nav = LocalNav.current
    val idx = rows.indexOfFirst { it.teamId == teamId }.coerceAtLeast(0)
    val lo = maxOf(0, minOf(idx - 3, rows.size - 7)); val hi = minOf(rows.size, lo + 7)
    Column {
        SectionTitle("Tabelle")
        Spacer(Modifier.size(4.dp))
        Card(padding = 12.dp, onClick = { nav.navigate("standings") }) {
            rows.subList(lo, hi).forEachIndexed { i, r ->
                val fav = r.teamId == teamId
                Row(
                    Modifier.fillMaxWidth().background(if (fav) Tok.accent.copy(alpha = 0.12f) else Color.Transparent).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${r.rank}", Modifier.width(26.dp), color = Tok.fg2, style = MaterialTheme.typography.bodyMedium)
                    Logo(r.team.logo, 24.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(r.team.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (fav) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium)
                    if (fav) Icon(Icons.Filled.Star, null, Modifier.padding(start = 4.dp).size(14.dp), tint = Tok.warn)
                    Spacer(Modifier.weight(1f))
                    Text("${r.gamesPlayed}", color = Tok.fg2, style = MaterialTheme.typography.bodyMedium)
                    Text("${r.points}", Modifier.width(38.dp), fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                }
                if (i < hi - lo - 1) Divider()
            }
        }
    }
}

@Composable
private fun FormCard(past: List<Game>, form: List<String>, teamId: String) {
    val finished = past.filter { it.status == Status.FINISHED }
    val gf = finished.sumOf { (if (it.isHome(teamId)) it.homeScore else it.awayScore) ?: 0 }
    val ga = finished.sumOf { (if (it.isHome(teamId)) it.awayScore else it.homeScore) ?: 0 }
    val pts = past.mapNotNull { GameResult.code(it, teamId) }.sumOf { GameResult.points(it) }
    Card {
        Caption("Form (letzte ${form.size})")
        Spacer(Modifier.size(10.dp))
        FormPips(form)
        Spacer(Modifier.size(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Stat("Tore", "$gf:$ga")
            Stat("Ø Punkte", Fmt.dec(pts.toDouble() / maxOf(form.size, 1)))
        }
    }
}

@Composable
fun Stat(title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Caption(title)
    }
}

@Composable
fun LiveHero(game: Game) {
    val nav = LocalNav.current
    val detail = rememberResource("api/games/${game.id}", GameDetail.serializer())
    AutoRefresh(game.id, { 15 }) { detail.load() }
    Card(onClick = { nav.openGame(game.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiveBadge(); Spacer(Modifier.width(8.dp))
            Text(game.statusText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.size(14.dp))
        ScoreHeader(game)
        if (game.periodScores.isNotEmpty()) {
            Spacer(Modifier.size(10.dp))
            Caption(game.periodScores.joinToString(" · ") { "${it.home}:${it.away}" }, Modifier.align(Alignment.CenterHorizontally))
        }
        detail.value?.events?.lastOrNull { it.type == EventType.GOAL || it.type == EventType.PENALTY }?.let { ev ->
            Spacer(Modifier.size(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (ev.type == EventType.GOAL) Icons.Filled.SportsHockey else Icons.Filled.Warning, null, tint = if (ev.type == EventType.GOAL) Tok.live else Tok.warn, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(eventLine(ev), style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
        }
    }
}

fun eventLine(e: GameEvent): String {
    val who = e.player ?: if (e.type == EventType.GOAL) "Tor" else "Strafe"
    val t = e.time?.let { " ($it)" } ?: ""
    if (e.type == EventType.GOAL && e.homeScore != null && e.awayScore != null) return "${e.homeScore}:${e.awayScore} $who$t"
    return "$who$t" + (e.detail?.let { " – $it" } ?: "")
}

@Composable
fun NextHero(game: Game, teamId: String) {
    val nav = LocalNav.current
    val opp = game.opponent(teamId)
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = Instant.now() } }
    Card(onClick = { nav.openGame(game.id) }) {
        Caption("Nächstes Spiel")
        Spacer(Modifier.size(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(opp.logo, 64.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(opp.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2)
                Caption("${if (game.isHome(teamId)) "Heim" else "Auswärts"} · ${Fmt.dateShort(game.date)}${game.timeText?.let { ", $it" } ?: ""}")
                game.arena?.let { Caption(it) }
            }
        }
        game.startInstant?.let {
            Spacer(Modifier.size(12.dp))
            Text(Fmt.countdown(it, now), color = Tok.accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}
