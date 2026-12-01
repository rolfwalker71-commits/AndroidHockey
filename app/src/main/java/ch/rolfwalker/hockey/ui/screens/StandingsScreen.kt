package ch.rolfwalker.hockey.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.AutoRefresh
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.StandingRow
import ch.rolfwalker.hockey.core.StandingsPayload
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Divider
import ch.rolfwalker.hockey.ui.ErrorBanner
import ch.rolfwalker.hockey.ui.FormPips
import ch.rolfwalker.hockey.ui.LocalNav
import ch.rolfwalker.hockey.ui.Logo
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.Tok
import ch.rolfwalker.hockey.ui.UpdatedAgo
import ch.rolfwalker.hockey.ui.openTeam
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

@Composable
fun StandingsScreen() {
    val fav = AppState.favoriteTeamId
    val standings = rememberResource("api/standings", StandingsPayload.serializer())
    val history = rememberResource("api/games", ListSerializer(Game.serializer()), mapOf("team" to fav, "when" to "past"))
    AutoRefresh(fav, { 120 }) { standings.load(); history.load() }
    val rows = standings.value?.rows.orEmpty()
    val wide = LocalConfiguration.current.screenWidthDp >= 700

    Screen("Tabelle", onRefresh = { standings.load() }, maxWidth = 900.dp) {
        if (rows.isEmpty() && standings.errorMessage != null) ErrorBanner(standings.errorMessage!!) { AppState.scope.launch { standings.load() } }
        if (rows.isNotEmpty()) { if (wide) FullTable(rows, fav) else CompactTable(rows, fav) }
        Column {
            Caption("Linien: bis Rang 6 Playoffs · 7–10 Play-In · ab Rang 13 Playouts")
            Caption("Sp = Spiele, S = Siege, SnV/SnP = Siege n.V./n.P., TD = Tordifferenz")
        }
        val pts = pointsSeries(history.value.orEmpty(), fav)
        if (pts.size > 1) PointsChart(pts, Tok.team(AppState.favorite?.color))
        UpdatedAgo(standings.fetchedAt, standings.isOffline && !standings.isLoading)
    }
}

@Composable
private fun RowSeparator(r: StandingRow, last: Boolean) {
    if (r.zoneBreakAfter) Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(Tok.fg2.copy(alpha = 0.6f)))
    else if (!last) Divider()
}

@Composable
private fun CompactTable(rows: List<StandingRow>, fav: String) {
    val nav = LocalNav.current
    Card(padding = 12.dp) {
        rows.forEachIndexed { i, r ->
            val isFav = r.teamId == fav
            Row(
                Modifier.fillMaxWidth().background(if (isFav) Tok.accent.copy(alpha = 0.12f) else Color.Transparent).clickable { nav.openTeam(r.teamId) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${r.rank}", Modifier.width(24.dp), color = Tok.fg2, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Logo(r.team.logo, 26.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.team.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (isFav) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium)
                        if (isFav) Icon(Icons.Filled.Star, null, Modifier.padding(start = 4.dp).size(12.dp), tint = Tok.warn)
                    }
                    Spacer(Modifier.height(3.dp))
                    FormPips(r.streak.takeLast(5))
                }
                Text("${r.gamesPlayed}", Modifier.width(28.dp), color = Tok.fg2, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                Text(if (r.goalDifference > 0) "+${r.goalDifference}" else "${r.goalDifference}", Modifier.width(38.dp), color = Tok.fg2, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                Text("${r.points}", Modifier.width(36.dp), fontWeight = FontWeight.Bold, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
            }
            RowSeparator(r, i == rows.lastIndex)
        }
    }
}

@Composable
private fun FullTable(rows: List<StandingRow>, fav: String) {
    val nav = LocalNav.current
    val headers = listOf("Sp", "S", "SnV", "SnP", "NnP", "NnV", "N", "Tore", "TD", "Ø P", "Pkt")
    val w: Dp = 44.dp
    Card(padding = 12.dp) {
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row(Modifier.padding(vertical = 8.dp)) {
                Text("#", Modifier.width(30.dp), color = Tok.fg2, style = MaterialTheme.typography.labelMedium)
                Text("Team", Modifier.width(230.dp), color = Tok.fg2, style = MaterialTheme.typography.labelMedium)
                headers.forEach { Text(it, Modifier.width(if (it == "Tore") 64.dp else w), color = Tok.fg2, textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium) }
                Text("Form", Modifier.width(120.dp).padding(start = 12.dp), color = Tok.fg2, style = MaterialTheme.typography.labelMedium)
            }
            rows.forEachIndexed { i, r ->
                val isFav = r.teamId == fav
                Row(Modifier.background(if (isFav) Tok.accent.copy(alpha = 0.12f) else Color.Transparent).clickable { nav.openTeam(r.teamId) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${r.rank}", Modifier.width(30.dp), color = Tok.fg2)
                    Row(Modifier.width(230.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo(r.team.logo, 24.dp); Spacer(Modifier.width(8.dp))
                        Text(r.team.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (isFav) FontWeight.Bold else FontWeight.Normal)
                    }
                    listOf("${r.gamesPlayed}", "${r.wins}", "${r.overtimeWins}", "${r.shootoutWins}", "${r.shootoutLosses}", "${r.overtimeLosses}", "${r.losses}", "${r.goalsFor}:${r.goalsAgainst}", "${r.goalDifference}", r.pointsPerGame?.let { Fmt.dec(it, 2) } ?: "–", "${r.points}")
                        .forEachIndexed { k, v -> Text(v, Modifier.width(if (k == 7) 64.dp else w), textAlign = TextAlign.End, fontWeight = if (k == 10) FontWeight.Bold else FontWeight.Normal) }
                    Box(Modifier.width(120.dp).padding(start = 12.dp)) { FormPips(r.streak.takeLast(5)) }
                }
                if (r.zoneBreakAfter) Box(Modifier.width(1000.dp).height(1.dp).background(Tok.fg2.copy(alpha = 0.6f))) else if (i < rows.lastIndex) Box(Modifier.width(1000.dp).height(1.dp).background(Tok.fg3.copy(alpha = 0.3f)))
            }
        }
    }
}

private fun pointsSeries(games: List<Game>, fav: String): List<Int> {
    val fin = games.filter { it.status == Status.FINISHED && (it.phase == null || it.phase.contains("regular", ignoreCase = true)) }.sortedBy { it.date }
    var sum = 0
    return fin.map { sum += GameResult.points(GameResult.code(it, fav)); sum }
}

@Composable
private fun PointsChart(pts: List<Int>, color: Color) {
    Card {
        Text("Punkte-Verlauf", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        val grid = Tok.fg3.copy(alpha = 0.3f)
        Row {
            Column(Modifier.height(160.dp).padding(end = 6.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween) {
                Caption("${pts.max()}"); Caption("0")
            }
            Canvas(Modifier.weight(1f).height(160.dp)) {
                val maxV = maxOf(1, pts.max()).toFloat()
                for (k in 0..4) { val y = size.height * k / 4; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
                val path = Path()
                pts.forEachIndexed { i, v ->
                    val x = size.width * i / (pts.size - 1).coerceAtLeast(1)
                    val y = size.height - size.height * v / maxV
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = Stroke(width = 5f))
            }
        }
        Caption("Spiel 1 – ${pts.size}", Modifier.align(Alignment.End))
    }
}
