package ch.rolfwalker.hockey.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.GameDetail
import ch.rolfwalker.hockey.core.GameEvent
import ch.rolfwalker.hockey.core.Logos
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.notify.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug builds only: renders a live game without a real one running.
 * adb shell am broadcast -n ch.rolfwalker.hockey/.debug.DebugReceiver --es game <id>
 * adb shell am broadcast -n ch.rolfwalker.hockey/.debug.DebugReceiver --ez service true   (start the live service)
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getBooleanExtra("service", false)) { ch.rolfwalker.hockey.notify.Tracker.ensureRunning(context); return }
        val id = intent.getStringExtra("game") ?: return
        val pending = goAsync()
        AppState.scope.launch(Dispatchers.IO) {
            try {
                val real = Api.fetch("api/games/$id", GameDetail.serializer())
                val g = real.game.copy(status = Status.LIVE, currentPeriod = 2, gameClock = "11:40", homeScore = 2, awayScore = 1, homeShots = 21, awayShots = 17)
                val goals = listOf(
                    GameEvent("d1", id, "goal", 1, "05:12", 312, g.homeTeamId, "Muggli", listOf("Heim", "Spacek"), listOf("PP1"), 1, 0),
                    GameEvent("d2", id, "goal", 1, "14:03", 843, g.awayTeamId, "Malgin", emptyList(), emptyList(), 1, 1),
                    GameEvent("d3", id, "goal", 2, "31:40", 1900, g.homeTeamId, "Kneubuehler", listOf("Bürgler"), emptyList(), 2, 1),
                )
                Logos.get(g.homeTeamId); Logos.get(g.awayTeamId)
                val d = real.copy(game = g, events = goals)
                Notifier.postLive(context, d, g.homeTeamId)
                Notifier.alert(context, "debug-goal", ch.rolfwalker.hockey.notify.GoalSound.channel(context), "Tor für ${g.home.abbreviation}! ${g.home.abbreviation} 2:1 ${g.away.abbreviation}", "Kneubuehler · Assists: Bürgler · 2. Drittel 11:40", id, g.homeTeamId)
            } finally {
                pending.finish()
            }
        }
    }
}
