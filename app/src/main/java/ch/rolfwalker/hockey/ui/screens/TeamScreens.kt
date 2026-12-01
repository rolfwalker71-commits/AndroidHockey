package ch.rolfwalker.hockey.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.StandingsPayload
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.TeamPlayer
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.FormPips
import ch.rolfwalker.hockey.ui.LocalNav
import ch.rolfwalker.hockey.ui.Logo
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.SectionTitle
import ch.rolfwalker.hockey.ui.Tok
import ch.rolfwalker.hockey.ui.openTeam
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.builtins.ListSerializer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen() {
    val nav = LocalNav.current
    val standings = rememberResource("api/standings", StandingsPayload.serializer())
    LaunchedEffect(Unit) { standings.load() }
    val cols = (LocalConfiguration.current.screenWidthDp - 32) / 170
    Screen("Entdecken", maxWidth = 900.dp) {
        Card(onClick = { nav.navigate("knowledge") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = Tok.accent, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Wissen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Caption("Regeln, Glossar, Liga-Modus, Spielfeld")
                }
                Icon(Icons.Filled.ChevronRight, null, tint = Tok.fg3)
            }
        }
        SectionTitle("Teams")
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = cols.coerceAtLeast(2)) {
            AppState.teams.value.orEmpty().forEach { t ->
                val row = standings.value?.rows?.firstOrNull { it.teamId == t.id }
                Card(Modifier.weight(1f), padding = 14.dp, onClick = { nav.openTeam(t.id) }) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Logo(t.logo, 56.dp)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.name, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                            if (t.id == AppState.favoriteTeamId) Icon(Icons.Filled.Star, null, Modifier.padding(start = 4.dp).size(14.dp), tint = Tok.warn)
                        }
                        row?.let { Caption("Rang ${it.rank} · ${it.points} Pkt") }
                    }
                }
            }
        }
    }
}

@Composable
fun TeamScreen(teamId: String) {
    val schedule = rememberResource("api/teams/$teamId/schedule", ListSerializer(Game.serializer()))
    val players = rememberResource("api/teams/$teamId/players", ListSerializer(TeamPlayer.serializer()))
    val standings = rememberResource("api/standings", StandingsPayload.serializer())
    suspend fun load() = coroutineScope { listOf(async { schedule.load() }, async { players.load() }, async { standings.load() }).awaitAll() }
    LaunchedEffect(teamId) { load() }
    val team = AppState.team(teamId)
    val row = standings.value?.rows?.firstOrNull { it.teamId == teamId }
    val all = schedule.value.orEmpty()
    val past = all.filter { it.status == Status.FINISHED }.sortedByDescending { it.date }
    val upcoming = all.filter { it.status != Status.FINISHED && it.status != Status.CANCELLED }.sortedBy { it.date }
    val form = past.take(5).mapNotNull { GameResult.code(it, teamId) }.reversed()
    val ctx = LocalContext.current

    Screen(team?.abbreviation ?: "Team", onRefresh = { load() }) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo(team?.logo, 72.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(team?.name ?: teamId, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    val isFav = AppState.favoriteTeamId == teamId
                    FilledTonalButton(onClick = { AppState.setFavorite(teamId) }, enabled = !isFav) {
                        Icon(if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder, null, Modifier.size(18.dp))
                        Text(if (isFav) " Favorit" else " Als Favorit setzen")
                    }
                }
            }
        }
        row?.let { r ->
            Card {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stat("Rang", "${r.rank}"); Stat("Punkte", "${r.points}"); Stat("Spiele", "${r.gamesPlayed}"); Stat("Tore", "${r.goalsFor}:${r.goalsAgainst}")
                }
            }
        }
        if (form.isNotEmpty()) Card { Caption("Form"); Spacer(Modifier.height(8.dp)); FormPips(form) }
        if (upcoming.isNotEmpty()) GamesCard("Nächste Spiele", upcoming.take(5), teamId)
        if (past.isNotEmpty()) GamesCard("Letzte Spiele", past.take(5), teamId)
        if (team != null && (team.arena != null || team.website != null)) {
            Card {
                Text("Arena", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                team.arena?.let { Text(it) }
                team.arenaAddress?.let { Caption(it) }
                team.arenaCapacity?.let { Caption("Kapazität: $it") }
                team.website?.let { w -> TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(w))) }) { Text("Club-Website") } }
            }
        }
        val ps = players.value.orEmpty().filter { it.position != "coach" }
        if (ps.isNotEmpty()) {
            Card {
                Text("Kader", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Caption("Aus Aufstellungen der bisherigen Spiele abgeleitet – kein offizieller Kader.")
                Spacer(Modifier.height(8.dp))
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    Row { Caption("Spieler", Modifier.width(200.dp)); listOf("Sp", "T", "A", "P").forEach { Caption(it, Modifier.width(36.dp)) } }
                    ps.forEach { p ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text("${p.number?.let { "$it " } ?: ""}${p.name}${if (p.captain) " (C)" else if (p.alternateCaptain) " (A)" else ""}", Modifier.width(200.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            listOf(p.games, p.goals, p.assists).forEach { Text("$it", Modifier.width(36.dp), style = MaterialTheme.typography.bodySmall) }
                            Text("${p.points}", Modifier.width(36.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
