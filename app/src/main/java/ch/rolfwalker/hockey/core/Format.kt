package ch.rolfwalker.hockey.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Formatting helpers – port of src/lib/format.ts (Europe/Zurich, German, Swiss spelling, dd.mm.yyyy / hh:mm). */
object Fmt {
    val zurich: ZoneId = ZoneId.of("Europe/Zurich")
    val locale: Locale = Locale.forLanguageTag("de-CH")

    fun periodLabel(p: Int?, short: Boolean = false): String {
        if (p == null) return ""
        if (p == 99 || p == 5) return if (short) "SO" else "Penaltyschiessen"
        if (p >= 4) return if (short) (if (p == 4) "OT" else "OT${p - 3}") else (if (p == 4) "Verlängerung" else "${p - 3}. Verlängerung")
        return if (short) "$p." else "$p. Drittel"
    }

    /** Cumulative seconds → period + clock within period. */
    fun splitGameTime(total: Int?): Pair<Int, String>? {
        if (total == null) return null
        val period = min(total / 1200 + 1, 4 + max(0, total - 3600) / 1200)
        val within = total - (period - 1) * 1200
        return period to "%02d:%02d".format(within / 60, within % 60)
    }

    fun decisionSuffix(d: String?) = when (d) {
        "overtime" -> " n.V."
        "shootout" -> " n.P."
        else -> ""
    }

    fun parseISO(s: String?): Instant? = s?.let {
        runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() ?: runCatching { Instant.parse(it) }.getOrNull()
    }

    fun parseDay(s: String): LocalDate? = runCatching { LocalDate.parse(s) }.getOrNull()

    fun todayZurich(): String = LocalDate.now(zurich).toString()

    private fun f(p: String) = DateTimeFormatter.ofPattern(p, locale)

    /** "Di., 22.09." */
    fun dateShort(day: String): String = parseDay(day)?.format(f("EEE, dd.MM.")) ?: day

    /** "Dienstag, 22. September" */
    fun dateLong(day: String): String = parseDay(day)?.format(f("EEEE, d. MMMM")) ?: day

    /** "22.09.2026" */
    fun dateFull(day: String): String = parseDay(day)?.format(f("dd.MM.yyyy")) ?: day

    fun monthTitle(d: LocalDate): String = d.format(f("LLLL yyyy")).replaceFirstChar { it.uppercase() }

    fun time(i: Instant): String = ZonedDateTime.ofInstant(i, zurich).format(f("HH:mm"))

    fun dateTime(i: Instant): String = ZonedDateTime.ofInstant(i, zurich).format(f("dd.MM.yyyy HH:mm"))

    fun relative(iso: String?, now: Instant = Instant.now()): String {
        val date = parseISO(iso) ?: return "unbekannt"
        val diff = Duration.between(date, now).seconds
        return when {
            diff < 45 -> "gerade eben"
            diff < 3600 -> "vor ${(diff / 60.0).roundToInt()} Min."
            diff < 86400 -> "vor ${(diff / 3600.0).roundToInt()} Std."
            else -> "vor ${(diff / 86400.0).roundToInt()} Tagen"
        }
    }

    /** "in 2 T 3 Std 5 Min", "in 12 Min 07 s", "Gleich geht's los". */
    fun countdown(to: Instant, now: Instant = Instant.now()): String {
        val s = Duration.between(now, to).seconds
        if (s <= 0) return "Gleich geht's los"
        val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return when {
            d > 0 -> "in $d T $h Std $m Min"
            h > 0 -> "in $h Std $m Min"
            else -> "in %d Min %02d s".format(m, sec)
        }
    }

    /** Coarse countdown for widgets (no seconds). */
    fun countdownCoarse(to: Instant, now: Instant = Instant.now()): String {
        val s = Duration.between(now, to).seconds
        if (s <= 0) return "Gleich geht's los"
        val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
        return when {
            d > 0 -> "in $d T $h Std"
            h > 0 -> "in $h Std $m Min"
            else -> "in $m Min"
        }
    }

    /** Swiss decimal: 1,5 */
    fun dec(v: Double, digits: Int = 1) = "%.${digits}f".format(locale, v)
    fun pct(v: Double?) = v?.let { "%.1f %%".format(locale, it) } ?: "–"
}

