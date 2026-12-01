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
import ch.rolfwalker.hockey.core.Logos
import ch.rolfwalker.hockey.core.Prefs
import ch.rolfwalker.hockey.core.Status
import ch.rolfwalker.hockey.core.WGame
import ch.rolfwalker.hockey.core.WGameRow
import ch.rolfwalker.hockey.core.WidgetVM
import ch.rolfwalker.hockey.ui.MainActivity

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

object Widgets {
    private fun all(): List<HockeyWidget> = listOf(
        GamedayWidget(), NextGameWidget(), LiveWidget(), LastGameWidget(), StandingsWidget(), ScheduleWidget(), DashboardWidget(),
        GamedayWideWidget(), NextGameWideWidget(), LiveWideWidget(), LastGameWideWidget(), StandingsWideWidget(),
    )

    suspend fun updateAll(ctx: Context) {
        all().forEach { runCatching { it.updateAll(ctx) } }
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
}

// ---------------------------------------------------------------- widget

open class HockeyWidget(private val type: String, private val wideLayout: Boolean = false) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        HockeyApp.ensureInit(context)
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val teamId = Widgets.teamFor(appWidgetId)
        val cacheKey = "widget-vm-$teamId-$type"
        val loggedIn = Prefs.deviceToken != null
        val vm: WidgetVM? = if (!loggedIn) null else runCatching { Api.widget(teamId, type) }
            .onSuccess { Prefs.putString(cacheKey, ApiJson.encodeToString(WidgetVM.serializer(), it)) }
            .getOrNull() ?: Prefs.getString(cacheKey)?.let { runCatching { ApiJson.decodeFromString(WidgetVM.serializer(), it) }.getOrNull() }
        // logos as bitmaps (widgets cannot load remote images)
        val logoIds = buildSet {
            add(teamId)
            vm?.game?.let { add(it.home.id); add(it.away.id) }
            vm?.games?.forEach { add(it.opp.id) }
            if (type == "standings") vm?.standings?.forEach { add(it.teamId) }
        }
        val logos = logoIds.associateWith { Logos.get(it) }

        provideContent {
            Box(
                GlanceModifier.fillMaxSize().background(WC.bg).cornerRadius(20.dp).padding(12.dp)
                    .clickable(actionStartActivity(openIntent(context, vm?.game?.id))),
            ) {
                when {
                    !loggedIn -> Message("Hockey", "In der App anmelden, um das Widget zu sehen.")
                    vm == null -> Message("Hockey", "Keine Verbindung. Wird automatisch aktualisiert.")
                    else -> Content(vm, logos)
                }
            }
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
            else -> GameCard(vm, logos, wide, large)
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

@Composable
private fun LogoImg(bmp: Bitmap?, size: Int) {
    if (bmp != null) Image(ImageProvider(bmp), null, GlanceModifier.size(size.dp))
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
private fun GameCard(vm: WidgetVM, logos: Map<String, Bitmap?>, wide: Boolean, large: Boolean) {
    val g = vm.game
    if (g == null) {
        Message(vm.team.abbr, when (vm.type) { "live" -> "Gerade kein Live-Spiel."; "last-game" -> "Noch kein Spiel gespielt."; else -> "Keine kommenden Spiele." })
        return
    }
    val (status, live) = statusLine(g)
    val started = g.status == Status.LIVE || g.status == Status.INTERMISSION || g.status == Status.FINISHED
    val logo = if (wide) 44 else 32
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (live) Pill(if (g.status == Status.INTERMISSION) "PAUSE" else "LIVE", WC.live) else T(if (g.status == Status.FINISHED) "Resultat" else "Nächstes Spiel", 11.sp, WC.fg2)
            Spacer(GlanceModifier.defaultWeight())
            T(status, 11.sp, if (live) WC.live else WC.fg2, bold = live)
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                LogoImg(logos[g.home.id], logo)
                T(g.home.abbr, 12.sp, bold = true)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (started && g.home.score != null && g.away.score != null) T("${g.home.score}:${g.away.score}", if (wide) 34.sp else 26.sp, if (live) WC.live else WC.fg, bold = true)
                else T(g.time ?: "vs", if (wide) 22.sp else 18.sp, bold = true)
                if (started && g.home.shots != null && g.away.shots != null && wide) T("Schüsse ${g.home.shots}:${g.away.shots}", 10.sp, WC.fg2)
            }
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                LogoImg(logos[g.away.id], logo)
                T(g.away.abbr, 12.sp, bold = true)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        val footer = when {
            live -> g.lastEvent?.let { e ->
                val what = if (e.type == "goal") "Tor ${e.team ?: ""}" else if (e.type == "penalty") "Strafe ${e.team ?: ""}" else e.type
                listOfNotNull(what, e.player, e.score, e.time).joinToString(" · ")
            } ?: g.periods?.joinToString(" · ") { "${it.getOrNull(0) ?: 0}:${it.getOrNull(1) ?: 0}" }
            g.status == Status.FINISHED -> g.periods?.joinToString(" · ") { "${it.getOrNull(0) ?: 0}:${it.getOrNull(1) ?: 0}" }
            else -> Fmt.parseISO(g.startAt)?.let { Fmt.countdownCoarse(it) }?.let { c -> if (wide) "$c · ${if (g.isHome) "Heim" else "Auswärts"}" else c }
        }
        footer?.let { T(it, 11.sp, if (!started) WC.accent else WC.fg2, align = TextAlign.Center, modifier = GlanceModifier.fillMaxWidth(), maxLines = if (large) 2 else 1) }
        if (large) {
            g.arena?.let { T(it, 10.sp, WC.fg2, align = TextAlign.Center, modifier = GlanceModifier.fillMaxWidth()) }
            if (vm.form.isNotEmpty()) { Spacer(GlanceModifier.height(6.dp)); Form(vm.form) }
        }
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
                    LogoImg(logos[g.home.id], 30); Spacer(GlanceModifier.width(4.dp)); T(g.home.abbr, 11.sp, bold = true)
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        val started = g.home.score != null && g.status != Status.SCHEDULED && g.status != Status.PREGAME
                        T(if (started) "${g.home.score}:${g.away.score}" else (g.time ?: "vs"), 16.sp, if (live) WC.live else WC.fg, bold = true, align = TextAlign.Center)
                        T(status, 9.sp, if (live) WC.live else WC.fg2, align = TextAlign.Center)
                    }
                    T(g.away.abbr, 11.sp, bold = true); Spacer(GlanceModifier.width(4.dp)); LogoImg(logos[g.away.id], 30)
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
                LogoImg(logos[g.home.id], 20); Spacer(GlanceModifier.defaultWeight())
                T(if (g.home.score != null && g.status != Status.SCHEDULED) "${g.home.score}:${g.away.score}" else status, 12.sp, if (live) WC.live else WC.fg, bold = true)
                Spacer(GlanceModifier.defaultWeight()); LogoImg(logos[g.away.id], 20)
            }
        }
    }
}

