package ch.rolfwalker.hockey.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.H2HPayload
import ch.rolfwalker.hockey.core.LeadersPayload
import ch.rolfwalker.hockey.core.PlayoffSeries
import ch.rolfwalker.hockey.core.PlayoffsPayload
import ch.rolfwalker.hockey.core.Resource
import ch.rolfwalker.hockey.core.SeasonStatsPayload
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.Team
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.core.scoreText
import ch.rolfwalker.hockey.core.timeText
import ch.rolfwalker.hockey.ui.Badge
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Divider
import ch.rolfwalker.hockey.ui.EmptyHint
import ch.rolfwalker.hockey.ui.ErrorBanner
import ch.rolfwalker.hockey.ui.FormPips
import ch.rolfwalker.hockey.ui.KeyValue
import ch.rolfwalker.hockey.ui.LocalNav
import ch.rolfwalker.hockey.ui.Logo
import ch.rolfwalker.hockey.ui.ScoreText
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.Segmented
import ch.rolfwalker.hockey.ui.Tok
import ch.rolfwalker.hockey.ui.UpdatedAgo
import ch.rolfwalker.hockey.ui.openGame
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class StatSection(val label: String) { SCORERS("Skorer"), PLAYOFFS("Playoffs"), SEASON("Saison"), H2H("Duelle") }

