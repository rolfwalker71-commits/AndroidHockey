package ch.rolfwalker.hockey.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.rolfwalker.hockey.notify.Tracker
import ch.rolfwalker.hockey.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Login state and app-wide settings (port of SessionStore + AppModel). */
object AppState {
    enum class Login { UNKNOWN, LOGGED_OUT, LOGGED_IN }

    lateinit var appContext: Context
        private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var login by mutableStateOf(Login.UNKNOWN)
    var name by mutableStateOf("")
    var lastError by mutableStateOf<String?>(null)
    var isWorking by mutableStateOf(false)
    var favoriteTeamId by mutableStateOf(Prefs.DEFAULT_FAVORITE)
        private set
    var theme by mutableStateOf("system")
        private set
    /** Game opened from a notification / widget (hockey://game/{id}?tab=…). */
    var deepLink by mutableStateOf<Pair<String, String?>?>(null)

    val teams by lazy { Resource("api/teams", serializer = ListSerializer(Team.serializer())) }

    fun init(context: Context) {
        appContext = context.applicationContext
        name = Prefs.userName
        favoriteTeamId = Prefs.favoriteTeamId
        theme = Prefs.theme
        scope.launch { Api.sessionExpired.collect { if (login == Login.LOGGED_IN) clear() } }
    }

    fun team(id: String?): Team? = teams.value?.firstOrNull { it.id == id }
    val favorite: Team? get() = team(favoriteTeamId)

    fun setFavorite(id: String) {
        favoriteTeamId = id
        Prefs.favoriteTeamId = id
        publishTeams()
        scope.launch { Widgets.updateAll(appContext) }
    }

    fun chooseTheme(t: String) {
        theme = t
        Prefs.theme = t
    }

    /** Teams for the widget picker. */
    fun publishTeams() {
        teams.value?.takeIf { it.isNotEmpty() }?.let { list -> Prefs.teams = list.map { StoredTeam(it.id, it.name, it.abbreviation) } }
    }

    suspend fun restore() {
        if (Prefs.deviceToken == null) { login = Login.LOGGED_OUT; return }
        login = try {
            Api.get("api/teams")
            touch()
            Login.LOGGED_IN
        } catch (e: ApiException.Unauthorized) {
            Login.LOGGED_OUT
        } catch (e: Exception) {
            Login.LOGGED_IN // offline: trust the stored credentials, the cache serves data
        }
    }

    suspend fun login(name: String, pin: String) {
        isWorking = true
        lastError = null
        try {
            Prefs.deviceToken = null
            Api.send("POST", "api/auth/login", body = buildJsonObject { put("name", JsonPrimitive(name)); put("pin", JsonPrimitive(pin)) })
            if (Prefs.deviceToken == null) throw ApiException.Decoding("kein Cookie erhalten")
            Prefs.userName = name
            this.name = name
            login = Login.LOGGED_IN
            Widgets.updateAll(appContext)
        } catch (e: ApiException.Unauthorized) {
            lastError = "PIN falsch."
        } catch (e: Exception) {
            lastError = e.message ?: "Anmeldung fehlgeschlagen."
        } finally {
            isWorking = false
        }
    }

    suspend fun logout() {
        runCatching { Api.send("POST", "api/auth/logout") }
        clear()
    }

    /** Renews the 400-day cookie; at most once a day. */
    private suspend fun touch() {
        if (System.currentTimeMillis() - Prefs.lastTouch < 86_400_000) return
        if (runCatching { Api.send("POST", "api/auth/touch") }.isSuccess) Prefs.lastTouch = System.currentTimeMillis()
    }

    private fun clear() {
        Prefs.deviceToken = null
        DiskCache.clear()
        Tracker.stopAll(appContext)
        login = Login.LOGGED_OUT
        scope.launch { Widgets.updateAll(appContext) }
    }
}
