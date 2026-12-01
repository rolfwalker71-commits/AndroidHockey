package ch.rolfwalker.hockey.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.ui.screens.LoginScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            HockeyTheme(AppState.theme) {
                LaunchedEffect(Unit) { if (AppState.login == AppState.Login.UNKNOWN) AppState.restore() }
                Box(Modifier.fillMaxSize().background(Tok.background)) {
                    when (AppState.login) {
                        AppState.Login.UNKNOWN -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        AppState.Login.LOGGED_OUT -> LoginScreen()
                        AppState.Login.LOGGED_IN -> MainTabs()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** hockey://game/{id}?tab=lineup – from notifications and widgets. */
    private fun handle(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "hockey" && uri.host == "game") {
            val id = uri.pathSegments.firstOrNull() ?: return
            AppState.deepLink = id to uri.getQueryParameter("tab")
        }
    }
}
