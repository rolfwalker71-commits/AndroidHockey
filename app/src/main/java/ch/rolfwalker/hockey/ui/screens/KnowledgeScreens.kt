package ch.rolfwalker.hockey.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.FormatStep
import ch.rolfwalker.hockey.core.GlossaryTerm
import ch.rolfwalker.hockey.core.LeagueInfo
import ch.rolfwalker.hockey.core.Rule
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.ui.Badge
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Divider
import ch.rolfwalker.hockey.ui.ErrorBanner
import ch.rolfwalker.hockey.ui.LocalNav
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.SectionTitle
import ch.rolfwalker.hockey.ui.Tok
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

@Composable
fun KnowledgeScreen() {
    val nav = LocalNav.current
    Screen("Wissen") {
        listOf(
            Triple("rules", "Regeln einfach erklärt" to "Offside, Icing, Strafen, Bully …", Icons.AutoMirrored.Filled.ListAlt),
            Triple("glossary", "Glossar A–Z" to "Fachbegriffe von Assist bis Zamboni", Icons.Filled.SortByAlpha),
            Triple("league", "National League erklärt" to "Modus, Play-In, Playoffs, Playouts", Icons.Filled.EmojiEvents),
            Triple("rink", "Spielfeld & Positionen" to "Zonen, Linien, Positionen, Wechsel", Icons.Filled.CropFree),
        ).forEach { (route, text, icon) -> NavRow(text.first, text.second, icon) { nav.navigate(route) } }
    }
}

@Composable
fun NavRow(title: String, subtitle: String?, icon: ImageVector?, tint: Color = Tok.accent, onClick: () -> Unit) {
    Card(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                subtitle?.let { Caption(it) }
            }
            Icon(Icons.Filled.ChevronRight, null, tint = Tok.fg3)
        }
    }
}

private val rulesSerializer = ListSerializer(Rule.serializer())

@Composable
fun RulesScreen() {
    val nav = LocalNav.current
    val rules = rememberResource("api/knowledge/rules", rulesSerializer)
    LaunchedEffect(Unit) { rules.load() }
    var search by rememberSaveable { mutableStateOf("") }
    Screen("Regeln") {
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("Suchen") }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true)
        if (rules.value == null && rules.errorMessage != null) ErrorBanner(rules.errorMessage!!) { AppState.scope.launch { rules.load() } }
        rules.value.orEmpty().filter { search.isEmpty() || it.title.contains(search, true) || it.short.contains(search, true) }.forEach { r ->
            Card(onClick = { nav.navigate("rule/${r.id}") }, padding = 14.dp) {
                Text(r.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Caption(r.short)
            }
        }
    }
}

@Composable
fun RuleDetailScreen(id: String) {
    val nav = LocalNav.current
    val rules = rememberResource("api/knowledge/rules", rulesSerializer)
    LaunchedEffect(Unit) { if (rules.value == null) rules.load() }
    val all = rules.value.orEmpty()
    val rule = all.firstOrNull { it.id == id }
    Screen(rule?.title ?: "Regel") {
        if (rule == null) return@Screen
        Text(rule.short, style = MaterialTheme.typography.titleMedium)
        rule.whistle?.let { w ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Campaign, null, Modifier.size(18.dp), tint = Tok.accent); Spacer(Modifier.width(6.dp))
                    Text("Pfiff, wenn …", fontWeight = FontWeight.SemiBold)
                }
                Text(w)
            }
        }
        Card { rule.details.forEach { d -> Row(Modifier.padding(vertical = 4.dp)) { Text("•  "); Text(d) } } }
        Card { Text("Beispiel", fontWeight = FontWeight.SemiBold); Text(rule.example) }
        val related = all.filter { it.id in rule.related }
        if (related.isNotEmpty()) {
            SectionTitle("Siehe auch")
            related.forEach { r -> NavRow(r.title, null, null) { nav.navigate("rule/${r.id}") } }
        }
    }
}

