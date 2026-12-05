package ch.rolfwalker.hockey.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.ApiJson
import ch.rolfwalker.hockey.core.EventType
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameDetail
import ch.rolfwalker.hockey.core.GameEvent
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.Logos
import ch.rolfwalker.hockey.core.NotificationPrefs
import ch.rolfwalker.hockey.core.Prefs
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.TeamSubscription
import ch.rolfwalker.hockey.core.startInstant
import ch.rolfwalker.hockey.core.timeText
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Follows the games of the subscribed teams on the device itself (the backend only pushes via APNs / Web Push).
 *
 * - An exact alarm 35 min before each face-off starts [LiveService], which polls the game every 15 s while it is
 *   live, posts goal / period / final alerts per the team's prefs and keeps a Live Update notification current.
 * - [PollWorker] runs every 15 min as a safety net (reschedules alarms, catches missed events, refreshes widgets).
 */
object Tracker {
    private const val TAG = "Tracker"
    private const val MANUAL_KEY = "manual-games"

    @Serializable
    private data class GameState(
        val status: String,
        val seen: List<String> = emptyList(),
        val sent: List<String> = emptyList(),
        val updatedAt: Long = System.currentTimeMillis(),
    )

    data class PollResult(val active: Boolean, val live: List<Pair<GameDetail, String?>>, val nextStart: Instant?)

    fun subscriptions(): List<TeamSubscription> = if (Prefs.notificationsEnabled) Prefs.subscriptions else emptyList()

    // ---------------------------------------------------------------- manual tracking ("Live verfolgen" in the game center)

    fun isManuallyTracked(gameId: String) = gameId in Prefs.getStringList(MANUAL_KEY)

    fun setManuallyTracked(ctx: Context, gameId: String, on: Boolean) {
        val list = Prefs.getStringList(MANUAL_KEY).toMutableList()
        if (on) { if (gameId !in list) list += gameId } else { list -= gameId; Notifier.cancelLive(ctx, gameId) }
        Prefs.putStringList(MANUAL_KEY, list)
        if (on) {
            ensureRunning(ctx)
            ch.rolfwalker.hockey.core.AppState.scope.launchIO { runCatching { scheduleAlarms(ctx) } }
        }
    }

    // ---------------------------------------------------------------- lifecycle

    fun onAppStart(ctx: Context) {
        schedulePeriodic(ctx)
        ch.rolfwalker.hockey.core.AppState.scope.launchIO {
            val r = runCatching { poll(ctx) }.getOrNull()
            scheduleAlarms(ctx)
            if (r?.active == true) ensureRunning(ctx)
        }
    }

