package ch.rolfwalker.hockey.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as GColor
import ch.rolfwalker.hockey.HockeyApp
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.ApiJson
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.Game
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.Logos
import ch.rolfwalker.hockey.core.Prefs
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.WGame
import ch.rolfwalker.hockey.core.WGameRow
import ch.rolfwalker.hockey.core.WTeam
import ch.rolfwalker.hockey.core.WidgetVM
import ch.rolfwalker.hockey.ui.MainActivity
import kotlinx.serialization.builtins.ListSerializer
import java.time.Instant

// ---------------------------------------------------------------- receivers (one per widget kind, like the iOS widget bundle)

// Each kind has its own GlanceAppWidget class: Glance finds the placed widgets of a kind by that class.
class GamedayWidget : HockeyWidget("gameday")
class NextGameWidget : HockeyWidget("next-game")
class LiveWidget : HockeyWidget("live")
class LastGameWidget : HockeyWidget("last-game")
class StandingsWidget : HockeyWidget("standings")
class ScheduleWidget : HockeyWidget("next-games", wideLayout = true)
class DashboardWidget : HockeyWidget("dashboard", wideLayout = true)
// 4 × 2 variants with large logos
class GamedayWideWidget : HockeyWidget("gameday", wideLayout = true)
class NextGameWideWidget : HockeyWidget("next-game", wideLayout = true)
class LiveWideWidget : HockeyWidget("live", wideLayout = true)
class LastGameWideWidget : HockeyWidget("last-game", wideLayout = true)
class StandingsWideWidget : HockeyWidget("standings", wideLayout = true)
// switches between recent results, next game, live and result by itself
class AutoWidget : HockeyWidget("auto")
class AutoWideWidget : HockeyWidget("auto", wideLayout = true)

class GamedayWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = GamedayWidget() }
class NextGameWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NextGameWidget() }
class LiveWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LiveWidget() }
class LastGameWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LastGameWidget() }
class StandingsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StandingsWidget() }
class ScheduleWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ScheduleWidget() }
class DashboardWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DashboardWidget() }
class GamedayWideWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = GamedayWideWidget() }
class NextGameWideWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NextGameWideWidget() }
class LiveWideWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LiveWideWidget() }
class LastGameWideWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LastGameWideWidget() }
class StandingsWideWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StandingsWideWidget() }
class AutoWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = AutoWidget() }
class AutoWideWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = AutoWideWidget() }

object Widgets {
    private fun all(): List<HockeyWidget> = listOf(
        GamedayWidget(), NextGameWidget(), LiveWidget(), LastGameWidget(), StandingsWidget(), ScheduleWidget(), DashboardWidget(),
        GamedayWideWidget(), NextGameWideWidget(), LiveWideWidget(), LastGameWideWidget(), StandingsWideWidget(),
        AutoWidget(), AutoWideWidget(),
    )

    suspend fun updateAll(ctx: Context) {
        all().forEach { runCatching { it.updateAll(ctx) } }
    }

    suspend fun updateAuto(ctx: Context) {
        listOf(AutoWidget(), AutoWideWidget()).forEach { runCatching { it.updateAll(ctx) } }
    }

    fun teamKey(appWidgetId: Int) = "widget-team-$appWidgetId"
    fun teamFor(appWidgetId: Int) = Prefs.getString(teamKey(appWidgetId)) ?: Prefs.favoriteTeamId
}

// ---------------------------------------------------------------- colours (light / dark)

private object WC {
    val bg = ColorProvider(Color(0xFFFFFFFF), Color(0xFF141A26))
    val fg = ColorProvider(Color(0xFF0B1020), Color(0xFFF2F4F8))
    val fg2 = ColorProvider(Color(0xFF5B6475), Color(0xFFA3ABBB))
    val panel = ColorProvider(Color(0x120B1020), Color(0x14FFFFFF))
    val accent = ColorProvider(Color(0xFF2F5BD3), Color(0xFF7AA7FF))
    val live = ColorProvider(Color(0xFFE5322D), Color(0xFFFF5A54))
    val win = ColorProvider(Color(0xFF1F9D55), Color(0xFF4CD68A))
    val loss = ColorProvider(Color(0xFFD6403F), Color(0xFFFF7B79))
    val warn = ColorProvider(Color(0xFFB7791F), Color(0xFFF6C454))
    val white = ColorProvider(Color.White, Color.White)
    val none = ColorProvider(Color.Transparent, Color.Transparent)
}

