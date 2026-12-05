package ch.rolfwalker.hockey.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ch.rolfwalker.hockey.BuildConfig
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.DeviceInfo
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.core.NotificationPrefs
import ch.rolfwalker.hockey.notify.GoalSound
import ch.rolfwalker.hockey.core.Prefs
import ch.rolfwalker.hockey.core.TeamSubscription
import ch.rolfwalker.hockey.core.rememberResource
import ch.rolfwalker.hockey.notify.Notifier
import ch.rolfwalker.hockey.notify.Tracker
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Divider
import ch.rolfwalker.hockey.ui.KeyValue
import ch.rolfwalker.hockey.ui.LocalNav
import ch.rolfwalker.hockey.ui.Logo
import ch.rolfwalker.hockey.ui.Screen
import ch.rolfwalker.hockey.ui.SectionTitle
import ch.rolfwalker.hockey.ui.Tok
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

@Composable
fun MoreScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    Screen("Mehr") {
        Card {
            SettingRow("Favoriten-Team") {
                var open by remember { mutableStateOf(false) }
                Box {
                    Row(Modifier.clickable { open = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text(AppState.favorite?.name ?: "–", color = Tok.accent); Icon(Icons.Filled.UnfoldMore, null, tint = Tok.accent)
                    }
                    DropdownMenu(open, { open = false }) {
                        AppState.teams.value.orEmpty().forEach { t -> DropdownMenuItem({ Text(t.name) }, { AppState.setFavorite(t.id); open = false }, leadingIcon = { Logo(t.logo, 24.dp) }) }
                    }
                }
            }
            Divider()
            SettingRow("Darstellung") {
                var open by remember { mutableStateOf(false) }
                val label = mapOf("system" to "System", "light" to "Hell", "dark" to "Dunkel")
                Box {
                    Row(Modifier.clickable { open = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text(label[AppState.theme] ?: "System", color = Tok.accent); Icon(Icons.Filled.UnfoldMore, null, tint = Tok.accent)
                    }
                    DropdownMenu(open, { open = false }) { label.forEach { (k, v) -> DropdownMenuItem({ Text(v) }, { AppState.chooseTheme(k); open = false }) } }
                }
            }
        }
        UpdateCard()
        NavRow("Benachrichtigungen", "Tore, Spielbeginn, Live-Stand", Icons.Filled.NotificationsActive) { nav.navigate("notifications") }
        NavRow("Geräte", "Angemeldete Geräte verwalten", Icons.Filled.PhoneAndroid) { nav.navigate("devices") }
        NavRow("Entdecken", "Teams und Wissen", Icons.Filled.AutoAwesome) { nav.navigate("discover") }
        NavRow("Wissen", "Regeln, Glossar, Liga-Modus", Icons.AutoMirrored.Filled.MenuBook) { nav.navigate("knowledge") }
        NavRow("Über", null, Icons.Filled.Info) { nav.navigate("about") }
        NavRow("Abmelden (${AppState.name})", null, Icons.AutoMirrored.Filled.Logout, tint = Tok.loss) { scope.launch { AppState.logout() } }
    }
}

@Composable
private fun SettingRow(title: String, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun AboutScreen() {
    Screen("Über") {
        Card { Text("Datenquelle", fontWeight = FontWeight.SemiBold); Text("Spieldaten stammen von sihf.ch und werden vom privaten hockeyapp-Server aufbereitet. Es gibt keine offizielle Schnittstelle; Daten können unvollständig oder verzögert sein.") }
        Card { Text("Rechtliches", fontWeight = FontWeight.SemiBold); Text("Private Familien-App ohne kommerziellen Zweck. Logos und Marken gehören den Clubs bzw. der SIHF. Vor einer öffentlichen Nutzung müssten die Rechte geklärt werden.") }
        Card {
            KeyValue("Version", BuildConfig.VERSION_NAME)
            KeyValue("Build", BuildConfig.VERSION_CODE.toString())
            KeyValue("Updates", "github.com/rolfwalker71-commits/AndroidHockey")
            KeyValue("Server", Api.baseUrl.host)
        }
    }
}

@Composable
fun DevicesScreen() {
    val devices = rememberResource("api/devices", ListSerializer(DeviceInfo.serializer()))
    val scope = rememberCoroutineScope()
    var rename by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { devices.load() }
    Screen("Geräte", onRefresh = { devices.load() }, actions = { TextButton(onClick = { rename = Prefs.userName }) { Text("Umbenennen") } }) {
        Card {
            devices.value.orEmpty().forEachIndexed { i, d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(d.name, fontWeight = if (d.current) FontWeight.SemiBold else FontWeight.Normal)
                            if (d.current) Caption("  Dieses Gerät", color = Tok.accent)
                        }
                        Caption("${if (d.kind == "widget") "Widget-Schlüssel" else d.label ?: "Gerät"} · zuletzt ${Fmt.relative(d.lastSeenAt)}")
                    }
                    if (!d.current) TextButton(onClick = {
                        scope.launch { runCatching { Api.send("DELETE", "api/devices", body = buildJsonObject { put("id", JsonPrimitive(d.id)) }) }; devices.load() }
                    }) { Text("Widerrufen", color = Tok.loss) }
                }
                if (i < devices.value!!.lastIndex) Divider()
            }
        }
    }
    rename?.let { value ->
        AlertDialog(
            onDismissRequest = { rename = null },
            title = { Text("Dieses Gerät umbenennen") },
            text = { OutlinedTextField(value, { rename = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = {
                TextButton(onClick = {
                    val n = value.trim()
                    rename = null
                    if (n.isNotEmpty()) scope.launch {
                        runCatching { Api.send("PATCH", "api/devices", body = buildJsonObject { put("name", JsonPrimitive(n)) }) }
                        Prefs.userName = n; AppState.name = n
                        devices.load()
                    }
                }) { Text("Sichern") }
            },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun GoalSoundCard() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf(GoalSound.label(ctx)) }
    DisposableEffect(Unit) { onDispose { GoalSound.stop() } }

    fun choose(key: String, uri: Uri? = null) {
        if (uri != null) Prefs.goalSoundUri = uri.toString()
        Prefs.goalSound = key
        GoalSound.channel(ctx)
        label = GoalSound.label(ctx)
        GoalSound.play(ctx)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) choose(GoalSound.CUSTOM, uri)
    }

    Card {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ton bei Toren deines Teams", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Tok.accent, maxLines = 1)
                    Icon(Icons.Filled.UnfoldMore, null, tint = Tok.accent)
                }
                DropdownMenu(open, { open = false }) {
                    GoalSound.options.forEach { (key, name) ->
                        DropdownMenuItem({ Text(name) }, {
                            open = false
                            if (key != GoalSound.CUSTOM) choose(key) else picker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Prefs.goalSoundUri?.let(Uri::parse)),
                            )
                        })
                    }
                }
            }
        }
        OutlinedButton(onClick = { GoalSound.play(ctx) }) { Text("Anhören") }
        Caption("Gegentore melden sich mit dem Standardton. «Nicht stören» und Lautlos gelten auch für den Toralarm.", Modifier.padding(top = 8.dp))
    }
}

