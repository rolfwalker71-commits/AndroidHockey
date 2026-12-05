package ch.rolfwalker.hockey.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import ch.rolfwalker.hockey.core.Prefs

/**
 * Sound for goals of the followed team. A channel's sound cannot be changed after it was created,
 * so every choice gets its own channel and the previous one is removed.
 */
object GoalSound {
    const val HORN = "horn"
    const val CUSTOM = "custom"
    private const val NONE = "none"
    private const val PREFIX = "goal-"

    val options = listOf(
        HORN to "Toralarm", "siren" to "Sirene", "fanfare" to "Fanfare",
        "default" to "Standardton", CUSTOM to "Ton vom Handy …", NONE to "Stumm",
    )

    fun label(ctx: Context): String {
        val name = options.firstOrNull { it.first == Prefs.goalSound }?.second ?: "Toralarm"
        if (Prefs.goalSound != CUSTOM) return name
        return runCatching { RingtoneManager.getRingtone(ctx, uri(ctx)).getTitle(ctx) }.getOrNull() ?: "Eigener Ton"
    }

    fun uri(ctx: Context): Uri? = when (Prefs.goalSound) {
        NONE -> null
        "default" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        CUSTOM -> Prefs.goalSoundUri?.let(Uri::parse)
        // by name: resource ids change between versions, the channel keeps this address
        "siren" -> resource(ctx, "goal_siren")
        "fanfare" -> resource(ctx, "goal_fanfare")
        else -> resource(ctx, "goal_horn")
    }

    private fun resource(ctx: Context, name: String) = Uri.parse("android.resource://${ctx.packageName}/raw/$name")

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun channelId() = PREFIX + Prefs.goalSound + if (Prefs.goalSound == CUSTOM) "-" + Prefs.goalSoundUri.hashCode() else ""

    /** The channel for the current choice (created when needed). */
    fun channel(ctx: Context): String {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val id = channelId()
        nm.notificationChannels.filter { it.id.startsWith(PREFIX) && it.id != id }.forEach { nm.deleteNotificationChannel(it.id) }
        nm.createNotificationChannel(
            NotificationChannel(id, "Tore deines Teams", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Tore deiner Teams mit dem in der App gewählten Ton"
                setSound(uri(ctx), attributes)
                enableVibration(true)
            },
        )
        return id
    }

    private var preview: Ringtone? = null

    fun play(ctx: Context) {
        stop()
        preview = uri(ctx)?.let { RingtoneManager.getRingtone(ctx.applicationContext, it) }?.apply { audioAttributes = attributes; play() }
    }

    fun stop() {
        preview?.stop()
        preview = null
    }
}