// ---------------------------------------------------------------- widget

open class HockeyWidget(private val type: String, private val wideLayout: Boolean = false) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        HockeyApp.ensureInit(context)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val teamId = Widgets.teamFor(appWidgetId)
        val loggedIn = Prefs.deviceToken != null
        var recent = false
        val vm: WidgetVM? = when {
            !loggedIn -> null
            type == "live" -> load(teamId, type).let { live ->
                // the server flags the game as live only after SIHF delivers it: use the clock until then
                if (live?.game != null) live else load(teamId, "next-game")?.takeIf { Auto.runningByClock(it.game) }
                    ?.let { it.copy(type = "live", game = it.game?.let(Auto::asLive)) } ?: live
            }
            type != "auto" -> load(teamId, type)
            else -> {
                val next = load(teamId, "next-game")
                val last = load(teamId, "last-game")
                if (next == null || last == null) null else {
                    val now = Instant.now()
                    val phase = Auto.decide(now, next.game, last.game)
                    Auto.schedule(context, appWidgetId, Auto.nextCheck(now, phase, next.game, last.game))
                    when (phase) {
                        AutoPhase.LIVE -> if (Auto.runningByClock(next.game, now)) next.copy(game = next.game?.let(Auto::asLive)) else next
                        AutoPhase.NEXT -> next
                        AutoPhase.RESULT -> last
                        AutoPhase.RECENT -> {
                            recent = true
                            next.copy(games = recentGames(teamId))
                        }
                    }
                }
            }
        }
        // logos as bitmaps (widgets cannot load remote images)
        val logoIds = buildSet {
            add(teamId)
            vm?.game?.let { add(it.home.id); add(it.away.id) }
            vm?.games?.forEach { add(it.opp.id) }
            if (type == "standings") vm?.standings?.forEach { add(it.teamId) }
        }
        val logos = logoIds.associateWith { Logos.get(it) }

        val smallGameCard = !wideLayout && type in setOf("gameday", "next-game", "live", "last-game", "auto")
        provideContent {
            val padding = if (smallGameCard && LocalSize.current.height < 160.dp) 8.dp else 12.dp
            Box(
                GlanceModifier.fillMaxSize().background(WC.bg).cornerRadius(20.dp).padding(padding)
                    .clickable(actionStartActivity(openIntent(context, vm?.game?.id?.takeUnless { recent }))),
            ) {
                when {
                    !loggedIn -> Message("Hockey", "In der App anmelden, um das Widget zu sehen.")
                    vm == null -> Message("Hockey", "Keine Verbindung. Wird automatisch aktualisiert.")
                    recent -> Recent(vm, logos, wideLayout)
                    else -> Content(vm, logos)
                }
            }
        }
    }

    /** Fresh view model, or the last good one when offline. */
    private suspend fun load(teamId: String, type: String): WidgetVM? {
        val key = "widget-vm-$teamId-$type"
        return runCatching { Api.widget(teamId, type) }
            .onSuccess { Prefs.putString(key, ApiJson.encodeToString(WidgetVM.serializer(), it)) }
            .getOrNull() ?: Prefs.getString(key)?.let { runCatching { ApiJson.decodeFromString(WidgetVM.serializer(), it) }.getOrNull() }
    }

    /** Latest finished games, newest first. */
    private suspend fun recentGames(teamId: String): List<WGameRow> {
        val key = "widget-recent-$teamId"
        val serializer = ListSerializer(Game.serializer())
        val games = runCatching { Api.fetch("api/games/previous", serializer, mapOf("team" to teamId, "limit" to "4")) }
            .onSuccess { Prefs.putString(key, ApiJson.encodeToString(serializer, it)) }
            .getOrNull() ?: Prefs.getString(key)?.let { runCatching { ApiJson.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()
        return games.sortedByDescending { it.date }.map { g ->
            val home = g.isHome(teamId)
            val opp = g.opponent(teamId)
            val my = if (home) g.homeScore else g.awayScore
            val their = if (home) g.awayScore else g.homeScore
            WGameRow(
                id = g.id, date = g.date, time = g.time, isHome = home,
                opp = WTeam(id = opp.id, abbr = opp.abbreviation, name = opp.name),
                score = if (my != null && their != null) "$my:$their" else null,
                result = GameResult.code(g, teamId), status = g.status,
            )
        }
    }

    private fun openIntent(ctx: Context, gameId: String?): Intent =
        if (gameId != null) Intent(Intent.ACTION_VIEW, Uri.parse("hockey://game/$gameId"), ctx, MainActivity::class.java)
        else Intent(ctx, MainActivity::class.java)

    @Composable
    private fun Content(vm: WidgetVM, logos: Map<String, Bitmap?>) {
        val size = LocalSize.current
        val large = size.height >= 220.dp
        val wide = size.width >= 240.dp
        when {
            type == "standings" && wideLayout -> StandingsWide(vm, logos)
            type == "standings" -> Standings(vm, wide)
            type == "next-games" -> Schedule(vm, logos, wide)
            type == "dashboard" -> Dashboard(vm, logos, wide, large)
            wideLayout -> GameCardWide(vm, logos)
            else -> GameCard(vm, logos)
        }
    }
}

// ---------------------------------------------------------------- pieces

@Composable
private fun T(text: String, size: TextUnit = 12.sp, color: GColor = WC.fg, bold: Boolean = false, align: TextAlign = TextAlign.Start, modifier: GlanceModifier = GlanceModifier, maxLines: Int = 1) =
    Text(text, modifier, style = TextStyle(color = color, fontSize = size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align), maxLines = maxLines)

@Composable
private fun Message(title: String, text: String) {
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
        T(title, 14.sp, bold = true)
        Spacer(GlanceModifier.height(4.dp))
        T(text, 11.sp, WC.fg2, align = TextAlign.Center, maxLines = 3)
    }
}

