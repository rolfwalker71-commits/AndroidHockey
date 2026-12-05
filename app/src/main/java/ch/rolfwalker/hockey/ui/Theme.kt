package ch.rolfwalker.hockey.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import ch.rolfwalker.hockey.core.TeamColor

/** Design tokens (from src/app/globals.css, same as Tokens.swift). */
@Immutable
data class Tokens(
    val dark: Boolean,
    val accent: Color,
    val win: Color,
    val loss: Color,
    val live: Color,
    val warn: Color,
    val background: Color,
    val card: Color,
    val fg2: Color,
    val fg3: Color,
) {
    fun team(hex: String?, fallback: Color = accent) = Color(TeamColor.color(hex, dark, fallback.toArgbInt()))
    fun teamPair(home: String?, away: String?): Pair<Color, Color> {
        // the neutral fallback is also used for text, fg3 is too faint for that on dark cards
        val (h, a) = TeamColor.pair(home, away, dark, accent.toArgbInt(), (if (dark) fg2 else fg3).toArgbInt())
        return Color(h) to Color(a)
    }
}

private fun Color.toArgbInt(): Int = (alpha * 255).toInt() shl 24 or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

private val LightTokens = Tokens(
    dark = false,
    accent = Color(0xFF2F5BD3), win = Color(0xFF1F9D55), loss = Color(0xFFD6403F), live = Color(0xFFE5322D), warn = Color(0xFFB7791F),
    background = Color(0xFFEEF1F7), card = Color(0xFFFFFFFF), fg2 = Color(0xFF5B6475), fg3 = Color(0xFF9AA2B1),
)

private val DarkTokens = Tokens(
    dark = true,
    accent = Color(0xFF7AA7FF), win = Color(0xFF4CD68A), loss = Color(0xFFFF7B79), live = Color(0xFFFF5A54), warn = Color(0xFFF6C454),
    background = Color(0xFF070A12), card = Color(0xFF141A26), fg2 = Color(0xFFA3ABBB), fg3 = Color(0xFF5E6676),
)

val LocalTok = staticCompositionLocalOf { LightTokens }

val Tok: Tokens @Composable get() = LocalTok.current

@Composable
fun HockeyTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    val t = if (dark) DarkTokens else LightTokens
    val scheme = if (dark) darkColorScheme(
        primary = t.accent, background = t.background, surface = t.background, surfaceContainer = t.card,
        surfaceContainerLow = t.card, surfaceContainerHigh = Color(0xFF1C2433), onSurfaceVariant = t.fg2, error = t.loss,
    ) else lightColorScheme(
        primary = t.accent, background = t.background, surface = t.background, surfaceContainer = t.card,
        surfaceContainerLow = t.card, surfaceContainerHigh = Color(0xFFF6F8FC), onSurfaceVariant = t.fg2, error = t.loss,
    )
    // status/navigation bar icons follow the app theme, not only the system theme
    val activity = LocalContext.current as? ComponentActivity
    DisposableEffect(activity, dark) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
        )
        onDispose {}
    }
    CompositionLocalProvider(LocalTok provides t) {
        MaterialTheme(colorScheme = scheme) {
            // text outside a Surface/Scaffold (login, widget setup) would otherwise stay black
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
