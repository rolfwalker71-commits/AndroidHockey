package ch.rolfwalker.hockey.notify

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import ch.rolfwalker.hockey.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that follows live games: polls every 15 s (60 s before face-off), posts alerts and keeps the
 * Live Update notification (which doubles as the service notification) and the widgets current. Stops by itself.
 */
class LiveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var foregroundId = WAITING_ID

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, WAITING_ID, Notifier.waiting(this, "Verfolge Spiele deiner Teams …"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (job?.isActive != true) job = scope.launch { loop() }
        android.util.Log.i("LiveService", "started")
        return START_NOT_STICKY
    }

    private suspend fun loop() {
        var idleRounds = 0
        while (scope.isActive) {
            val r = runCatching { Tracker.poll(this) }.getOrNull()
            Widgets.updateAll(this)
            val live = r?.live.orEmpty()
            live.forEachIndexed { i, (d, perspective) ->
                val n = Notifier.liveNotification(this, d, perspective)
                val id = Notifier.liveId(d.game.id)
                if (i == 0 && foregroundId != id) {
                    // the first live game's notification becomes the service notification
                    ServiceCompat.startForeground(this, id, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                    if (foregroundId == WAITING_ID) androidx.core.app.NotificationManagerCompat.from(this).cancel(WAITING_ID)
                    foregroundId = id
                } else {
                    Notifier.postLive(this, d, perspective)
                }
            }
            if (r == null) idleRounds++ else idleRounds = 0
            if (r != null && !r.active || idleRounds > 20) break
            val anyLive = live.any { it.first.game.isLive }
            delay(if (anyLive) 15_000 else 60_000)
        }
        android.util.Log.i("LiveService", "nothing live any more → stopping")
        Tracker.scheduleAlarms(this)
        // keep the final Live Update visible (it times out by itself), only drop the service
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val WAITING_ID = 4711
    }
}