/**
 * The logos are transparent. Each image view carries the card colour itself (light / dark), so the launcher recolours it
 * on a theme switch instead of relying on the card behind it (Pixel: some logos kept a white background in dark mode).
 * [bg] = WC.none where the logo sits on a tinted row (set explicitly: launchers reuse views and would keep an old background).
 */
@Composable
private fun LogoImg(bmp: Bitmap?, size: Int, bg: GColor = WC.bg) {
    if (bmp != null) Image(ImageProvider(bmp), null, GlanceModifier.size(size.dp).background(bg))
    else Box(GlanceModifier.size(size.dp).background(WC.panel).cornerRadius((size / 2).dp)) {}
}

@Composable
private fun Pill(text: String, color: GColor) {
    Box(GlanceModifier.background(color).cornerRadius(10.dp).padding(horizontal = 7.dp, vertical = 2.dp)) { T(text, 10.sp, WC.white, bold = true) }
}

private fun statusLine(g: WGame): Pair<String, Boolean> = when (g.status) {
    Status.LIVE -> listOfNotNull(g.period, g.clock).joinToString(" · ").ifEmpty { "Live" } to true
    Status.INTERMISSION -> "Pause" to true
    Status.FINISHED -> "Ende" + Fmt.decisionSuffix(g.decision) to false
    Status.POSTPONED -> "Verschoben" to false
    Status.CANCELLED -> "Abgesagt" to false
    else -> "${Fmt.dateShort(g.date)}${g.time?.let { ", $it" } ?: ""}" to false
}

@Composable
private fun CardTitle(g: WGame, live: Boolean, size: TextUnit) {
    if (live) Box(GlanceModifier.background(WC.live).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 2.dp)) {
        T(if (g.status == Status.INTERMISSION) "PAUSE" else "LIVE", (size.value - 3).sp, WC.white, bold = true)
    }
    else T(if (g.status == Status.FINISHED) "Resultat" else "Nächstes Spiel", size, bold = true)
}

private fun periodsLine(g: WGame) = g.periods?.joinToString(" · ") { "${it.getOrNull(0) ?: 0}:${it.getOrNull(1) ?: 0}" }

/** The server sends the short period label ("2.", "OT", "SO"). */
private fun periodName(short: String?): String? = when {
    short.isNullOrBlank() -> null
    short == "SO" -> "Penaltyschiessen"
    short == "OT" -> "Verlängerung"
    short.startsWith("OT") -> "${short.removePrefix("OT")}. Verlängerung"
    short.endsWith(".") -> "$short Drittel"
    else -> short
}