@Composable
fun GlossaryScreen() {
    val terms = rememberResource("api/knowledge/glossary", ListSerializer(GlossaryTerm.serializer()))
    LaunchedEffect(Unit) { terms.load() }
    var search by rememberSaveable { mutableStateOf("") }
    val filtered = terms.value.orEmpty().filter {
        search.isEmpty() || it.term.contains(search, true) || it.short.contains(search, true) || it.aka.orEmpty().any { a -> a.contains(search, true) }
    }.sortedBy { it.term.lowercase() }
    Screen("Glossar") {
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("Suchen") }, leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true)
        filtered.groupBy { it.term.take(1).uppercase() }.toSortedMap().forEach { (letter, ts) ->
            SectionTitle(letter)
            Card {
                ts.forEachIndexed { i, t ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(t.term, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        t.aka?.takeIf { it.isNotEmpty() }?.let { Caption(it.joinToString(", ")) }
                        Text(t.short, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (i < ts.lastIndex) Divider()
                }
            }
        }
    }
}

@Composable
fun LeagueScreen() {
    val league = rememberResource("api/knowledge/league", LeagueInfo.serializer())
    LaunchedEffect(Unit) { league.load() }
    val ctx = LocalContext.current
    Screen("National League") {
        val l = league.value
        if (l == null) { league.errorMessage?.let { ErrorBanner(it) { AppState.scope.launch { league.load() } } }; return@Screen }
        Caption(l.note)
        SectionTitle("Saisonablauf ${l.season}")
        Card(padding = 12.dp) { l.format.forEach { Step(it) } }
        SectionTitle("Tabellenende")
        Card(padding = 12.dp) { l.bottom.forEach { Step(it) } }
        l.facts.forEach { f ->
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Badge(when (f.confidence) { "confirmed" -> "bestätigt"; "earlier" -> "Stand Vorsaison"; else -> "unklar" })
                }
                f.text.forEach { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium) }
                f.sources.forEach { s ->
                    Text(
                        s.label, Modifier.padding(top = 6.dp).clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.url))) },
                        color = Tok.accent, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Caption("Zuletzt geprüft: ${l.lastVerified}")
    }
}

@Composable
private fun Step(s: FormatStep) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row {
            Text(s.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Caption(s.teams)
        }
        if (s.detail.isNotEmpty()) Caption(s.detail)
    }
}

@Composable
fun RinkScreen() {
    val items = listOf(
        "Das Feld" to "Ein Eisfeld ist rund 60 × 30 Meter gross. Die blauen Linien teilen es in drei Zonen: Verteidigungs-, neutrale und Angriffszone. Die rote Mittellinie ist für Icing wichtig, die blauen Linien für Offside.",
        "Positionen" to "Pro Team stehen sechs Spieler auf dem Eis: ein Goalie, zwei Verteidiger und drei Stürmer (Center, linker und rechter Flügel). Der Center nimmt meist die Bullys.",
        "Wechsel" to "Gewechselt wird «fliegend» – auch während das Spiel läuft. Ein Team hat 4 Linien mit je 3 Stürmern und 3 Verteidigerpaaren.",
    )
    Screen("Spielfeld") {
        Card(padding = 10.dp) {
            Canvas(Modifier.fillMaxWidth().height(200.dp)) {
                val inset = 4f
                val w = size.width - 2 * inset; val h = size.height - 2 * inset
                drawRoundRect(Color(0xFFEAF3FF), Offset(inset, inset), Size(w, h), CornerRadius(40f))
                drawRoundRect(Color.Gray, Offset(inset, inset), Size(w, h), CornerRadius(40f), style = Stroke(2f))
                fun line(x: Float, c: Color, sw: Float = 3f) = drawLine(c, Offset(inset + x, inset), Offset(inset + x, inset + h), sw)
                line(w / 2, Color.Red, 4f)
                line(w * 0.36f, Color.Blue); line(w * 0.64f, Color.Blue)
                line(w * 0.09f, Color.Red, 2f); line(w * 0.91f, Color.Red, 2f)
                drawCircle(Color.Blue, 22.dp.toPx() / 1.6f, Offset(inset + w / 2, inset + h / 2), style = Stroke(2f))
            }
        }
        items.forEach { (t, s) -> Card { Text(t, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold); Text(s, style = MaterialTheme.typography.bodyMedium) } }
    }
}