// ---------------------------------------------------------------- 4 × 2 layouts (large logos, everything side by side)

@Composable
private fun TeamColumn(side: ch.rolfwalker.hockey.core.WSide, bmp: Bitmap?, modifier: GlanceModifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        LogoImg(bmp, 64)
        Spacer(GlanceModifier.height(4.dp))
        T(side.abbr, 14.sp, bold = true, align = TextAlign.Center)
        T(side.name, 10.sp, WC.fg2, align = TextAlign.Center)
    }
}

@Composable
private fun GameCardWide(vm: WidgetVM, logos: Map<String, Bitmap?>) {
    val g = vm.game
    if (g == null) {
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            LogoImg(logos[vm.team.id], 60)
            Spacer(GlanceModifier.width(14.dp))
            Column(GlanceModifier.defaultWeight()) {
                T(vm.team.name, 14.sp, bold = true)
                T(when (vm.type) { "live" -> "Gerade kein Live-Spiel."; "last-game" -> "Noch kein Spiel gespielt."; else -> "Keine kommenden Spiele." }, 11.sp, WC.fg2, maxLines = 2)
            }
        }
        return
    }
    val (status, live) = statusLine(g)
    val started = g.status == Status.LIVE || g.status == Status.INTERMISSION || g.status == Status.FINISHED
    val footer = when {
        live -> g.lastEvent?.let { e ->
            val what = if (e.type == "goal") "Tor ${e.team ?: ""}" else if (e.type == "penalty") "Strafe ${e.team ?: ""}" else e.type
            listOfNotNull(what, e.player, e.time).joinToString(" · ")
        } ?: g.periods?.joinToString(" · ") { "${it.getOrNull(0) ?: 0}:${it.getOrNull(1) ?: 0}" }
        g.status == Status.FINISHED -> g.periods?.joinToString(" · ") { "${it.getOrNull(0) ?: 0}:${it.getOrNull(1) ?: 0}" }
        else -> Fmt.parseISO(g.startAt)?.let { Fmt.countdownCoarse(it) }
    }
    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        TeamColumn(g.home, logos[g.home.id], GlanceModifier.defaultWeight())
        Column(GlanceModifier.width(124.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            if (live) Pill(if (g.status == Status.INTERMISSION) "PAUSE" else "LIVE", WC.live)
            else T(if (g.status == Status.FINISHED) "Resultat" else Fmt.dateShort(g.date), 11.sp, WC.fg2, align = TextAlign.Center)
            Spacer(GlanceModifier.height(2.dp))
            if (started && g.home.score != null && g.away.score != null) T("${g.home.score}:${g.away.score}", 34.sp, if (live) WC.live else WC.fg, bold = true, align = TextAlign.Center)
            else T(g.time ?: "vs", 28.sp, bold = true, align = TextAlign.Center)
            T(if (live) status else if (g.status == Status.FINISHED) status + (g.home.shots?.let { " · Schüsse $it:${g.away.shots ?: "–"}" } ?: "") else if (g.isHome) "Heimspiel" else "Auswärtsspiel", 10.sp, if (live) WC.live else WC.fg2, align = TextAlign.Center)
            if (!footer.isNullOrBlank()) T(footer, 10.sp, if (!started) WC.accent else WC.fg2, align = TextAlign.Center, maxLines = 2)
        }
        TeamColumn(g.away, logos[g.away.id], GlanceModifier.defaultWeight())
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
                    LogoImg(logos[r.teamId], 18); Spacer(GlanceModifier.width(6.dp))
                    T(r.abbr, 12.sp, bold = r.fav, modifier = GlanceModifier.defaultWeight())
                    T("${r.gp}", 11.sp, WC.fg2, modifier = GlanceModifier.width(26.dp), align = TextAlign.End)
                    T(if (r.gd > 0) "+${r.gd}" else "${r.gd}", 11.sp, WC.fg2, modifier = GlanceModifier.width(34.dp), align = TextAlign.End)
                    T("${r.pts}", 12.sp, bold = true, modifier = GlanceModifier.width(32.dp), align = TextAlign.End)
                }
            }
        }
    }
}
