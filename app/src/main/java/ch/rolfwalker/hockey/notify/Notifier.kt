package ch.rolfwalker.hockey.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ch.rolfwalker.hockey.R
import ch.rolfwalker.hockey.core.EventType
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.GameDetail
import ch.rolfwalker.hockey.core.Logos
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.statusText
import ch.rolfwalker.hockey.ui.MainActivity

/** Notification channels and builders (alerts + Android 16 "Live Updates", the counterpart of Live Activities). */
object Notifier {
    const val CH_GOALS_AGAINST = "goals" // id kept from earlier versions
    const val CH_GAME = "game"
    const val CH_LIVE = "live"
    const val CH_SERVICE = "service"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_GOALS_AGAINST, "Gegentore", NotificationManager.IMPORTANCE_HIGH).apply { description = "Gegentore deiner Teams" },
                NotificationChannel(CH_GAME, "Spielverlauf", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Spielbeginn, Drittelende, Spielende, Aufstellungen" },
                NotificationChannel(CH_LIVE, "Live-Stand", NotificationManager.IMPORTANCE_LOW).apply { description = "Laufender Spielstand in der Statusleiste und auf dem Sperrbildschirm"; setShowBadge(false) },
                NotificationChannel(CH_SERVICE, "Live-Verfolgung", NotificationManager.IMPORTANCE_MIN).apply { description = "Hinweis, solange die App ein Spiel verfolgt"; setShowBadge(false) },
            ),
        )
        GoalSound.channel(ctx)
    }

    fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openGameIntent(ctx: Context, gameId: String, tab: String? = null): PendingIntent {
        val uri = Uri.parse("hockey://game/$gameId" + (tab?.let { "?tab=$it" } ?: ""))
        val i = Intent(Intent.ACTION_VIEW, uri, ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(ctx, (gameId + tab).hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** One alert (goal, start, period end, final, lineup). */
    fun alert(ctx: Context, key: String, channel: String, title: String, body: String, gameId: String, logoTeamId: String?, tab: String? = null) {
        if (!allowed(ctx)) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_puck)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setLargeIcon(logoTeamId?.let { Logos.cached(it) })
            .setContentIntent(openGameIntent(ctx, gameId, tab))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(if (channel == CH_GAME) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setGroup("game-$gameId")
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(key.hashCode(), n) }
    }

    fun liveId(gameId: String) = ("live-$gameId").hashCode()

    /**
     * Ongoing live score. On Android 16+ it is requested as a promoted "Live Update" (status bar chip with the score,
     * prominent on the lock screen) with a progress bar over the three periods and goal markers.
     */
    fun liveNotification(ctx: Context, d: GameDetail, perspective: String?): android.app.Notification {
        val g = d.game
        val score = if (g.homeScore != null && g.awayScore != null) "${g.homeScore} : ${g.awayScore}" else "– : –"
        val finished = g.status == Status.FINISHED
        val title = "${g.home.abbreviation}  $score  ${g.away.abbreviation}"
        val state = when {
            finished -> "Schluss" + Fmt.decisionSuffix(g.decision)
            g.status == Status.SCHEDULED || g.status == Status.PREGAME -> "Anpfiff ${g.statusText}"
            else -> g.statusText.ifEmpty { "Live" }
        }
        val shots = if (g.homeShots != null && g.awayShots != null) " · Schüsse ${g.homeShots}:${g.awayShots}" else ""
        val last = d.events.lastOrNull { it.type == EventType.GOAL || it.type == EventType.PENALTY }?.let { e ->
            val who = e.player ?: if (e.type == EventType.GOAL) "Tor" else "Strafe"
            val team = if (e.teamId == g.homeTeamId) g.home.abbreviation else g.away.abbreviation
            if (e.type == EventType.GOAL) "Tor $team: $who (${e.homeScore}:${e.awayScore})" else "Strafe $team: $who" + (e.penaltyMinutes?.let { " ($it')" } ?: "")
        }
        val text = state + shots
        val b = NotificationCompat.Builder(ctx, CH_LIVE)
            .setSmallIcon(R.drawable.ic_stat_puck)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(g.periodScores.joinToString(" · ") { "${it.home}:${it.away}" }.ifEmpty { null })
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(text, last).joinToString("\n")))
            .setLargeIcon((perspective?.let { if (it == g.homeTeamId) g.awayTeamId else g.homeTeamId } ?: g.homeTeamId).let { Logos.cached(it) })
            .setContentIntent(openGameIntent(ctx, g.id))
            .setOnlyAlertOnce(true)
            .setOngoing(!finished)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(Color.parseColor("#2F5BD3"))
        if (finished) b.setTimeoutAfter(15 * 60 * 1000L).setAutoCancel(true)
        if (!finished) {
            b.setRequestPromotedOngoing(true)
            b.setShortCriticalText(if (g.homeScore != null) "${g.homeScore}:${g.awayScore}" else g.home.abbreviation)
            // Progress over 3 × 20 min with a marker per goal.
            val elapsed = maxOf(((g.currentPeriod ?: 1) - 1) * 1200, d.events.maxOfOrNull { it.timeSeconds ?: 0 } ?: 0).coerceAtMost(3600)
            val style = NotificationCompat.ProgressStyle()
                .setProgressSegments(List(3) { NotificationCompat.ProgressStyle.Segment(1200).setColor(Color.parseColor("#7AA7FF")) })
                .setProgressPoints(
                    d.events.filter { it.type == EventType.GOAL && (it.timeSeconds ?: 0) in 1..3600 }.map {
                        NotificationCompat.ProgressStyle.Point(it.timeSeconds!!).setColor(if (it.teamId == perspective) Color.parseColor("#1F9D55") else Color.parseColor("#D6403F"))
                    },
                )
                .setProgress(elapsed)
                .setStyledByProgress(false)
            b.setStyle(style)
            b.setContentText(listOfNotNull(text, last).joinToString(" · "))
        }
        return b.build()
    }

    fun postLive(ctx: Context, d: GameDetail, perspective: String?) {
        if (!allowed(ctx)) return
        runCatching { NotificationManagerCompat.from(ctx).notify(liveId(d.game.id), liveNotification(ctx, d, perspective)) }
    }

    fun cancelLive(ctx: Context, gameId: String) = NotificationManagerCompat.from(ctx).cancel(liveId(gameId))

    /** Quiet placeholder while the service waits for face-off. */
    fun waiting(ctx: Context, text: String): android.app.Notification =
        NotificationCompat.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_puck)
            .setContentTitle("Hockey")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .build()
}