/** Readable text for the last event; null when the type has nothing sensible to say. */
private fun goalLine(g: WGame): String? = g.lastEvent?.let { e ->
    val team = e.team?.let { " $it" } ?: ""
    when (e.type) {
        "goal" -> listOfNotNull("Tor$team", e.player, e.time).joinToString(" · ")
        "penalty" -> listOfNotNull("Strafe$team", e.player, e.time).joinToString(" · ")
        "period_end" -> periodName(e.period)?.let { "$it beendet" } ?: "Drittel beendet"
        "period_start" -> periodName(e.period)?.let { "$it gestartet" } ?: "Drittel gestartet"
        "game_start" -> "Spiel gestartet"
        "game_end" -> "Spiel beendet"
        "video_review" -> "Videobeweis"
        "goalie_change" -> listOfNotNull("Goalie-Wechsel$team", e.player).joinToString(" · ")
        "timeout" -> "Timeout$team"
        "shootout_attempt" -> listOfNotNull("Penaltyschiessen", e.player).joinToString(" · ")
        else -> null
    }
}

/** A logo that fills the space the layout gives it (the launcher's size reports differ between variants and are unreliable). */
@Composable
private fun FlexLogo(bmp: Bitmap?, pad: Int, modifier: GlanceModifier) {
    if (bmp != null) Image(ImageProvider(bmp), null, modifier.background(WC.bg).padding(pad.dp), contentScale = ContentScale.Fit)
    else Box(modifier.padding(pad.dp)) { Box(GlanceModifier.fillMaxSize().background(WC.panel).cornerRadius(24.dp)) {} }
}

/**
 * Running game: logo left, score between, logo right (all sizes).
 * Scorer / last event at the bottom. Nothing here depends on LocalSize: Glance builds one layout per reported size and
 * some launchers show a smaller one later on, so the logos take whatever height is left (weights) and the texts stay fixed.
 */
@Composable
private fun LiveCard(g: WGame, logos: Map<String, Bitmap?>, wide: Boolean) {
    val (status, _) = statusLine(g)
    val score = if (g.home.score != null && g.away.score != null) "${g.home.score}:${g.away.score}" else "0:0"
    val event = goalLine(g) ?: if (g.status == Status.INTERMISSION) "Pause" else if ((g.home.score ?: 0) + (g.away.score ?: 0) == 0) "Noch kein Tor" else "Spiel läuft"
    val shots = g.home.shots?.let { "Schüsse $it:${g.away.shots ?: "–"}" }
    Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CardTitle(g, true, if (wide) 18.sp else 14.sp)
            Spacer(GlanceModifier.defaultWeight())
            if (g.status != Status.INTERMISSION) T(status, if (wide) 15.sp else 12.sp, WC.live, bold = true)
        }
        // logo | score | logo in every size (the small widget only gets a narrower score column)
        Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            listOf(g.home, g.away).forEachIndexed { i, side ->
                if (i == 1) Column(GlanceModifier.width(if (wide) 124.dp else 84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T(score, if (wide) 50.sp else 36.sp, WC.live, bold = true, align = TextAlign.Center)
                    shots?.let { T(it, if (wide) 12.sp else 10.sp, WC.fg2, align = TextAlign.Center) }
                }
                Column(GlanceModifier.defaultWeight().fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    FlexLogo(logos[side.id], if (wide) 8 else 4, GlanceModifier.fillMaxWidth().defaultWeight())
                    T(side.abbr, if (wide) 18.sp else 14.sp, bold = true, align = TextAlign.Center)
                    Spacer(GlanceModifier.height(if (wide) 14.dp else 8.dp)) // lifts the abbreviation off the event banner
                }
            }
        }
        Spacer(GlanceModifier.height(3.dp))
        Box(GlanceModifier.fillMaxWidth().background(WC.panel).cornerRadius(10.dp).padding(horizontal = 6.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
            T(event, if (wide) 13.sp else 11.sp, bold = true, align = TextAlign.Center)
        }
    }
}

