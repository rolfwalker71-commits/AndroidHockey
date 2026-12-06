package ch.rolfwalker.hockey.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.GameResult
import ch.rolfwalker.hockey.core.TeamRef
import coil3.compose.SubcomposeAsyncImage
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/** Rounded card surface (the flat counterpart of the iOS glass card). */
@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Tok.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Centred content column with a readable max width (phones and tablets). */
@Composable
fun Page(modifier: Modifier = Modifier, maxWidth: Dp = 760.dp, spacing: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(modifier.widthIn(max = maxWidth).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
}

@Composable
fun Logo(logo: String?, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val url = Api.absolute(logo)
    val fallback = @Composable { Icon(Icons.Filled.Shield, null, tint = Tok.fg3, modifier = Modifier.size(size).padding(size * 0.15f)) }
    if (url == null) { fallback(); return }
    SubcomposeAsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = modifier.size(size), loading = { fallback() }, error = { fallback() })
}

@Composable
fun TeamLabel(team: TeamRef, size: Dp = 28.dp, bold: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Logo(team.logo, size)
        Spacer(Modifier.width(10.dp))
        Text(team.name, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Rounded, tabular score font (ScoreFont.swift). */
@Composable
fun ScoreText(text: String, size: TextUnit, weight: FontWeight = FontWeight.Bold, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = size, fontWeight = weight, color = color, fontFamily = FontFamily.SansSerif, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
}

/** S/N pips for the last games (oldest first). */
@Composable
fun FormPips(results: List<String>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        results.forEach { r ->
            val win = GameResult.isWin(r)
            val c = if (win) Tok.win else if (r.startsWith("OT") || r.startsWith("SO")) Tok.warn else Tok.loss
            Box(Modifier.size(18.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                // fixed line height without font padding, otherwise the letter sits below the centre
                Text(
                    if (win) "S" else "N", color = Color.White, fontWeight = FontWeight.Bold,
                    style = TextStyle(
                        fontSize = 10.sp, lineHeight = 10.sp, textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                    ),
                )
            }
        }
    }
}

@Composable
fun LiveBadge(text: String = "LIVE") {
    Row(Modifier.clip(CircleShape).background(Tok.live).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(5.dp))
        Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier.clip(CircleShape).background(if (on) Tok.accent.copy(alpha = 0.25f) else Tok.card).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        fontWeight = FontWeight.Medium,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
fun Badge(text: String) {
    Text(text, Modifier.clip(CircleShape).background(Tok.accent.copy(alpha = 0.2f)).padding(horizontal = 6.dp, vertical = 1.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = Tok.fg2) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = color)
}

/** "Aktualisiert vor 3 Min." with stale warning (>1 h) and offline hint. */
@Composable
fun UpdatedAgo(iso: String?, offline: Boolean = false) {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = Instant.now() } }
    val stale = Fmt.parseISO(iso)?.let { Duration.between(it, now).seconds > 3600 } ?: false
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (offline) { Icon(Icons.Filled.WifiOff, null, Modifier.size(14.dp), tint = Tok.fg2); Spacer(Modifier.width(6.dp)) }
        Caption(if (offline) "Offline – Stand ${Fmt.relative(iso, now)}" else "Aktualisiert ${Fmt.relative(iso, now)}")
        if (stale && !offline) { Spacer(Modifier.width(6.dp)); Icon(Icons.Filled.Warning, null, Modifier.size(14.dp), tint = Tok.warn) }
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(vertical = 24.dp), textAlign = TextAlign.Center, color = Tok.fg2, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun ErrorBanner(message: String, retry: () -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = Tok.warn)
            Spacer(Modifier.width(10.dp))
            Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = retry, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Erneut") }
        }
    }
}

@Composable
fun KeyValue(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(key, color = Tok.fg2, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(12.dp).weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
fun Divider() = HorizontalDivider(color = Tok.fg3.copy(alpha = 0.3f))

/** Horizontally scrolling chip row. */
@Composable
fun ChipRow(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** Segmented control (like the iOS segmented Picker). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Tok.card).padding(3.dp)) {
        options.forEach { (v, label) ->
            val on = v == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Tok.accent.copy(alpha = 0.22f) else Color.Transparent).clickable { onSelect(v) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
