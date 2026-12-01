package ch.rolfwalker.hockey.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.AutoRefresh
import ch.rolfwalker.hockey.core.EventType
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameDetail
import ch.rolfwalker.hockey.core.GameEvent
import ch.rolfwalker.hockey.core.LineupPlayer
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.TeamRef
import ch.rolfwalker.hockey.core.TeamStats
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.core.startInstant
import ch.rolfwalker.hockey.core.statusText
import ch.rolfwalker.hockey.core.timeText
import ch.rolfwalker.hockey.notify.Tracker
import ch.rolfwalker.hockey.ui.Badge
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.EmptyHint
import ch.rolfwalker.hockey.ui.ErrorBanner
import ch.rolfwalker.hockey.ui.GoalRow
import ch.rolfwalker.hockey.ui.KeyValue
import ch.rolfwalker.hockey.ui.LiveBadge
import ch.rolfwalker.hockey.ui.ScoreHeader
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.Segmented
import ch.rolfwalker.hockey.ui.StatBar
import ch.rolfwalker.hockey.ui.TeamLabel
import ch.rolfwalker.hockey.ui.Tok
import ch.rolfwalker.hockey.ui.UpdatedAgo
import ch.rolfwalker.hockey.ui.eventTimeText
import ch.rolfwalker.hockey.ui.statNum
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

private enum class GCTab(val label: String) { OVERVIEW("Übersicht"), TICKER("Ticker"), LINEUP("Aufstellung"), PLAYERS("Spieler"), TEAM("Teamstats") }

