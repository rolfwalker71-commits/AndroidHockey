package ch.rolfwalker.hockey.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.widget.Widgets
import kotlinx.coroutines.launch

/** Exact alarm before face-off → start following the game (exact alarms may start foreground services). */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION) Tracker.ensureRunning(context)
    }

    companion object {
        const val ACTION = "ch.rolfwalker.hockey.FACEOFF"
    }
}

/** Reboot / app update: alarms are gone, schedule again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Tracker.schedulePeriodic(context)
        val pending = goAsync()
        AppState.scope.launchSafe { try { Tracker.scheduleAlarms(context) } finally { pending.finish() } }
    }
}

/** Every 15 min: safety-net poll, alarm refresh, widget refresh. */
class PollWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val r = runCatching { Tracker.poll(applicationContext) }.getOrNull()
        runCatching { Tracker.scheduleAlarms(applicationContext) }
        Widgets.updateAll(applicationContext)
        if (r?.active == true) Tracker.ensureRunning(applicationContext)
        return Result.success()
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchSafe(block: suspend () -> Unit) =
    launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { block() } }