    fun schedulePeriodic(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<PollWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("poll", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Starts the foreground live service (allowed from the app, an exact alarm or with battery optimisation off). */
    fun ensureRunning(ctx: Context) {
        if (subscriptions().isEmpty() && Prefs.getStringList(MANUAL_KEY).isEmpty()) return
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, LiveService::class.java)) }
            .onFailure { Log.w(TAG, "live service not started: ${it.message}") }
    }

    fun stopAll(ctx: Context) {
        ctx.stopService(Intent(ctx, LiveService::class.java))
        cancelAlarm(ctx)
        Prefs.putStringList(MANUAL_KEY, emptyList())
    }

    // ---------------------------------------------------------------- alarms

    private fun alarmIntent(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun cancelAlarm(ctx: Context) = ctx.getSystemService(AlarmManager::class.java).cancel(alarmIntent(ctx))

    /** One alarm, 35 min before the next face-off of any followed team. */
    suspend fun scheduleAlarms(ctx: Context) {
        val subs = subscriptions()
        val manual = Prefs.getStringList(MANUAL_KEY)
        if (subs.isEmpty() && manual.isEmpty()) { cancelAlarm(ctx); return }
        val now = Instant.now()
        val teamGames = subs.map { it.teamId }.distinct().mapNotNull { t ->
            runCatching { Api.fetch("api/games/next", ListSerializer(Game.serializer()), mapOf("team" to t, "limit" to "3")) }.getOrNull()
        }.flatten()
        val manualGames = manual.mapNotNull { id -> runCatching { Api.fetch("api/games/$id", GameDetail.serializer()).game }.getOrNull() }
        val next = (teamGames + manualGames).mapNotNull { it.startInstant }.map { it.minusSeconds(35 * 60) }.filter { it.isAfter(now) }.minOrNull() ?: return
        val am = ctx.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), alarmIntent(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), alarmIntent(ctx))
        Log.i(TAG, "next alarm ${Fmt.dateTime(next)} exact=$exact")
    }

    // ---------------------------------------------------------------- polling

    private fun stateKey(id: String) = "track-$id"
    private fun loadState(id: String) = Prefs.getString(stateKey(id))?.let { runCatching { ApiJson.decodeFromString(GameState.serializer(), it) }.getOrNull() }
    private fun saveState(id: String, s: GameState?) = Prefs.putString(stateKey(id), s?.let { ApiJson.encodeToString(GameState.serializer(), it) })
    private fun trackedIds(): List<String> = Prefs.getStringList("tracked-ids")
    private fun setTrackedIds(v: List<String>) = Prefs.putStringList("tracked-ids", v)

    /** One round: find relevant games, diff their events against the stored state, notify. */
    suspend fun poll(ctx: Context): PollResult {
        val subs = subscriptions()
        val manual = Prefs.getStringList(MANUAL_KEY)
        if (subs.isEmpty() && manual.isEmpty()) return PollResult(false, emptyList(), null)
        val now = Instant.now()

        // Candidate games: the followed teams' next games that are live or start within 35 min, games still being tracked, manual ones.
        val upcoming = subs.map { it.teamId }.distinct().flatMap { t ->
            runCatching { Api.fetch("api/games/next", ListSerializer(Game.serializer()), mapOf("team" to t, "limit" to "2")) }.getOrNull().orEmpty()
        }.distinctBy { it.id }
        val nextStart = upcoming.filter { !it.isLive }.mapNotNull { it.startInstant }.filter { it.isAfter(now) }.minOrNull()
        val soon = upcoming.filter { g -> g.isLive || g.startInstant?.let { Duration.between(now, it).toMinutes() in -240..35 } == true }
        val ids = (soon.map { it.id } + trackedIds() + manual).distinct()

        val live = mutableListOf<Pair<GameDetail, String?>>()
        val stillTracked = mutableListOf<String>()
        var anyRunning = false
        for (id in ids) {
            val d = runCatching { Api.fetch("api/games/$id", GameDetail.serializer()) }.getOrNull() ?: continue
            val g = d.game
            val followers = subs.filter { it.teamId == g.homeTeamId || it.teamId == g.awayTeamId }
            val isManual = id in manual
            if (followers.isEmpty() && !isManual) { saveState(id, null); continue }
            Logos.get(g.homeTeamId); Logos.get(g.awayTeamId)
            process(ctx, d, followers, now)

            val perspective = followers.firstOrNull { it.teamId == Prefs.favoriteTeamId }?.teamId ?: followers.firstOrNull()?.teamId
            val wantsLive = isManual || followers.any { it.prefs.liveActivity }
            when {
                g.status == Status.FINISHED || g.status == Status.CANCELLED || g.status == Status.POSTPONED -> {
                    if (wantsLive && g.status == Status.FINISHED && loadState(id)?.sent?.contains("live-final") != true) {
                        Notifier.postLive(ctx, d, perspective)
                        saveState(id, (loadState(id) ?: GameState(g.status)).let { it.copy(sent = it.sent + "live-final") })
                    }
                    if (isManual) Prefs.putStringList(MANUAL_KEY, Prefs.getStringList(MANUAL_KEY) - id)
                    // keep the state a few hours so a late poll does not re-notify, then forget it
                    if (Duration.between(Instant.ofEpochMilli(loadState(id)?.updatedAt ?: 0), now).toHours() < 6) stillTracked += id else saveState(id, null)
                }
                else -> {
                    stillTracked += id
                    val near = g.isLive || g.status == Status.PREGAME || g.startInstant?.let { Duration.between(now, it).toMinutes() <= 35 } == true
                    if (near) anyRunning = true
                    if (wantsLive && (g.isLive || g.status == Status.PREGAME || g.startInstant?.let { Duration.between(now, it).toMinutes() <= 35 } == true)) {
                        live += d to perspective
                    }
                }
            }
        }
        setTrackedIds(stillTracked)
        // Keep polling only while a game is live or about to start; far-away games are picked up by the alarm.
        return PollResult(anyRunning || live.isNotEmpty(), live, nextStart)
    }

    private fun prefFor(followers: List<TeamSubscription>, pick: (NotificationPrefs) -> Boolean): TeamSubscription? =
        followers.sortedByDescending { it.teamId == Prefs.favoriteTeamId }.firstOrNull { pick(it.prefs) }

    private fun process(ctx: Context, d: GameDetail, followers: List<TeamSubscription>, now: Instant) {
        val g = d.game
        val prev = loadState(g.id)
        val sent = prev?.sent.orEmpty().toMutableSet()
        val seen = prev?.seen.orEmpty().toMutableSet()
        val first = prev == null
        val abbr = "${g.home.abbreviation} – ${g.away.abbreviation}"
        val score = "${g.home.abbreviation} ${g.homeScore ?: 0}:${g.awayScore ?: 0} ${g.away.abbreviation}"

        fun once(key: String, block: () -> Unit) { if (sent.add(key)) block() }

        // 30 min before face-off
        val start = g.startInstant
        if (g.status == Status.SCHEDULED && start != null && Duration.between(now, start).toMinutes() in 0..35) {
            prefFor(followers) { it.gameSoon }?.let { s ->
                once("soon") { Notifier.alert(ctx, "${g.id}-soon", Notifier.CH_GAME, "Gleich geht's los: $abbr", "Anpfiff um ${g.timeText ?: "–"}" + (g.arena?.let { " · $it" } ?: ""), g.id, g.opponent(s.teamId).id) }
            }
        }
        // Lineup published
        if (d.lineup != null && (d.lineup.home.isNotEmpty() || d.lineup.away.isNotEmpty()) && !g.isLive && g.status != Status.FINISHED) {
            prefFor(followers) { it.lineup }?.let { s ->
                once("lineup") { Notifier.alert(ctx, "${g.id}-lineup", Notifier.CH_GAME, "Aufstellung: $abbr", "Die Aufstellungen sind da.", g.id, s.teamId, tab = "lineup") }
            }
        }
        // Face-off (not on the very first look at a game that has been running for a while)
        val started = g.isLive || g.status == Status.FINISHED
        if (started && (prev == null || !(Status.isLive(prev.status) || prev.status == Status.FINISHED))) {
            val fresh = !first || (start != null && Duration.between(start, now).toMinutes() < 15)
            prefFor(followers) { it.gameStart }?.let { s ->
                if (fresh && g.status != Status.FINISHED) once("start") { Notifier.alert(ctx, "${g.id}-start", Notifier.CH_GAME, "Anpfiff: $abbr", "Das Spiel hat begonnen." + (g.arena?.let { " $it" } ?: ""), g.id, g.opponent(s.teamId).id) }
            }
        }

        // New events (on the first look everything already there counts as seen)
        val newEvents = d.events.filter { it.id !in seen }
        newEvents.forEach { seen += it.id }
        if (!first) newEvents.sortedBy { it.ordinal }.forEach { e -> event(ctx, d, e, followers, ::once) }

        // Intermission without a period_end event
        if (!first && g.status == Status.INTERMISSION && prev?.status != Status.INTERMISSION) {
            val p = g.currentPeriod ?: 0
            prefFor(followers) { it.periodEnd }?.let {
                once("period-$p") { Notifier.alert(ctx, "${g.id}-period-$p", Notifier.CH_GAME, "Ende ${Fmt.periodLabel(p)}", score, g.id, it.teamId) }
            }
        }
        // Final
        if (g.status == Status.FINISHED && prev?.status != Status.FINISHED && !(first && start != null && Duration.between(start, now).toHours() > 4)) {
            prefFor(followers) { it.gameEnd }?.let { s ->
                once("end") {
                    val code = GameResult.code(g, s.teamId)
                    val verdict = when { code == null -> ""; GameResult.isWin(code) -> "Sieg für ${if (g.isHome(s.teamId)) g.home.abbreviation else g.away.abbreviation}. "; else -> "Niederlage für ${if (g.isHome(s.teamId)) g.home.abbreviation else g.away.abbreviation}. " }
                    val periods = g.periodScores.joinToString(" · ") { "${it.home}:${it.away}" }
                    Notifier.alert(ctx, "${g.id}-end", Notifier.CH_GAME, "Schluss: $score${Fmt.decisionSuffix(g.decision)}", verdict + periods, g.id, s.teamId)
                }
            }
        }
        saveState(g.id, GameState(g.status, seen.toList().takeLast(400), sent.toList()))
    }

    private fun event(ctx: Context, d: GameDetail, e: GameEvent, followers: List<TeamSubscription>, once: (String, () -> Unit) -> Unit) {
        val g = d.game
        when (e.type) {
            EventType.GOAL -> {
                // goalFor for followers of the scoring team, goalAgainst for the others
                val forSub = followers.filter { it.teamId == e.teamId }.firstOrNull { it.prefs.goalFor }
                val againstSub = followers.filter { it.teamId != e.teamId }.firstOrNull { it.prefs.goalAgainst }
                val s = forSub ?: againstSub ?: return
                val scorer = if (e.teamId == g.homeTeamId) g.home else g.away
                val sc = if (e.homeScore != null && e.awayScore != null) "${g.home.abbreviation} ${e.homeScore}:${e.awayScore} ${g.away.abbreviation}" else ""
                val title = if (s == forSub) "Tor für ${scorer.abbreviation}! $sc" else "Gegentor – ${scorer.abbreviation} trifft. $sc"
                val tags = e.tags.mapNotNull { when (it) { "PP1", "PP2", "PP" -> "Powerplay"; "SH1", "SH2", "SH" -> "Unterzahl"; "EN" -> "leeres Tor"; "PS" -> "Penalty"; else -> null } }
                val body = listOfNotNull(
                    e.player,
                    e.assists.takeIf { it.isNotEmpty() }?.let { "Assists: ${it.joinToString(", ")}" },
                    tags.takeIf { it.isNotEmpty() }?.joinToString(", "),
                    Fmt.splitGameTime(e.timeSeconds)?.let { (p, c) -> "${Fmt.periodLabel(p)} $c" } ?: e.time,
                ).joinToString(" · ")
                once("goal-${e.id}") { Notifier.alert(ctx, "${g.id}-goal-${e.id}", if (s == forSub) GoalSound.channel(ctx) else Notifier.CH_GOALS_AGAINST, title, body, g.id, scorer.id) }
            }
            EventType.PERIOD_END -> {
                val p = e.period ?: return
                if (p >= 3) return // the final is its own notification
                prefFor(followers) { it.periodEnd }?.let { s ->
                    val sc = if (e.homeScore != null && e.awayScore != null) "${g.home.abbreviation} ${e.homeScore}:${e.awayScore} ${g.away.abbreviation}" else "${g.home.abbreviation} ${g.homeScore ?: 0}:${g.awayScore ?: 0} ${g.away.abbreviation}"
                    once("period-$p") { Notifier.alert(ctx, "${g.id}-period-$p", Notifier.CH_GAME, "Ende ${Fmt.periodLabel(p)}", sc, g.id, s.teamId) }
                }
            }
            else -> {}
        }
    }

    /** Local test notification (there is no server push on Android). */
    fun sendTest(ctx: Context) {
        Notifier.alert(ctx, "test-${System.currentTimeMillis()}", GoalSound.channel(ctx), "Testbenachrichtigung", "So sieht eine Tor-Meldung aus. Benachrichtigungen funktionieren.", "test", Prefs.favoriteTeamId)
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchIO(block: suspend () -> Unit) =
    launch(kotlinx.coroutines.Dispatchers.IO) { block() }