private val prefRows: List<Pair<String, (NotificationPrefs) -> Boolean>> = listOf(
    "30 Min. vor Spielbeginn" to { it.gameSoon }, "Spielbeginn" to { it.gameStart }, "Tor für das Team" to { it.goalFor },
    "Gegentor" to { it.goalAgainst }, "Drittelende" to { it.periodEnd }, "Spielende" to { it.gameEnd },
    "Aufstellungen" to { it.lineup }, "Live-Stand (Statusleiste, Sperrbildschirm)" to { it.liveActivity },
)

private fun NotificationPrefs.with(index: Int, v: Boolean) = when (index) {
    0 -> copy(gameSoon = v); 1 -> copy(gameStart = v); 2 -> copy(goalFor = v); 3 -> copy(goalAgainst = v)
    4 -> copy(periodEnd = v); 5 -> copy(gameEnd = v); 6 -> copy(lineup = v); else -> copy(liveActivity = v)
}

@SuppressLint("BatteryLife")
@Composable
fun NotificationsScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    var subs by remember { mutableStateOf(Prefs.subscriptions) }
    var enabled by remember { mutableStateOf(Prefs.notificationsEnabled) }
    var testDone by remember { mutableStateOf(false) }
    val allowed = remember(tick) { Notifier.allowed(ctx) }
    val batteryFree = remember(tick) { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }
    val exact = remember(tick) { Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() }

    fun save(s: List<TeamSubscription>, on: Boolean = enabled) {
        subs = s; enabled = on
        Prefs.subscriptions = s
        Prefs.notificationsEnabled = on
        AppState.publishTeams()
        if (on) Tracker.onAppStart(ctx) else Tracker.stopAll(ctx)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        if (granted) save(subs.ifEmpty { listOf(TeamSubscription(AppState.favoriteTeamId)) }, true)
    }

    Screen("Benachrichtigungen") {
        if (!allowed) {
            Card {
                Text("Erhalte Tore, Spielbeginn und Resultate deines Teams direkt aufs Gerät.")
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }) { Text("Benachrichtigungen aktivieren") }
            }
            return@Screen
        }
        if (!enabled || subs.isEmpty()) {
            Card {
                Text("Die App verfolgt die Spiele deiner Teams selbst und meldet Tore, Spielbeginn und Resultate.")
                Spacer(Modifier.height(10.dp))
                Button(onClick = { save(subs.ifEmpty { listOf(TeamSubscription(AppState.favoriteTeamId)) }, true) }) { Text("Favoriten-Team abonnieren") }
            }
        }
        if (enabled) {
            subs.forEachIndexed { i, sub ->
                val team = AppState.team(sub.teamId)
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Logo(team?.logo, 28.dp); Spacer(Modifier.width(10.dp))
                        Text(team?.name ?: sub.teamId, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    prefRows.forEachIndexed { k, (title, get) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(get(sub.prefs), { v -> save(subs.toMutableList().also { it[i] = sub.copy(prefs = sub.prefs.with(k, v)) }) })
                        }
                    }
                    TextButton(onClick = { save(subs.toMutableList().also { it.removeAt(i) }) }) { Text("Team entfernen", color = Tok.loss) }
                }
            }
            val others = AppState.teams.value.orEmpty().filter { t -> subs.none { it.teamId == t.id } }
            if (others.isNotEmpty()) {
                SectionTitle("Team hinzufügen")
                Card(padding = 8.dp) {
                    others.forEachIndexed { i, t ->
                        Row(Modifier.fillMaxWidth().clickable { save(subs + TeamSubscription(t.id)) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Logo(t.logo, 24.dp); Spacer(Modifier.width(10.dp)); Text(t.name)
                        }
                        if (i < others.lastIndex) Divider()
                    }
                }
            }
            SectionTitle("Tor-Ton")
            GoalSoundCard()
            SectionTitle("Zuverlässigkeit")
            Card {
                Caption("Android-Apps ohne Server-Push verfolgen Spiele selbst: Ein Wecker startet die Live-Verfolgung 35 Minuten vor Anpfiff. Damit das auch bei Akkusparen klappt:")
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (batteryFree) "Akku-Optimierung ist aus ✓" else "Akku-Optimierung ist aktiv", Modifier.weight(1f), color = if (batteryFree) Tok.win else Tok.warn)
                    if (!batteryFree) OutlinedButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                    }) { Text("Ausnehmen") }
                }
                if (!exact) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Genaue Wecker nicht erlaubt", Modifier.weight(1f), color = Tok.warn)
                        OutlinedButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }) { Text("Erlauben") }
                    }
                }
            }
            Card {
                OutlinedButton(onClick = { Tracker.sendTest(ctx); testDone = true }) { Text("Testbenachrichtigung senden") }
                if (testDone) Caption("Testbenachrichtigung gesendet. Sie sollte jetzt sichtbar sein.")
                TextButton(onClick = { save(emptyList(), false) }) { Text("Alle Benachrichtigungen ausschalten", color = Tok.loss) }
            }
        }
    }
}
