package ch.rolfwalker.hockey

import android.app.Application
import android.content.Context
import ch.rolfwalker.hockey.core.AppState
import ch.rolfwalker.hockey.core.Api
import ch.rolfwalker.hockey.core.DiskCache
import ch.rolfwalker.hockey.core.Logos
import ch.rolfwalker.hockey.core.Prefs
import ch.rolfwalker.hockey.notify.Notifier
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory

class HockeyApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        ensureInit(this)
        Notifier.createChannels(this)
        if (BuildConfig.DEBUG) mainThreadWatchdog()
    }

    /** Debug: logs the main thread's stack whenever it is blocked for more than 700 ms. */
    private fun mainThreadWatchdog() {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        Thread {
            while (true) {
                val done = java.util.concurrent.atomic.AtomicBoolean(false)
                handler.post { done.set(true) }
                Thread.sleep(700)
                if (!done.get()) {
                    val st = android.os.Looper.getMainLooper().thread.stackTrace.take(25).joinToString("\n  at ")
                    android.util.Log.w("Watchdog", "main thread blocked:\n  at $st")
                    while (!done.get()) Thread.sleep(50)
                }
            }
        }.apply { isDaemon = true; name = "watchdog" }.start()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context).components { add(OkHttpNetworkFetcherFactory(callFactory = { Api.client })) }.build()

    companion object {
        @Volatile private var initialised = false

        /** Idempotent – widgets and receivers may run before any activity. */
        fun ensureInit(context: Context) {
            if (initialised) return
            synchronized(this) {
                if (initialised) return
                Prefs.init(context)
                DiskCache.init(context)
                Logos.init(context)
                AppState.init(context)
                initialised = true
            }
        }
    }
}