@Composable
private fun GameCard(vm: WidgetVM, logos: Map<String, Bitmap?>) {
    val g = vm.game
    if (g == null) {
        Message(vm.team.abbr, when (vm.type) { "live" -> "Gerade kein Live-Spiel."; "last-game" -> "Noch kein Spiel gespielt."; else -> "Keine kommenden Spiele." })
        return
    }
    if (Status.isLive(g.status)) { LiveCard(g, logos, wide = false); return }
    val (status, live) = statusLine(g)
    val started = g.status == Status.LIVE || g.status == Status.INTERMISSION || g.status == Status.FINISHED
    val size = LocalSize.current
    val tight = size.height < 190.dp
    val mini = size.height < 160.dp // 2 × 2 on small screens
    // as large as two logos side by side and the text rows allow
    val logo = if (mini) 42 else minOf((size.width.value.toInt() - 24) / 2 - 4, size.height.value.toInt() - 148).coerceIn(40, 88)
    Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        CardTitle(g, live, if (mini) 14.sp else if (tight) 15.sp else 18.sp)
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            listOf(g.home, g.away).forEach { side ->
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    LogoImg(logos[side.id], logo)
                    T(side.abbr, if (mini) 12.sp else if (tight) 14.sp else 17.sp, bold = true)
                }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        if (started && g.home.score != null && g.away.score != null) T("${g.home.score}:${g.away.score}", if (mini) 22.sp else if (tight) 28.sp else 36.sp, if (live) WC.live else WC.fg, bold = true)
        else T(g.time ?: "vs", if (mini) 20.sp else if (tight) 24.sp else 30.sp, bold = true)
        val off = g.status == Status.POSTPONED || g.status == Status.CANCELLED
        val first = if (live || off) status else if (g.status == Status.FINISHED) periodsLine(g) else Fmt.dateShort(g.date)
        val second = when {
            off -> Fmt.dateShort(g.date)
            g.status == Status.FINISHED -> Fmt.dateShort(g.date) + Fmt.decisionSuffix(g.decision)
            live -> null
            else -> Fmt.parseISO(g.startAt)?.let { Fmt.countdownCoarse(it) }
        }
        first?.let { T(it, if (mini) 11.sp else 12.sp, if (live) WC.live else WC.fg2, bold = live) }
        if (!tight) second?.let { T(it, 12.sp, if (started || off) WC.fg2 else WC.accent) }
    }
}

@Composable
private fun Form(form: List<String>, pip: Int = 16) {
    Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        form.takeLast(5).forEach { r ->
            val win = r.endsWith("W")
            val c = if (win) WC.win else if (r.startsWith("OT") || r.startsWith("SO")) WC.warn else WC.loss
            Box(GlanceModifier.size(pip.dp).background(c).cornerRadius((pip / 2).dp), contentAlignment = Alignment.Center) { T(if (win) "S" else "N", if (pip < 14) 7.sp else 9.sp, WC.white, bold = true) }
            Spacer(GlanceModifier.width(3.dp))
        }
    }
}

@Composable
private fun Standings(vm: WidgetVM, wide: Boolean) {
    // Scrollable list of the whole table (the host decides how much fits).
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth()) {
            T("Tabelle", 12.sp, bold = true)
            Spacer(GlanceModifier.defaultWeight())
            if (wide) T("Sp   TD   Pkt", 10.sp, WC.fg2)
        }
        Spacer(GlanceModifier.height(4.dp))
        LazyColumn(GlanceModifier.fillMaxSize()) {
            items(vm.standings, itemId = { it.rank.toLong() }) { r ->
                Column {
                    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp).let { if (r.fav) it.background(WC.panel).cornerRadius(6.dp) else it }, verticalAlignment = Alignment.CenterVertically) {
                        T("${r.rank}", 11.sp, WC.fg2, modifier = GlanceModifier.width(20.dp))
                        T(r.abbr, 12.sp, bold = r.fav, modifier = GlanceModifier.defaultWeight())
                        if (wide) { T("${r.gp}", 11.sp, WC.fg2, modifier = GlanceModifier.width(26.dp), align = TextAlign.End); T(if (r.gd > 0) "+${r.gd}" else "${r.gd}", 11.sp, WC.fg2, modifier = GlanceModifier.width(34.dp), align = TextAlign.End) }
                        T("${r.pts}", 12.sp, bold = true, modifier = GlanceModifier.width(30.dp), align = TextAlign.End)
                    }
                    if (r.breakAfter) Box(GlanceModifier.fillMaxWidth().height(1.dp).background(WC.fg2)) {}
                }
            }
        }
    }
}

