package ch.rolfwalker.hockey.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsHockey
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.Prefs
import ch.rolfwalker.hockey.ui.Caption
import ch.rolfwalker.hockey.ui.Tok
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun LoginScreen() {
    var name by remember { mutableStateOf(Prefs.userName) }
    var pin by remember { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val pinFocus = remember { FocusRequester() }
    val canSubmit = name.isNotBlank() && pin.length >= 4 && !AppState.isWorking

    fun submit() {
        if (!canSubmit) return
        scope.launch {
            AppState.login(name.trim(), pin)
            if (AppState.login != AppState.Login.LOGGED_IN) {
                pin = ""
                shake.snapTo(0f); shake.animateTo(1f, tween(400))
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Icon(Icons.Filled.SportsHockey, null, tint = Tok.accent, modifier = Modifier.padding(top = 60.dp).size(64.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Hockey", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text("National League", color = Tok.fg2)
        }
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(
                name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Dein Name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { pinFocus.requestFocus() }),
            )
            OutlinedTextField(
                pin, { pin = it.filter(Char::isDigit) },
                Modifier.fillMaxWidth().focusRequester(pinFocus).offset { IntOffset((10 * sin(shake.value * PI * 4)).roundToInt() * 3, 0) },
                label = { Text("PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { submit() }),
            )
            AppState.lastError?.let { Text(it, color = Tok.loss, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            Button(onClick = { submit() }, enabled = canSubmit, modifier = Modifier.fillMaxWidth()) {
                if (AppState.isWorking) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Anmelden", fontWeight = FontWeight.SemiBold)
            }
        }
        Caption("Private Familien-App. Daten von sihf.ch.")
    }
}