@Composable
fun GameCenterScreen(gameId: String, initialTab: String?) {
    val detail = rememberResource("api/games/$gameId", GameDetail.serializer())
    var tab by rememberSaveable { mutableStateOf(when (initialTab) { "lineup" -> GCTab.LINEUP; "ticker" -> GCTab.TICKER; else -> GCTab.OVERVIEW }) }
    val game = detail.value?.game
    val soon = game?.startInstant?.let { val d = Duration.between(Instant.now(), it).seconds; d < 2 * 3600 && d > -4 * 3600 } ?: false
    AutoRefresh(gameId, { if (game?.isLive == true) 15 else if (soon) 60 else 300 }) { detail.load() }
    var tracked by rememberSaveable { mutableStateOf(Tracker.isManuallyTracked(gameId)) }
    val canTrack = game != null && game.status != Status.FINISHED && game.status != Status.CANCELLED && game.status != Status.POSTPONED

    Screen(
        game?.let { "${it.home.abbreviation} – ${it.away.abbreviation}" } ?: "Spiel",
        onRefresh = { detail.load() },
        maxWidth = 1000.dp,
        actions = {
            if (canTrack) IconButton(onClick = {
                tracked = !tracked
                Tracker.setManuallyTracked(AppState.appContext, gameId, tracked)
            }) {
                Icon(if (tracked) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff, if (tracked) "Live-Verfolgung beenden" else "Live verfolgen", tint = if (tracked) Tok.accent else Tok.fg2)
            }
        },
    ) {
        val d = detail.value
        when {
            d != null -> {
                Header(d.game)
                if (canTrack && tracked) Caption("Live-Verfolgung aktiv: Tore und Stand erscheinen als Benachrichtigung.", Modifier.fillMaxWidth())
                Segmented(GCTab.entries.map { it to it.label }, tab, { tab = it })
                when (tab) {
                    GCTab.OVERVIEW -> Overview(d)
                    GCTab.TICKER -> Ticker(d)
                    GCTab.LINEUP -> LineupTab(d)
                    GCTab.PLAYERS -> PlayersTab(d)
                    GCTab.TEAM -> TeamStatsTab(d)
                }
                UpdatedAgo(d.game.fetchedAt, detail.isOffline && !detail.isLoading)
            }
            detail.errorMessage != null -> ErrorBanner(detail.errorMessage!!) { AppState.scope.launch { detail.load() } }
            else -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun Header(g: Game) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caption("${Fmt.dateLong(g.date)}${g.timeText?.let { ", $it" } ?: ""}", Modifier.weight(1f))
            if (g.isLive) LiveBadge(if (g.status == Status.INTERMISSION) "PAUSE" else "LIVE") else Text(g.statusText, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
        ScoreHeader(g)
        if (g.isLive && g.statusText.isNotEmpty()) Text(g.statusText, Modifier.fillMaxWidth().padding(top = 8.dp), color = Tok.live, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
        if (g.periodScores.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
                g.periodScores.forEach { p ->
                    Column(Modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Caption(if (p.label == "OT" || p.label == "SO") p.label else "${p.label}.")
                        Text("${p.home}:${p.away}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        g.arena?.let {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Place, null, Modifier.size(14.dp), tint = Tok.fg2)
                Caption(it + (g.spectators?.let { s -> " · $s Zuschauer" } ?: ""))
            }
        }
    }
}

// ---------------------------------------------------------------- Übersicht

@Composable
private fun Overview(d: GameDetail) {
    val goals = d.events.filter { it.type == EventType.GOAL }
    Card {
        Text("Tore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (goals.isEmpty()) Caption(if (d.game.status == Status.SCHEDULED || d.game.status == Status.PREGAME) "Das Spiel hat noch nicht begonnen." else "Noch keine Tore.")
        goals.forEach { GoalRow(it, d.game) }
    }
    d.teamStats?.let { KeyStats(d.game, it) }
    val g = d.game
    Card {
        Text("Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        g.phase?.let { KeyValue("Phase", it) }
        g.arena?.let { KeyValue("Arena", it) }
        g.spectators?.let { KeyValue("Zuschauer", "$it") }
        g.referees?.takeIf { it.isNotEmpty() }?.let { KeyValue("Schiedsrichter", it.joinToString(", ")) }
        g.linesmen?.takeIf { it.isNotEmpty() }?.let { KeyValue("Linienrichter", it.joinToString(", ")) }
        g.broadcaster?.let { KeyValue("TV", it) }
    }
}

@Composable
private fun KeyStats(game: Game, stats: TeamStats) {
    val (hc, ac) = Tok.teamPair(game.home.color, game.away.color)
    Card {
        Text("Key Stats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        listOf("SOG Total" to "Schüsse", "FOW Total" to "Bullys gewonnen", "PIM Total" to "Strafminuten", "BkS" to "Geblockte Schüsse", "PPG" to "Powerplay-Tore", "PP OP" to "Powerplay-Chancen").forEach { (k, label) ->
            stats.value(k)?.takeIf { it.home != null || it.away != null }?.let { StatBar(label, statNum(it.home), statNum(it.away), it.home ?: "–", it.away ?: "–", game) }
        }
        val periods = listOf("1P", "2P", "3P").mapNotNull { p -> stats.value("SOG $p")?.let { p.replace("P", ".") to (statNum(it.home) to statNum(it.away)) } }
        if (periods.isNotEmpty()) {
            Text("Schüsse pro Drittel", Modifier.padding(top = 10.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            val maxV = periods.maxOf { maxOf(it.second.first, it.second.second) }.coerceAtLeast(1.0)
            Row(Modifier.fillMaxWidth().height(140.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                periods.forEach { (label, v) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(v.first to hc, v.second to ac).forEach { (value, c) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Caption("${value.toInt()}")
                                    Canvas(Modifier.width(22.dp).height((100 * value / maxV).dp.coerceAtLeast(2.dp))) { drawRect(c) }
                                }
                            }
                        }
                        Caption(label)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Circle, null, Modifier.size(10.dp), tint = hc); Caption(" ${game.home.abbreviation}   ")
                Icon(Icons.Filled.Circle, null, Modifier.size(10.dp), tint = ac); Caption(" ${game.away.abbreviation}")
            }
        }
        val fw = stats.value("FOW Total"); val fl = stats.value("FOL Total")
        if (fw != null && fl != null) {
            val h = statNum(fw.home); val l = statNum(fl.home)
            if (h + l > 0) {
                Text("Bullyquote ${game.home.abbreviation}", Modifier.padding(top = 10.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                val ring = Tok.fg3.copy(alpha = 0.35f); val acc = Tok.accent
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(110.dp)) {
                        val sw = 16.dp.toPx()
                        val sz = Size(size.width - sw, size.height - sw)
                        drawArc(ring, 0f, 360f, false, Offset(sw / 2, sw / 2), sz, style = Stroke(sw))
                        drawArc(acc, -90f, (360 * h / (h + l)).toFloat(), false, Offset(sw / 2, sw / 2), sz, style = Stroke(sw))
                    }
                    Text("${(h / (h + l) * 100).toInt()} %", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Ticker

@Composable
private fun Ticker(d: GameDetail) {
    val evs = d.events.filter { it.type !in listOf(EventType.PERIOD_START, EventType.PERIOD_END, EventType.GAME_START, EventType.GAME_END) }
    if (d.events.isEmpty()) { Card { EmptyHint("Noch keine Ereignisse erfasst.") }; return }
    evs.groupBy { it.period ?: 0 }.toSortedMap(reverseOrder()).forEach { (period, list) ->
        Card {
            Text(if (period == 0) "Spiel" else Fmt.periodLabel(period), color = Tok.fg2, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            list.sortedByDescending { it.timeSeconds ?: it.ordinal }.forEach { e ->
                when (e.type) {
                    EventType.GOAL -> GoalRow(e, d.game)
                    EventType.SHOOTOUT -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (e.scored == true) Icons.Filled.CheckCircle else Icons.Filled.Cancel, null, tint = if (e.scored == true) Tok.win else Tok.fg2)
                        Spacer(Modifier.width(8.dp))
                        Text(e.player ?: "Penaltyschuss", Modifier.weight(1f))
                        Caption(if (e.scored == true) "Tor" else "Kein Tor")
                    }
                    else -> CompactEvent(e)
                }
            }
        }
    }
}

@Composable
private fun CompactEvent(e: GameEvent) {
    val icon = when (e.type) {
        EventType.PENALTY -> Icons.Filled.Warning
        EventType.VIDEO_REVIEW -> Icons.Filled.Videocam
        EventType.GOALIE_CHANGE -> Icons.Filled.SwapHoriz
        EventType.TIMEOUT -> Icons.Filled.PauseCircle
        else -> Icons.Filled.Circle
    }
    val title = when (e.type) {
        EventType.PENALTY -> "Strafe ${e.player ?: ""}" + (e.detail?.let { " – $it" } ?: "")
        EventType.VIDEO_REVIEW -> "Videobeweis"
        EventType.GOALIE_CHANGE -> "Goalie: ${e.player ?: ""} ${e.detail ?: ""}"
        EventType.TIMEOUT -> "Timeout"
        else -> e.detail ?: "Ereignis"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = Tok.fg2)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            if (e.detail != null && e.type != EventType.PENALTY && e.type != EventType.GOALIE_CHANGE && e.type in listOf(EventType.VIDEO_REVIEW, EventType.TIMEOUT)) Caption(e.detail)
        }
        Caption(eventTimeText(e, withPeriod = false))
    }
}

// ---------------------------------------------------------------- Aufstellung

private val lineupGroups = listOf("goalie" to "Goalies", "defense_left" to "Verteidiger links", "defense_right" to "Verteidiger rechts", "center" to "Center", "wing_left" to "Flügel links", "wing_right" to "Flügel rechts", "coach" to "Trainer")

@Composable
private fun LineupTab(d: GameDetail) {
    val l = d.lineup
    if (l == null || (l.home.isEmpty() && l.away.isEmpty())) { Card { EmptyHint("Aufstellung noch nicht bekannt.") }; return }
    LineupSide(d.game.home, l.home)
    LineupSide(d.game.away, l.away)
}

@Composable
private fun LineupSide(team: TeamRef, players: List<LineupPlayer>) {
    Card {
        TeamLabel(team, bold = true)
        lineupGroups.forEach { (g, label) ->
            val ps = players.filter { it.group == g }
            if (ps.isNotEmpty()) {
                Caption(label, Modifier.padding(top = 10.dp, bottom = 2.dp))
                ps.forEach { p ->
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(p.number?.toString() ?: "", Modifier.width(26.dp), color = Tok.fg2, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                        Text(p.displayName, style = MaterialTheme.typography.bodyMedium)
                        if (p.captain) Badge("C")
                        if (p.alternateCaptain) Badge("A")
                        if (p.starterGoalie) Badge("Start")
                        if (p.topScorer) Badge("★")
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Spieler

@Composable
private fun PlayersTab(d: GameDetail) {
    val ps = d.playerStats
    if (ps == null) { Card { EmptyHint("Spielerstatistiken noch nicht verfügbar.") }; return }
    var side by rememberSaveable { mutableStateOf(0) }
    Segmented(listOf(0 to d.game.home.name, 1 to d.game.away.name), side, { side = it })
    val s = if (side == 0) ps.home else ps.away
    Card {
        Text("Feldspieler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        val cols = listOf("T", "A", "P", "+/-", "Str.", "Sch.", "Bully", "Eiszeit")
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                Caption("Spieler", Modifier.width(160.dp))
                cols.forEach { Caption(it, Modifier.width(if (it == "Eiszeit") 60.dp else 44.dp).padding(start = 4.dp)) }
            }
            s.skaters.forEach { p ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text("${p.number?.let { "$it " } ?: ""}${p.name}", Modifier.width(160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    listOf(p.goals, p.assists, p.points, p.plusMinus, p.pim, p.shots).forEach { Text(it?.toString() ?: "–", Modifier.width(44.dp).padding(start = 4.dp), style = MaterialTheme.typography.bodySmall) }
                    Text(p.faceoffPct?.let { "${it.toInt()}%" } ?: "–", Modifier.width(44.dp).padding(start = 4.dp), style = MaterialTheme.typography.bodySmall)
                    Text(p.toi ?: "–", Modifier.width(60.dp).padding(start = 4.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    Card {
        Text("Goalies", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        s.goalies.forEach { g ->
            Column(Modifier.padding(vertical = 4.dp)) {
                Text("${g.number?.let { "$it " } ?: ""}${g.name}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Caption("Schüsse ${g.shotsAgainst ?: "–"} · Paraden ${g.saves ?: "–"} · Fangquote ${g.savePct?.let { Fmt.dec(it) + " %" } ?: "–"} · GA ${g.goalsAgainst ?: "–"} · ${g.minutesPlayed ?: "–"}")
            }
        }
    }
}

// ---------------------------------------------------------------- Teamstats

private val statGroups = listOf(
    "Schüsse" to listOf("SOG Total" to "Schüsse", "SOG 1P" to "1. Drittel", "SOG 2P" to "2. Drittel", "SOG 3P" to "3. Drittel", "BkS" to "Geblockt"),
    "Bullys" to listOf("FO Total" to "Bullys", "FOW Total" to "Gewonnen", "FO%" to "Quote %"),
    "Special Teams" to listOf("PIM Total" to "Strafminuten", "PP OP" to "PP-Chancen", "PPG" to "PP-Tore", "PP%" to "PP %", "PK%" to "PK %", "SHG" to "UZ-Tore"),
)

@Composable
private fun TeamStatsTab(d: GameDetail) {
    val ts = d.teamStats
    if (ts == null) { Card { EmptyHint("Teamstatistiken noch nicht verfügbar.") }; return }
    statGroups.forEach { (title, keys) ->
        Card {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            keys.forEach { (k, label) -> ts.value(k)?.takeIf { it.home != null || it.away != null }?.let { StatBar(label, statNum(it.home), statNum(it.away), it.home ?: "–", it.away ?: "–", d.game) } }
        }
    }
}