@Composable
private fun GameLine(r: WGameRow, logos: Map<String, Bitmap?>, wide: Boolean) {
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        T(Fmt.dateShort(r.date), 10.sp, WC.fg2, modifier = GlanceModifier.width(if (wide) 64.dp else 52.dp))
        LogoImg(logos[r.opp.id], if (wide) 24 else 18)
        Spacer(GlanceModifier.width(6.dp))
        // name takes the remaining width and is cut with "…"; the result column has a fixed width so nothing collides
        T((if (r.isHome) "" else "@ ") + (if (wide) r.opp.name else r.opp.abbr), 12.sp, modifier = GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(6.dp))
        val live = Status.isLive(r.status)
        val right = r.score?.let { sc -> sc + (r.result?.let { if (it.endsWith("W")) " S" else " N" } ?: "") } ?: r.time ?: "–"
        T(
            right, 12.sp, if (live) WC.live else if (r.result?.endsWith("W") == true) WC.win else if (r.result != null) WC.loss else WC.fg,
            bold = r.score != null, align = TextAlign.End, modifier = GlanceModifier.width(52.dp),
        )
    }
}

@Composable
private fun Schedule(vm: WidgetVM, logos: Map<String, Bitmap?>, wide: Boolean) {
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LogoImg(logos[vm.team.id], if (wide) 26 else 18); Spacer(GlanceModifier.width(6.dp))
            T("Spielplan ${vm.team.abbr}", 12.sp, bold = true)
        }
        Spacer(GlanceModifier.height(4.dp))
        if (vm.games.isEmpty()) T("Keine Spiele angesetzt.", 11.sp, WC.fg2)
        LazyColumn(GlanceModifier.fillMaxSize()) {
            items(vm.games, itemId = { it.id.hashCode().toLong() }) { GameLine(it, logos, wide) }
        }
    }
}

@Composable
private fun Dashboard(vm: WidgetVM, logos: Map<String, Bitmap?>, wide: Boolean, large: Boolean) {
    if (!wide) { DashboardSmall(vm, logos); return }
    // 4 × 2: team block left, current/next game and the following games right
    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.width(96.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            LogoImg(logos[vm.team.id], 52)
            Spacer(GlanceModifier.height(4.dp))
            T(vm.team.abbr, 13.sp, bold = true, align = TextAlign.Center)
            T(listOfNotNull(vm.rank?.let { "Rang $it" }, vm.points?.let { "$it Pkt" }).joinToString(" · "), 10.sp, WC.fg2, align = TextAlign.Center)
            if (vm.form.isNotEmpty()) { Spacer(GlanceModifier.height(4.dp)); Form(vm.form, 12) }
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            vm.game?.let { g ->
                val (status, live) = statusLine(g)
                Row(GlanceModifier.fillMaxWidth().background(WC.panel).cornerRadius(12.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LogoImg(logos[g.home.id], 30, WC.none); Spacer(GlanceModifier.width(4.dp)); T(g.home.abbr, 11.sp, bold = true)
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        val started = g.home.score != null && g.status != Status.SCHEDULED && g.status != Status.PREGAME
                        T(if (started) "${g.home.score}:${g.away.score}" else (g.time ?: "vs"), 16.sp, if (live) WC.live else WC.fg, bold = true, align = TextAlign.Center)
                        T(status, 9.sp, if (live) WC.live else WC.fg2, align = TextAlign.Center)
                    }
                    T(g.away.abbr, 11.sp, bold = true); Spacer(GlanceModifier.width(4.dp)); LogoImg(logos[g.away.id], 30, WC.none)
                }
                Spacer(GlanceModifier.height(4.dp))
            }
            vm.games.filter { it.id != vm.game?.id }.take(3).forEach { GameLine(it, logos, true) }
        }
    }
}

@Composable
private fun DashboardSmall(vm: WidgetVM, logos: Map<String, Bitmap?>) {
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LogoImg(logos[vm.team.id], 28); Spacer(GlanceModifier.width(8.dp))
            Column(GlanceModifier.defaultWeight()) {
                T(vm.team.abbr, 13.sp, bold = true)
                T(listOfNotNull(vm.rank?.let { "Rang $it" }, vm.points?.let { "$it Pkt" }).joinToString(" · "), 11.sp, WC.fg2)
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        if (vm.form.isNotEmpty()) Form(vm.form)
        Spacer(GlanceModifier.height(6.dp))
        vm.game?.let { g ->
            val (status, live) = statusLine(g)
            Row(GlanceModifier.fillMaxWidth().background(WC.panel).cornerRadius(10.dp).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                LogoImg(logos[g.home.id], 20, WC.none); Spacer(GlanceModifier.defaultWeight())
                T(if (g.home.score != null && g.status != Status.SCHEDULED) "${g.home.score}:${g.away.score}" else status, 12.sp, if (live) WC.live else WC.fg, bold = true)
                Spacer(GlanceModifier.defaultWeight()); LogoImg(logos[g.away.id], 20, WC.none)
            }
        }
    }
}

