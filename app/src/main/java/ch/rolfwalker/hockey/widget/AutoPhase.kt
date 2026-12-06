package ch.rolfwalker.hockey.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import ch.rolfwalker.hockey.HockeyApp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.WGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Which view the "Automatisch" widget shows:
 * a running game → LIVE; up to [RESULT_FOR] after a game → RESULT; from [NEXT_FROM] before face-off → NEXT;
 * otherwise RECENT (the last results). A fresh result wins over tomorrow's game.
 */
enum class AutoPhase { LIVE, RESULT, NEXT, RECENT }

object Auto {
    private val NEXT_FROM = Duration.ofHours(24)
    private val RESULT_FOR = Duration.ofHours(6)
    private val GAME_LENGTH = Duration.ofMinutes(150) // incl. breaks; the exact end is not delivered
    private val LATE_START = Duration.ofHours(3)
    private val LIVE_REFRESH = Duration.ofSeconds(75) // longer than a Glance session, so the data is loaded again

    /** SIHF drops the face-off time of some games: assume the usual 19:45. */
    private fun start(g: WGame): Instant? = Fmt.parseISO(g.startAt)
        ?: runCatching { LocalDate.parse(g.date).atTime(LocalTime.of(19, 45)).atZone(ZoneId.of("Europe/Zurich")).toInstant() }.getOrNull()

    private fun upcoming(next: WGame?) = next?.takeIf { it.status != Status.POSTPONED && it.status != Status.CANCELLED && it.status != Status.FINISHED }

    private fun resultUntil(last: WGame?): Instant? = last?.takeIf { it.status == Status.FINISHED }?.let { start(it) }?.plus(GAME_LENGTH)?.plus(RESULT_FOR)

    /**
     * The server flags a game as live only once SIHF delivers it (10–15 min after the face-off): until then the clock decides.
     * Needs a real face-off time, the 19:45 fallback is too vague.
     */
    fun runningByClock(g: WGame?, now: Instant = Instant.now()): Boolean {
        if (g == null || g.status != Status.SCHEDULED) return false
        val s = Fmt.parseISO(g.startAt) ?: return false
        return now >= s && now < s + GAME_LENGTH
    }

    /** The same game as a live game without data yet (0:0). */
    fun asLive(g: WGame): WGame = g.copy(status = Status.LIVE, period = g.period ?: "Spielbeginn", home = g.home.copy(score = g.home.score ?: 0), away = g.away.copy(score = g.away.score ?: 0))

    /** [next] is the running or next game, [last] the latest finished one. */
    fun decide(now: Instant, next: WGame?, last: WGame?): AutoPhase {
        if (next != null && (Status.isLive(next.status) || runningByClock(next, now))) return AutoPhase.LIVE
        if (resultUntil(last)?.isAfter(now) == true) return AutoPhase.RESULT
        val s = upcoming(next)?.let { start(it) } ?: return AutoPhase.RECENT
        return if (now >= s - NEXT_FROM && now < s + LATE_START) AutoPhase.NEXT else AutoPhase.RECENT
    }

    /** When the view has to be looked at again; the 15-minute worker covers everything in between. */
    fun nextCheck(now: Instant, phase: AutoPhase, next: WGame?, last: WGame?): Instant? {
        val s = upcoming(next)?.let { start(it) }
        val preview = s?.minus(NEXT_FROM)?.takeIf { it > now }
        return when (phase) {
            AutoPhase.LIVE -> now + LIVE_REFRESH
            AutoPhase.RESULT -> listOfNotNull(resultUntil(last), preview).minOrNull()
            AutoPhase.NEXT -> s?.takeIf { it > now } ?: (now + LIVE_REFRESH)
            AutoPhase.RECENT -> preview
        }
    }

    /** Alarm without wake-up: it fires on time while the phone is in use and otherwise as soon as it wakes. */
    fun schedule(ctx: Context, appWidgetId: Int, at: Instant?) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, appWidgetId, Intent(ctx, AutoRefreshReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (at == null) { am.cancel(pi); return }
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExact(AlarmManager.RTC, at.toEpochMilli(), pi)
        else am.set(AlarmManager.RTC, at.toEpochMilli(), pi)
    }
}

class AutoRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        HockeyApp.ensureInit(context)
        val pending = goAsync()
        AppState.scope.launch(Dispatchers.IO) {
            try { Widgets.updateAuto(context) } finally { pending.finish() }
        }
    }
}
