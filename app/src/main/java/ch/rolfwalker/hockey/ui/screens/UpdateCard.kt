package ch.rolfwalker.hockey.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ch.rolfwalker.hockey.core.Fmt
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Tok
import ch.rolfwalker.hockey.update.Updater
import kotlinx.coroutines.launch

/** "App-Update" card in Mehr: check GitHub releases, download and install a newer APK. */
@Composable
fun UpdateCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val canInstall = remember(tick) { Updater.canInstall(ctx) }
    val st = Updater.state

    fun start(r: Updater.Release) {
        if (!Updater.canInstall(ctx)) Updater.openInstallPermission(ctx) else scope.launch { Updater.downloadAndInstall(ctx, r) }
    }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, null, tint = if (st is Updater.State.Available) Tok.live else Tok.accent, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text("App-Update", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Caption("Version ${Updater.currentVersion}")
        }
        Spacer(Modifier.height(10.dp))
        when (st) {
            Updater.State.Idle -> OutlinedButton(onClick = { scope.launch { Updater.check(force = true) } }) { Text("Nach Updates suchen") }
            Updater.State.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Suche auf GitHub …")
            }
            Updater.State.UpToDate -> {
                Text("Die App ist aktuell.", color = Tok.win)
                OutlinedButton(onClick = { scope.launch { Updater.check(force = true) } }) { Text("Erneut suchen") }
            }
            is Updater.State.Available -> {
                val r = st.release
                Text("Neue Version verfügbar: ${r.name}", fontWeight = FontWeight.SemiBold)
                Caption(listOfNotNull(
                    "Build ${r.versionCode}",
                    r.size.takeIf { it > 0 }?.let { "${Fmt.dec(it / 1_048_576.0)} MB" },
                    Fmt.parseISO(r.publishedAt)?.let { "vom ${Fmt.dateTime(it)}" },
                ).joinToString(" · "))
                if (r.notes.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(r.notes.trim().take(600), style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(10.dp))
                if (!canInstall) Caption("Android fragt einmalig, ob diese App Updates installieren darf. Erlauben und danach zurückkehren.", color = Tok.warn)
                Button(onClick = { start(r) }) { Text(if (canInstall) "Herunterladen und installieren" else "Installation erlauben") }
            }
            is Updater.State.Downloading -> {
                Text("Lade ${st.release.name} herunter …")
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
            }
            is Updater.State.Installing -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp))
                Text("Installiere … Bitte die Android-Abfrage bestätigen.")
            }
            is Updater.State.Failed -> {
                Text(st.message, color = Tok.loss)
                OutlinedButton(onClick = { st.release?.let { start(it) } ?: scope.launch { Updater.check(force = true) } }) { Text("Erneut versuchen") }
            }
        }
    }
}