/** Result codes and the official points system (port of service.ts resultFor / form.ts). */
object GameResult {
    /** W / L / OTW / OTL / SOW / SOL from the team's perspective. */
    fun code(g: Game, teamId: String): String? {
        if (g.status != Status.FINISHED) return null
        val h = g.homeScore ?: return null
        val a = g.awayScore ?: return null
        val my = if (g.homeTeamId == teamId) h else a
        val their = if (g.homeTeamId == teamId) a else h
        val suffix = when (g.decision) { "shootout" -> "SO"; "overtime" -> "OT"; else -> "" }
        val win = my > their
        return if (suffix.isEmpty()) (if (win) "W" else "L") else suffix + (if (win) "W" else "L")
    }

    fun points(code: String?) = when (code) {
        "W" -> 3
        "OTW", "SOW" -> 2
        "OTL", "SOL" -> 1
        else -> 0
    }

    fun isWin(code: String) = code.endsWith("W")
}

val Game.startInstant: Instant? get() = Fmt.parseISO(startAt)

/** "19:45" in Zurich, or null when unknown. */
val Game.timeText: String? get() = time ?: startInstant?.let(Fmt::time)

val Game.scoreText: String? get() = if (homeScore != null && awayScore != null) "$homeScore:$awayScore" else null

val Game.statusText: String
    get() = when (status) {
        Status.LIVE -> listOfNotNull(Fmt.periodLabel(currentPeriod).ifEmpty { null }, gameClock?.ifEmpty { null }).joinToString(" · ")
        Status.INTERMISSION -> "Pause"
        Status.FINISHED -> "Ende" + Fmt.decisionSuffix(decision)
        Status.POSTPONED -> "Verschoben"
        Status.CANCELLED -> "Abgesagt"
        Status.PREGAME -> "Gleich"
        else -> timeText ?: "–"
    }

/** Which view the home hero shows (port of gameday.ts, simplified). */
enum class GamedayMode { NEXT, PREGAME, LIVE, RESULT }

object Gameday {
    fun mode(g: Game, now: Instant = Instant.now()): GamedayMode {
        if (g.isLive) return GamedayMode.LIVE
        val start = g.startInstant
        if (g.status == Status.FINISHED) {
            val ref = start?.plusSeconds(150 * 60)
            if (ref != null && Duration.between(ref, now).toMinutes() < 120) return GamedayMode.RESULT
            return GamedayMode.NEXT
        }
        if (start != null) {
            val delta = Duration.between(now, start).seconds
            if (delta <= 3600 && delta > -3 * 3600) return GamedayMode.PREGAME
        }
        return GamedayMode.NEXT
    }
}

/** Team accent colours that stay readable in light and dark (port of lib/color.ts). Returns ARGB ints. */
object TeamColor {
    private fun rgb(hex: String?): DoubleArray? {
        val h = hex?.trim('#') ?: return null
        if (h.length != 6) return null
        val n = h.toLongOrNull(16) ?: return null
        return doubleArrayOf(((n shr 16) and 255).toDouble(), ((n shr 8) and 255).toDouble(), (n and 255).toDouble())
    }

    private fun lum(c: DoubleArray): Double {
        val a = c.map { v -> val x = v / 255; if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * a[0] + 0.7152 * a[1] + 0.0722 * a[2]
    }

    private fun mix(c: DoubleArray, t: DoubleArray, k: Double) = DoubleArray(3) { Math.round(c[it] + (t[it] - c[it]) * k).toDouble() }

    private fun readable(hex: String?, dark: Boolean): DoubleArray? {
        val c = rgb(hex) ?: return null
        val bg = if (dark) 0.012 else 0.9
        val target = if (dark) doubleArrayOf(255.0, 255.0, 255.0) else doubleArrayOf(0.0, 0.0, 0.0)
        var t = 0.0
        while (t <= 1.0001) {
            val cand = if (t == 0.0) c else mix(c, target, t)
            val l = lum(cand)
            if ((max(l, bg) + 0.05) / (min(l, bg) + 0.05) >= 3) return cand
            t += 0.1
        }
        return target
    }

    private fun argb(c: DoubleArray) = (0xFF shl 24) or (c[0].toInt() shl 16) or (c[1].toInt() shl 8) or c[2].toInt()

    fun color(hex: String?, dark: Boolean, fallback: Int): Int = readable(hex, dark)?.let(::argb) ?: fallback

    /** Two distinguishable colours; away falls back to neutral if too close. */
    fun pair(home: String?, away: String?, dark: Boolean, accent: Int, neutral: Int): Pair<Int, Int> {
        val h = rgb(home); val a = rgb(away)
        val similar = h != null && a != null && Math.hypot(Math.hypot(h[0] - a[0], h[1] - a[1]), h[2] - a[2]) < 90
        return color(home, dark, accent) to (if (a == null || similar) neutral else color(away, dark, neutral))
    }
}
