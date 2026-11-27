package dev.rollink.chat

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import dev.rollink.chat.data.ApiClient
import dev.rollink.chat.data.ConversationRepository
import dev.rollink.chat.data.DataUriFetcher
import dev.rollink.chat.data.SessionSocket
import dev.rollink.chat.data.TokenStore
import dev.rollink.chat.service.ChatService
import dev.rollink.chat.service.Notifications
import dev.rollink.chat.service.SyncWorker
import dev.rollink.chat.util.CrashReporter
import dev.rollink.chat.util.HttpDispatchers
import dev.rollink.chat.util.Logx
import okhttp3.OkHttpClient

class App : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private var startedActivities = 0

    val isForeground: Boolean get() = startedActivities > 0

    override fun onCreate() {
        super.onCreate()
        // Installed before anything else so a failure during startup still leaves a report.
        CrashReporter(CrashReporter.reportsDir(this)) {
            "versi=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) sdk=${Build.VERSION.SDK_INT}"
        }.install()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                container.onForegroundChanged(true)
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
                if (startedActivities == 0) container.onForegroundChanged(false)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        container.repo.start()
        runCatching { SyncWorker.schedule(this) }.onFailure {
            Logx.e("App", "penjadwalan SyncWorker gagal", it)
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(DataUriFetcher.Factory()) }
        .okHttpClient(imageHttpClient())
        .crossfade(true)
        .build()

    private fun imageHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .dispatcher(HttpDispatchers.logging("coil-http"))
        .build()
}

class AppContainer(private val context: android.content.Context) {
    private val json = ApiClient.defaultJson()
    private val client = ApiClient.defaultClient()

    val api = ApiClient(client = client, json = json)
    val tokens = TokenStore(context)
    val notifications = Notifications(context)
    val socket = SessionSocket(client, json)
    val repo = ConversationRepository(
        context = context,
        api = api,
        tokens = tokens,
        socket = socket,
        isAppForeground = { (context.applicationContext as App).isForeground },
    )

    init {
        notifications.ensureChannels()
    }

    fun onForegroundChanged(foreground: Boolean) {
        val app = context.applicationContext as App
        if (foreground) {
            ChatService.stop(app)
        } else if (repo.isSignedIn() && repo.state.value.backgroundEnabled) {
            // Android 12+ can refuse a foreground service started from the background. That
            // is a real limitation, so it is reported instead of disappearing silently.
            if (!ChatService.start(app)) repo.noteBackgroundUnavailable()
        }
    }
}
