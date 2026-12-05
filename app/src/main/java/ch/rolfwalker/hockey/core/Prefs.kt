package ch.rolfwalker.hockey.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * App settings and credentials (counterpart of UserDefaults + Keychain + App Group on iOS).
 * Widgets, workers and the live service run in the same process and read the same file.
 */
object Prefs {
    const val DEFAULT_FAVORITE = "101152" // HC Ambrì-Piotta (backend default)

    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        if (!::sp.isInitialized) sp = context.applicationContext.getSharedPreferences("hockey", Context.MODE_PRIVATE)
    }

    var deviceToken: String?
        get() = sp.getString("device-token", null)
        set(v) = sp.edit().apply { if (v == null) remove("device-token") else putString("device-token", v) }.apply()

    var userName: String
        get() = sp.getString("hk_name", "") ?: ""
        set(v) = sp.edit().putString("hk_name", v).apply()

    var lastTouch: Long
        get() = sp.getLong("hk_touch", 0)
        set(v) = sp.edit().putLong("hk_touch", v).apply()

    var favoriteTeamId: String
        get() = sp.getString("fav", DEFAULT_FAVORITE) ?: DEFAULT_FAVORITE
        set(v) = sp.edit().putString("fav", v).apply()

    /** "system" | "light" | "dark" */
    var theme: String
        get() = sp.getString("theme", "system") ?: "system"
        set(v) = sp.edit().putString("theme", v).apply()

    var notificationsEnabled: Boolean
        get() = sp.getBoolean("notify-enabled", false)
        set(v) = sp.edit().putBoolean("notify-enabled", v).apply()

    /** Sound for goals of the followed team, see GoalSound. */
    var goalSound: String
        get() = sp.getString("goal-sound", "horn") ?: "horn"
        set(v) = sp.edit().putString("goal-sound", v).apply()

    var goalSoundUri: String?
        get() = sp.getString("goal-sound-uri", null)
        set(v) = sp.edit().putString("goal-sound-uri", v).apply()

    var subscriptions: List<TeamSubscription>
        get() = sp.getString("push-subscriptions", null)?.let { runCatching { ApiJson.decodeFromString(ListSerializer(TeamSubscription.serializer()), it) }.getOrNull() } ?: emptyList()
        set(v) = sp.edit().putString("push-subscriptions", ApiJson.encodeToString(ListSerializer(TeamSubscription.serializer()), v)).apply()

    /** Teams for widget configuration (written after loading /api/teams). */
    var teams: List<StoredTeam>
        get() = sp.getString("teams", null)?.let { runCatching { ApiJson.decodeFromString(ListSerializer(StoredTeam.serializer()), it) }.getOrNull() }?.ifEmpty { null } ?: fallbackTeams
        set(v) = sp.edit().putString("teams", ApiJson.encodeToString(ListSerializer(StoredTeam.serializer()), v)).apply()

    /** Favourite plus every team with notifications – offered first in the widget picker. */
    val followedTeamIds: List<String>
        get() = (listOf(favoriteTeamId) + subscriptions.map { it.teamId }).distinct()

    /** Arbitrary JSON blobs (notification tracker state). */
    fun getString(key: String): String? = sp.getString(key, null)
    fun putString(key: String, value: String?) = sp.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    fun getStringList(key: String): List<String> = getString(key)?.let { runCatching { ApiJson.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() } ?: emptyList()
    fun putStringList(key: String, v: List<String>) = putString(key, ApiJson.encodeToString(ListSerializer(String.serializer()), v))

    val fallbackTeams = listOf(
        StoredTeam("101152", "HC Ambrì-Piotta", "HCAP"), StoredTeam("101139", "ZSC Lions", "ZSC"),
        StoredTeam("101144", "EV Zug", "EVZ"), StoredTeam("101149", "EHC Kloten", "EHCK"),
        StoredTeam("101150", "HC Lugano", "HCL"), StoredTeam("101151", "HC Davos", "HCD"),
        StoredTeam("101060", "SC Rapperswil-Jona Lakers", "SCRJ"), StoredTeam("102126", "SC Bern", "SCB"),
        StoredTeam("102127", "SCL Tigers", "SCLT"), StoredTeam("102128", "EHC Biel-Bienne", "EHCB"),
        StoredTeam("103138", "Fribourg-Gottéron", "HCFG"), StoredTeam("103140", "Genève-Servette HC", "GSHC"),
        StoredTeam("103141", "Lausanne HC", "LHC"), StoredTeam("103144", "HC Ajoie", "HCA"),
    )
}

@kotlinx.serialization.Serializable
data class StoredTeam(val id: String, val name: String, val abbr: String)
