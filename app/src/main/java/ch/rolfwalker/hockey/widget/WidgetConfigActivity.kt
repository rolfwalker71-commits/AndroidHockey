package ch.rolfwalker.hockey.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.Prefs
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Card
import ch.rolfwalker.hockey.ui.Divider
import ch.rolfwalker.hockey.ui.HockeyTheme
import ch.rolfwalker.hockey.ui.Logo
import ch.rolfwalker.hockey.ui.Tok
import kotlinx.coroutines.launch

/** Team picker shown when a widget is placed (and on reconfigure). Followed teams first. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val current = Widgets.teamFor(appWidgetId)
        val followed = Prefs.followedTeamIds
        val teams = Prefs.teams.sortedWith(compareBy({ it.id !in followed }, { it.name }))

        setContent {
            HockeyTheme(Prefs.theme) {
                Column(Modifier.fillMaxSize().background(Tok.background).systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text("Team fürs Widget", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Caption("Favorit und Teams mit Benachrichtigungen stehen oben.", Modifier.padding(bottom = 12.dp))
                    Card(padding = 8.dp) {
                        teams.forEachIndexed { i, t ->
                            Row(
                                Modifier.fillMaxWidth().clickable { pick(appWidgetId, t.id) }.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Logo(Api.logoUrl(t.id), 28.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(t.name, Modifier.weight(1f), fontWeight = if (t.id in followed) FontWeight.SemiBold else FontWeight.Normal)
                                if (t.id == current) Icon(Icons.Filled.Check, null, tint = Tok.accent)
                            }
                            if (i < teams.lastIndex) Divider()
                        }
                    }
                }
            }
        }
    }

    private fun pick(appWidgetId: Int, teamId: String) {
        Prefs.putString(Widgets.teamKey(appWidgetId), teamId)
        lifecycleScope.launch {
            runCatching {
                val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)
                val info = AppWidgetManager.getInstance(this@WidgetConfigActivity).getAppWidgetInfo(appWidgetId)
                val type = when (info?.provider?.className?.substringAfterLast('.')) {
                    "NextGameWidgetReceiver" -> "next-game"; "LiveWidgetReceiver" -> "live"; "LastGameWidgetReceiver" -> "last-game"
                    "StandingsWidgetReceiver" -> "standings"; "ScheduleWidgetReceiver" -> "next-games"; "DashboardWidgetReceiver" -> "dashboard"
                    else -> "gameday"
                }
                HockeyWidget(type).update(this@WidgetConfigActivity, glanceId)
            }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            finish()
        }
    }
}