@Composable
fun StatsScreen() {
    var section by rememberSaveable { mutableStateOf(StatSection.SCORERS) }
    Screen("Statistik", maxWidth = 800.dp) {
        Segmented(StatSection.entries.map { it to it.label }, section, { section = it })
        when (section) {
            StatSection.SCORERS -> ScorersSection()
            StatSection.PLAYOFFS -> PlayoffsSection()
            StatSection.SEASON -> SeasonSection()
            StatSection.H2H -> HeadToHeadSection()
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(top = 30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
fun Unavailable(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(text, color = Tok.fg2, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Dropdown team picker that shows the selection as logo + name. */
@Composable
fun TeamPicker(selected: Team?, teams: List<Team>, exclude: String? = null, compact: Boolean = false, onPick: (Team) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        if (compact) {
            Column(Modifier.clickable { open = true }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Logo(selected?.logo, 54.dp)
                Spacer(Modifier.height(6.dp))
                Text(selected?.shortName ?: selected?.name ?: "Team wählen", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Icon(Icons.Filled.UnfoldMore, null, Modifier.size(14.dp), tint = Tok.fg2)
            }
        } else {
            Row(Modifier.fillMaxWidth().clickable { open = true }, verticalAlignment = Alignment.CenterVertically) {
                Logo(selected?.logo, 32.dp)
                Spacer(Modifier.width(10.dp))
                Text(selected?.name ?: "Team", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Filled.UnfoldMore, null, Modifier.padding(start = 6.dp).size(16.dp), tint = Tok.fg2)
            }
        }
        DropdownMenu(open, { open = false }) {
            teams.filter { it.id != exclude }.forEach { t -> DropdownMenuItem({ Text(t.name) }, { onPick(t); open = false }, leadingIcon = { Logo(t.logo, 24.dp) }) }
        }
    }
}

// ---------------------------------------------------------------- Skorer

private enum class Metric(val label: String) { POINTS("Punkte"), GOALS("Tore"), ASSISTS("Assists") }

@Composable
private fun ScorersSection() {
    var teamOnly by rememberSaveable { mutableStateOf(false) }
    var metric by rememberSaveable { mutableStateOf(Metric.POINTS) }
    val data = rememberResource("api/leaders", LeadersPayload.serializer(), if (teamOnly) mapOf("team" to AppState.favoriteTeamId) else emptyMap())
    LaunchedEffect(data) { data.load() }
    fun v(l: ch.rolfwalker.hockey.core.Leader) = when (metric) { Metric.POINTS -> l.points; Metric.GOALS -> l.goals; Metric.ASSISTS -> l.assists }
    val rows = data.value?.leaders.orEmpty().sortedWith(compareByDescending<ch.rolfwalker.hockey.core.Leader> { v(it) }.thenByDescending { it.points }).take(50)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Segmented(listOf(false to "Liga", true to (AppState.favorite?.abbreviation ?: "Team")), teamOnly, { teamOnly = it })
        Segmented(Metric.entries.map { it to it.label }, metric, { metric = it })
        when {
            rows.isEmpty() && data.errorMessage != null -> ErrorBanner(data.errorMessage!!) { AppState.scope.launch { data.load() } }
            rows.isEmpty() && data.isLoading -> Loading()
            rows.isEmpty() -> Unavailable("Noch keine Daten", "Spielerstatistiken erscheinen nach den ersten beendeten Spielen.")
            else -> {
                Card {
                    Row(Modifier.padding(bottom = 6.dp)) {
                        Spacer(Modifier.width(56.dp))
                        Caption("Spieler", Modifier.weight(1f))
                        listOf("Sp", "T", "A", "P").forEach { Caption(it, Modifier.width(if (it == "P") 32.dp else 28.dp)) }
                    }
                    rows.forEachIndexed { i, l ->
                        val team = AppState.team(l.teamId)
                        Row(
                            Modifier.fillMaxWidth().background(if (l.teamId == AppState.favoriteTeamId) Tok.accent.copy(alpha = 0.1f) else Color.Transparent).padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${i + 1}", Modifier.width(26.dp), color = Tok.fg2, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(8.dp))
                            Logo(team?.logo, 22.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(l.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Caption("${team?.abbreviation ?: ""} · ${if (l.plusMinus > 0) "+" else ""}${l.plusMinus}")
                            }
                            Text("${l.gp}", Modifier.width(28.dp), color = Tok.fg2, textAlign = TextAlign.End)
                            Text("${l.goals}", Modifier.width(28.dp), textAlign = TextAlign.End, fontWeight = if (metric == Metric.GOALS) FontWeight.Bold else FontWeight.Normal)
                            Text("${l.assists}", Modifier.width(28.dp), textAlign = TextAlign.End, fontWeight = if (metric == Metric.ASSISTS) FontWeight.Bold else FontWeight.Normal)
                            Text("${l.points}", Modifier.width(32.dp), textAlign = TextAlign.End, fontWeight = if (metric == Metric.POINTS) FontWeight.Bold else FontWeight.SemiBold)
                        }
                        if (i < rows.lastIndex) Divider()
                    }
                }
                Caption("Quelle: Spielerstatistiken der beendeten Spiele. Spieler werden über Team und Name zugeordnet.", Modifier.fillMaxWidth())
            }
        }
    }
}

// ---------------------------------------------------------------- Playoffs

private val roundTitles = listOf("playin" to "Play-In", "quarter" to "Viertelfinal", "semi" to "Halbfinal", "final" to "Final", "playout" to "Playouts", "qualification" to "Ligaqualifikation")

@Composable
private fun PlayoffsSection() {
    val data = rememberResource("api/playoffs", PlayoffsPayload.serializer())
    LaunchedEffect(Unit) { data.load() }
    val series = data.value?.series.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when {
            series.isEmpty() && data.errorMessage != null -> ErrorBanner(data.errorMessage!!) { AppState.scope.launch { data.load() } }
            series.isEmpty() && data.isLoading -> Loading()
            series.isEmpty() -> Unavailable("Noch keine Playoffs", "Der Baum erscheint, sobald die Playoff-Spiele im Spielplan stehen.")
            else -> roundTitles.forEach { (key, title) ->
                val list = series.filter { it.round == key }
                if (list.isNotEmpty()) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    list.forEach { SeriesCard(it) }
                }
            }
        }
    }
}

@Composable
private fun SeriesCard(s: PlayoffSeries) {
    val nav = LocalNav.current
    val first = s.games.firstOrNull()
    Card {
        listOf(Triple(s.a, s.winsA, s.winner == s.a), Triple(s.b, s.winsB, s.winner == s.b)).forEach { (id, wins, won) ->
            val ref = first?.let { if (it.homeTeamId == id) it.home else it.away }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(ref?.logo, 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(ref?.name ?: id, Modifier.weight(1f), fontWeight = if (won) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                ScoreText("$wins", 26.sp, color = if (won) Tok.win else Color.Unspecified)
            }
        }
        Divider()
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.games.forEachIndexed { i, g ->
                Column(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(Tok.fg3.copy(alpha = 0.18f)).clickable { nav.openGame(g.id) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Caption("Sp. ${i + 1}")
                    Text(g.scoreText?.let { it + Fmt.decisionSuffix(g.decision) } ?: (g.timeText ?: "–"), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Caption(Fmt.dateShort(g.date))
                }
            }
        }
        Caption("Best of ${s.winsNeeded * 2 - 1}", Modifier.align(Alignment.End))
    }
}

// ---------------------------------------------------------------- Saison

@Composable
private fun SeasonSection() {
    var teamId by rememberSaveable { mutableStateOf<String?>(null) }
    val id = teamId ?: AppState.favoriteTeamId
    val data = rememberResource("api/season-stats", SeasonStatsPayload.serializer(), mapOf("team" to id))
    LaunchedEffect(data) { data.load() }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card { TeamPicker(AppState.team(id), AppState.teams.value.orEmpty()) { teamId = it.id } }
        val s = data.value
        when {
            s != null && s.games > 0 -> {
                Card {
                    Text("Heim / Auswärts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Row {
                        listOf("Heim (${s.home.games})" to s.home, "Auswärts (${s.away.games})" to s.away).forEach { (t, r) ->
                            Column(Modifier.weight(1f)) {
                                Text(t, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                ScoreText("${r.wins}–${r.otLosses}–${r.losses}", 24.sp)
                                Caption("S–NV–N · ${r.points} Pkt.")
                                Caption("Tore ${r.gf}:${r.ga}")
                            }
                        }
                    }
                }
                Card {
                    Text("Tordifferenz pro Drittel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val maxAbs = maxOf(1, s.periods.maxOfOrNull { abs(it.diff) } ?: 1)
                    s.periods.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (p.label == "OT") "OT" else "${p.label}. Dr.", Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium)
                            Row(Modifier.weight(1f).height(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                val frac = abs(p.diff).toFloat() / maxAbs
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                    if (p.diff < 0) Box(Modifier.fillMaxWidth(frac.coerceAtLeast(0.03f)).height(10.dp).clip(CircleShape).background(Tok.loss))
                                }
                                Box(Modifier.width(1.dp).height(14.dp).background(Tok.fg3))
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (p.diff >= 0) Box(Modifier.fillMaxWidth(frac.coerceAtLeast(0.03f)).height(10.dp).clip(CircleShape).background(Tok.win))
                                }
                            }
                            Caption("${p.gf}:${p.ga}", Modifier.width(48.dp).padding(start = 6.dp))
                            Text(
                                "${if (p.diff > 0) "+" else ""}${p.diff}", Modifier.width(36.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold,
                                color = when { p.diff > 0 -> Tok.win; p.diff < 0 -> Tok.loss; else -> Tok.fg2 },
                            )
                        }
                    }
                }
                s.shots?.let { sh ->
                    Card {
                        Text("Schüsse", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        KeyValue("Schüsse pro Spiel", Fmt.dec(sh.forPerGame))
                        KeyValue("Gegnerische Schüsse pro Spiel", Fmt.dec(sh.againstPerGame))
                        KeyValue("Schusseffizienz", Fmt.pct(sh.shootingPct))
                        KeyValue("Fangquote (Team)", Fmt.pct(sh.savePct))
                        Caption("Basis: ${sh.gamesWithShots} Spiele mit Schussdaten")
                    }
                }
                val st = s.specialTeams
                val pp = if (st.ppOpportunities > 0) st.ppGoals.toDouble() / st.ppOpportunities * 100 else null
                val pk = if (st.pkSituations > 0) (1 - st.pkGoalsAgainst.toDouble() / st.pkSituations) * 100 else null
                Card {
                    Text("Powerplay / Boxplay", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    KeyValue("Powerplay-Quote", "${Fmt.pct(pp)}  (${st.ppGoals}/${st.ppOpportunities})")
                    KeyValue("Boxplay-Quote", "${Fmt.pct(pk)}  (${st.pkSituations - st.pkGoalsAgainst}/${st.pkSituations})")
                    Caption("Basis: ${st.games} Spiele mit Teamstatistik")
                }
            }
            data.errorMessage != null -> ErrorBanner(data.errorMessage!!) { AppState.scope.launch { data.load() } }
            data.isLoading -> Loading()
            else -> Unavailable("Noch keine Spiele", "Die Statistik erscheint nach den ersten beendeten Spielen.")
        }
    }
}

// ---------------------------------------------------------------- Head 2 Head

/** Record of team A against team B over some games (A's perspective). */
private class H2HRecord(games: List<Game>, a: String) {
    var wins = 0; var losses = 0; var otWins = 0; var otLosses = 0
    var goalsFor = 0; var goalsAgainst = 0; var homeWins = 0; var homeGames = 0
    val games get() = wins + losses

    init {
        games.filter { it.status == Status.FINISHED }.forEach { g ->
            val h = g.homeScore ?: return@forEach; val aw = g.awayScore ?: return@forEach
            val mine = if (g.isHome(a)) h else aw; val theirs = if (g.isHome(a)) aw else h
            goalsFor += mine; goalsAgainst += theirs
            val ot = g.decision == "overtime" || g.decision == "shootout"
            if (mine > theirs) { wins++; if (ot) otWins++ } else { losses++; if (ot) otLosses++ }
            if (g.isHome(a)) { homeGames++; if (mine > theirs) homeWins++ }
        }
    }
}

@Composable
fun HeadToHeadSection() {
    val teams = AppState.teams.value.orEmpty()
    var teamA by rememberSaveable { mutableStateOf<String?>(null) }
    var teamB by rememberSaveable { mutableStateOf<String?>(null) }
    var scope by rememberSaveable { mutableStateOf("Alle") }
    val a = teamA ?: AppState.favoriteTeamId
    val b = teamB

    // Opponent preset: the favourite's next opponent, else the first other team.
    LaunchedEffect(Unit) {
        if (teamB == null) {
            teamB = runCatching { Api.fetch("api/games/next", Game.serializer(), mapOf("team" to a)).opponent(a).id }.getOrNull()
                ?: teams.firstOrNull { it.id != a }?.id
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { TeamPicker(AppState.team(a), teams, exclude = b, compact = true) { teamA = it.id; scope = "Alle" } }
                Text("VS", fontWeight = FontWeight.Black, color = Tok.fg2)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { TeamPicker(AppState.team(b), teams, exclude = a, compact = true) { teamB = it.id; scope = "Alle" } }
            }
        }
        if (b == null) {
            Unavailable("Gegner wählen", "Wähle zwei Teams, um die direkten Duelle zu sehen.")
        } else {
            H2HContent(a, b, scope) { scope = it }
        }
    }
}

@Composable
private fun H2HContent(a: String, b: String, scope: String, setScope: (String) -> Unit) {
    val data: Resource<H2HPayload> = rememberResource("api/h2h", H2HPayload.serializer(), mapOf("a" to a, "b" to b, "seasons" to "8"))
    LaunchedEffect(data) { data.load() }
    val seasons = data.value?.seasons.orEmpty()
    val shown = if (scope == "Alle") seasons else seasons.filter { it.season == scope }
    val shownGames = shown.flatMap { it.games }
    fun abbr(id: String) = AppState.team(id)?.abbreviation ?: id
    val nav = LocalNav.current

    when {
        seasons.isEmpty() && data.errorMessage != null -> ErrorBanner(data.errorMessage!!) { AppState.scope.launch { data.load() } }
        seasons.isEmpty() && data.isLoading -> Loading()
        seasons.isEmpty() -> Unavailable("Keine Duelle", "In den letzten Saisons gab es keine Spiele zwischen diesen Teams.")
        else -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            var open by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Saison", color = Tok.fg2, modifier = Modifier.weight(1f))
                Box {
                    Row(Modifier.clickable { open = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (scope == "Alle") "Alle (${seasons.size})" else scope, color = Tok.accent)
                        Icon(Icons.Filled.UnfoldMore, null, Modifier.size(16.dp), tint = Tok.accent)
                    }
                    DropdownMenu(open, { open = false }) {
                        DropdownMenuItem({ Text("Alle (${seasons.size})") }, { setScope("Alle"); open = false })
                        seasons.forEach { s -> DropdownMenuItem({ Text(s.season) }, { setScope(s.season); open = false }) }
                    }
                }
            }
            val r = H2HRecord(shownGames, a)
            Card {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { ScoreText("${r.wins}", 44.sp, color = Tok.win); Caption("Siege ${abbr(a)}") }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { ScoreText("${r.games}", 26.sp); Caption("Spiele") }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { ScoreText("${r.losses}", 44.sp, color = Tok.loss); Caption("Siege ${abbr(b)}") }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().height(8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    val w = if (r.games == 0) 0.5f else (r.wins.toFloat() / r.games).coerceIn(0.02f, 0.98f)
                    Box(Modifier.weight(w).height(8.dp).clip(CircleShape).background(Tok.win))
                    Box(Modifier.weight(1 - w).height(8.dp).clip(CircleShape).background(Tok.loss))
                }
                Spacer(Modifier.height(10.dp)); Divider(); Spacer(Modifier.height(6.dp))
                KeyValue("Tore", "${r.goalsFor} : ${r.goalsAgainst}")
                KeyValue("Ø Tore pro Spiel", if (r.games == 0) "–" else "${Fmt.dec(r.goalsFor.toDouble() / r.games)} : ${Fmt.dec(r.goalsAgainst.toDouble() / r.games)}")
                KeyValue("Siege nach Verlängerung/Penalty", "${r.otWins} : ${r.otLosses}")
                KeyValue("Heimsiege ${abbr(a)}", if (r.homeGames == 0) "–" else "${r.homeWins} von ${r.homeGames}")
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Letzte Duelle", color = Tok.fg2, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    FormPips(shownGames.filter { it.status == Status.FINISHED }.takeLast(5).mapNotNull { GameResult.code(it, a) })
                }
            }
            shown.forEach { s ->
                val sr = H2HRecord(s.games, a)
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Text(s.season, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (s.season == seasons.first().season) { Spacer(Modifier.width(8.dp)); Badge("laufend") }
                        Spacer(Modifier.weight(1f))
                        Text("${sr.wins} : ${sr.losses}", fontWeight = FontWeight.SemiBold, color = when { sr.wins > sr.losses -> Tok.win; sr.wins < sr.losses -> Tok.loss; else -> Tok.fg2 })
                    }
                    s.games.forEachIndexed { i, g ->
                        val code = GameResult.code(g, a)
                        Row(Modifier.fillMaxWidth().clickable { nav.openGame(g.id) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Caption(Fmt.dateShort(g.date), Modifier.width(60.dp))
                            Logo(g.home.logo, 22.dp); Spacer(Modifier.width(6.dp))
                            Text(g.home.abbreviation, fontWeight = if ((g.homeScore ?: 0) > (g.awayScore ?: 0)) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium)
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                if (g.status == Status.FINISHED && g.homeScore != null) ScoreText("${g.homeScore}:${g.awayScore}${Fmt.decisionSuffix(g.decision)}", 18.sp)
                                else Caption(g.timeText ?: "–")
                            }
                            Text(g.away.abbreviation, fontWeight = if ((g.awayScore ?: 0) > (g.homeScore ?: 0)) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(6.dp)); Logo(g.away.logo, 22.dp); Spacer(Modifier.width(8.dp))
                            Box(Modifier.size(8.dp).clip(CircleShape).background(code?.let { if (GameResult.isWin(it)) Tok.win else Tok.loss } ?: Color.Transparent))
                        }
                        if (i < s.games.lastIndex) Divider()
                    }
                }
            }
            UpdatedAgo(data.fetchedAt, data.isOffline && !data.isLoading)
        }
    }
}

