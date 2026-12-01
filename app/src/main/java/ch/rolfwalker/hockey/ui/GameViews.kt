package ch.rolfwalker.hockey.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameEvent
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.TeamRef
import ch.rolfwalker.hockey.core.scoreText
import ch.rolfwalker.hockey.core.statusText
import ch.rolfwalker.hockey.core.timeText

/** One game in a list. With [perspective] the opponent and Heim/Auswärts are shown; without, both teams. */
@Composable
fun GameRow(game: Game, perspective: String?, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val nav = LocalNav.current
    Row(
        modifier.fillMaxWidth().clickable { onClick?.invoke() ?: nav.openGame(game.id) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(68.dp)) {
            Caption(Fmt.dateShort(game.date))
            Text(
                if (game.status == Status.SCHEDULED || game.status == Status.PREGAME) game.timeText ?: "–" else game.statusText,
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
                color = if (game.isLive) Tok.live else Color.Unspecified, maxLines = 1,
            )
        }
        if (perspective != null) {
            val opp = game.opponent(perspective)
            Logo(opp.logo, 30.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(opp.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Caption(if (game.isHome(perspective)) "Heim" else "Auswärts")
            }
            ResultView(game, perspective)
        } else {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(game.home, game.away).forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Logo(t.logo, 22.dp); Spacer(Modifier.width(8.dp))
                        Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            val h = game.homeScore; val a = game.awayScore
            if (h != null && a != null) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ScoreText("$h", 19.sp, if (h > a) FontWeight.Black else FontWeight.Medium, if (game.isLive) Tok.live else Color.Unspecified)
                    ScoreText("$a", 19.sp, if (a > h) FontWeight.Black else FontWeight.Medium, if (game.isLive) Tok.live else Color.Unspecified)
                }
            }
        }
    }
}

@Composable
private fun ResultView(game: Game, p: String) {
    val code = GameResult.code(game, p)
    val h = game.homeScore; val a = game.awayScore
    when {
        code != null && h != null && a != null -> Row(verticalAlignment = Alignment.CenterVertically) {
            val my = if (game.isHome(p)) h else a; val their = if (game.isHome(p)) a else h
            ScoreText("$my:$their${Fmt.decisionSuffix(game.decision)}", 20.sp)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(20.dp).clip(CircleShape).background(if (GameResult.isWin(code)) Tok.win else Tok.loss), contentAlignment = Alignment.Center) {
                Text(if (GameResult.isWin(code)) "S" else "N", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        game.isLive && game.scoreText != null -> Row(verticalAlignment = Alignment.CenterVertically) { LiveBadge(); Spacer(Modifier.width(6.dp)); ScoreText(game.scoreText!!, 20.sp) }
        game.status == Status.POSTPONED || game.status == Status.CANCELLED -> Caption(game.statusText)
    }
}

/** Big logos + score; used by hero and game center. */
@Composable
fun ScoreHeader(game: Game) {
    val (hc, ac) = Tok.teamPair(game.home.color, game.away.color)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        ScoreSide(game.home, hc, Modifier.weight(1f))
        Column(Modifier.widthIn(min = 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val h = game.homeScore; val a = game.awayScore
            if (h != null && a != null) ScoreText("$h : $a", 48.sp, FontWeight.Black)
            else Text(game.timeText ?: "–", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (game.homeShots != null && game.awayShots != null) Caption("Schüsse ${game.homeShots}:${game.awayShots}")
        }
        ScoreSide(game.away, ac, Modifier.weight(1f))
    }
}

@Composable
private fun ScoreSide(t: TeamRef, c: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(t.logo, 56.dp)
        Spacer(Modifier.height(6.dp))
        Text(t.abbreviation, color = c, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

fun goalTags(e: GameEvent) = e.tags.mapNotNull {
    when (it) {
        "PP1", "PP2", "PP" -> "PP"
        "SH1", "SH2", "SH" -> "UZ"
        "EN" -> "Leeres Tor"
        "GWG" -> "Siegtor"
        "PS" -> "Penalty"
        else -> null
    }
}

fun eventTimeText(e: GameEvent, withPeriod: Boolean = true): String =
    Fmt.splitGameTime(e.timeSeconds)?.let { (p, c) -> if (withPeriod) "${Fmt.periodLabel(p, short = true)} $c" else c } ?: (e.time ?: "")

@Composable
fun GoalRow(event: GameEvent, game: Game) {
    val team = if (event.teamId == game.homeTeamId) game.home else game.away
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Logo(team.logo, 26.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(event.player ?: "Tor", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                goalTags(event).forEach { Badge(it) }
            }
            if (event.assists.isNotEmpty()) Caption("Assists: " + event.assists.joinToString(", "))
        }
        Column(horizontalAlignment = Alignment.End) {
            if (event.homeScore != null && event.awayScore != null) Text("${event.homeScore}:${event.awayScore}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Caption(eventTimeText(event))
        }
    }
}

/** Two-sided comparison bar (home left, away right). */
@Composable
fun StatBar(label: String, home: Double, away: Double, homeText: String, awayText: String, game: Game) {
    val total = maxOf(home + away, 0.0001)
    val (hc, ac) = Tok.teamPair(game.home.color, game.away.color)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(homeText, style = MaterialTheme.typography.bodySmall)
            Text(label, Modifier.weight(1f), color = Tok.fg2, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(awayText, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth().height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val hw = (home / total).toFloat().coerceIn(0.02f, 0.98f)
            Box(Modifier.weight(hw).height(6.dp).clip(RoundedCornerShape(3.dp)).background(hc))
            Box(Modifier.weight(1f - hw).height(6.dp).clip(RoundedCornerShape(3.dp)).background(ac))
        }
    }
}

fun statNum(s: String?) = (s ?: "").replace("%", "").replace(",", ".").trim().toDoubleOrNull() ?: 0.0