// ---------------------------------------------------------------- "Automatisch" between games: the last results

@Composable
private fun Recent(vm: WidgetVM, logos: Map<String, Bitmap?>, wide: Boolean) {
    val size = LocalSize.current
    val tight = size.height < 180.dp
    val rows = vm.games.take(if (tight) 3 else 4)
    val logo = if (size.height < 160.dp) 22 else if (tight) 26 else 30
    val next = vm.game?.let { "${Fmt.dateShort(it.date)}${it.time?.let { t -> ", $t" } ?: ""}" }
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LogoImg(logos[vm.team.id], logo)
            Spacer(GlanceModifier.width(6.dp))
            T(if (wide) "Letzte Spiele" else "Resultate", if (tight) 14.sp else 17.sp, bold = true)
            if (wide) {
                Spacer(GlanceModifier.defaultWeight())
                next?.let { T("Nächstes: $it", 12.sp, WC.accent) }
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        if (rows.isEmpty()) T("Noch kein Spiel gespielt.", 12.sp, WC.fg2)
        rows.forEach { r ->
            val win = r.result?.let { GameResult.isWin(it) }
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                if (wide) T(Fmt.dateShort(r.date), 12.sp, WC.fg2, modifier = GlanceModifier.width(76.dp))
                LogoImg(logos[r.opp.id], logo)
                Spacer(GlanceModifier.width(6.dp))
                T((if (r.isHome) "" else "@ ") + (if (wide) r.opp.name else r.opp.abbr), if (tight) 12.sp else 14.sp, modifier = GlanceModifier.defaultWeight())
                T(
                    r.score ?: "–", if (tight) 14.sp else 17.sp, if (win == true) WC.win else if (win == false) WC.loss else WC.fg,
                    bold = true, align = TextAlign.End, modifier = GlanceModifier.width(44.dp),
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        if (!wide) next?.let { T("Nächstes: $it", 11.sp, WC.accent, align = TextAlign.Center, modifier = GlanceModifier.fillMaxWidth()) }
    }
}

// ---------------------------------------------------------------- 4 × 2 layouts (large logos, everything side by side)

@Composable
private fun TeamColumn(side: ch.rolfwalker.hockey.core.WSide, bmp: Bitmap?, logo: Int, modifier: GlanceModifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        LogoImg(bmp, logo)
        T(side.abbr, if (logo < 72) 16.sp else 22.sp, bold = true, align = TextAlign.Center)
    }
}

@Composable
private fun GameCardWide(vm: WidgetVM, logos: Map<String, Bitmap?>) {
    val g = vm.game
    if (g == null) {
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            LogoImg(logos[vm.team.id], 96)
            Spacer(GlanceModifier.width(16.dp))
            Column(GlanceModifier.defaultWeight()) {
                T(vm.team.name, 18.sp, bold = true, maxLines = 2)
                T(when (vm.type) { "live" -> "Gerade kein Live-Spiel."; "last-game" -> "Noch kein Spiel gespielt."; else -> "Keine kommenden Spiele." }, 13.sp, WC.fg2, maxLines = 2)
            }
        }
        return
    }
    if (Status.isLive(g.status)) { LiveCard(g, logos, wide = true); return }
    val (status, live) = statusLine(g)
    val started = g.status == Status.LIVE || g.status == Status.INTERMISSION || g.status == Status.FINISHED
    val size = LocalSize.current
    val tight = size.height < 180.dp
    val textRows = if (!tight) 100 else if (live) 88 else 74
    val logo = minOf((size.width.value.toInt() - 24 - 124) / 2, size.height.value.toInt() - textRows).coerceIn(48, 104)
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CardTitle(g, live, if (tight) 16.sp else 20.sp)
            Spacer(GlanceModifier.defaultWeight())
            val right = when (g.status) {
                Status.POSTPONED, Status.CANCELLED -> status
                Status.FINISHED -> Fmt.dateShort(g.date) + Fmt.decisionSuffix(g.decision)
                else -> if (live) status else Fmt.dateShort(g.date)
            }
            T(right, if (tight) 13.sp else 16.sp, if (live) WC.live else WC.fg2, bold = true)
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TeamColumn(g.home, logos[g.home.id], logo, GlanceModifier.defaultWeight())
            Column(GlanceModifier.width(124.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (started && g.home.score != null && g.away.score != null) T("${g.home.score}:${g.away.score}", if (tight) 36.sp else 46.sp, if (live) WC.live else WC.fg, bold = true, align = TextAlign.Center)
                else T(g.time ?: "vs", if (tight) 30.sp else 38.sp, bold = true, align = TextAlign.Center)
                val shots = g.home.shots?.let { "Schüsse $it:${g.away.shots ?: "–"}" }
                val first = if (live) shots else if (g.status == Status.FINISHED) periodsLine(g) else if (g.isHome) "Heimspiel" else "Auswärtsspiel"
                val off = g.status == Status.POSTPONED || g.status == Status.CANCELLED
                val second = if (live || off) null else if (g.status == Status.FINISHED) shots else Fmt.parseISO(g.startAt)?.let { Fmt.countdownCoarse(it) }
                first?.let { T(it, 12.sp, WC.fg2, align = TextAlign.Center) }
                second?.let { T(it, 12.sp, if (!started) WC.accent else WC.fg2, align = TextAlign.Center) }
            }
            TeamColumn(g.away, logos[g.away.id], logo, GlanceModifier.defaultWeight())
        }
        Spacer(GlanceModifier.defaultWeight())
        if (live) (goalLine(g) ?: periodsLine(g))?.let { T(it, 12.sp, WC.fg2, align = TextAlign.Center, modifier = GlanceModifier.fillMaxWidth()) }
    }
}

@Composable
private fun StandingsWide(vm: WidgetVM, logos: Map<String, Bitmap?>) {
    val rows = vm.standings
    val idx = rows.indexOfFirst { it.fav }.coerceAtLeast(0)
    val lo = maxOf(0, minOf(idx - 2, rows.size - 5)); val shown = rows.drop(lo).take(5)
    val me = rows.getOrNull(idx)
    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(GlanceModifier.width(96.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            LogoImg(logos[vm.team.id], 52)
            Spacer(GlanceModifier.height(4.dp))
            T(me?.let { "Rang ${it.rank}" } ?: vm.team.abbr, 13.sp, bold = true, align = TextAlign.Center)
            T(me?.let { "${it.pts} Pkt · ${it.gp} Sp" } ?: "", 10.sp, WC.fg2, align = TextAlign.Center)
            if (vm.form.isNotEmpty()) { Spacer(GlanceModifier.height(4.dp)); Form(vm.form, 12) }
        }
        Spacer(GlanceModifier.width(10.dp))
        Column(GlanceModifier.defaultWeight().fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.fillMaxWidth()) {
                T("Tabelle", 11.sp, WC.fg2, bold = true, modifier = GlanceModifier.defaultWeight())
                T("Sp", 10.sp, WC.fg2, modifier = GlanceModifier.width(26.dp), align = TextAlign.End)
                T("TD", 10.sp, WC.fg2, modifier = GlanceModifier.width(34.dp), align = TextAlign.End)
                T("Pkt", 10.sp, WC.fg2, modifier = GlanceModifier.width(32.dp), align = TextAlign.End)
            }
            shown.forEach { r ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 1.dp).let { if (r.fav) it.background(WC.panel).cornerRadius(6.dp) else it }, verticalAlignment = Alignment.CenterVertically) {
                    T("${r.rank}", 11.sp, WC.fg2, modifier = GlanceModifier.width(20.dp))
                    LogoImg(logos[r.teamId], 18, bg = if (r.fav) WC.none else WC.bg); Spacer(GlanceModifier.width(6.dp))
                    T(r.abbr, 12.sp, bold = r.fav, modifier = GlanceModifier.defaultWeight())
                    T("${r.gp}", 11.sp, WC.fg2, modifier = GlanceModifier.width(26.dp), align = TextAlign.End)
                    T(if (r.gd > 0) "+${r.gd}" else "${r.gd}", 11.sp, WC.fg2, modifier = GlanceModifier.width(34.dp), align = TextAlign.End)
                    T("${r.pts}", 12.sp, bold = true, modifier = GlanceModifier.width(32.dp), align = TextAlign.End)
                }
            }
        }
    }
}
