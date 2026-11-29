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

internal enum class BackgroundStart { STARTED, NOT_ALLOWED, REFUSED }

class App : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private var resumedActivities = 0

    /**
     * Resumed, not started: a screen-off or covered activity is paused but may still be
     * "started", and treating that as foreground suppressed the reply notification.
     */
    val isForeground: Boolean get() = resumedActivities > 0

    override fun onCreate() {
        super.onCreate()
        // Installed before anything else so a failure during startup still leaves a report.
        CrashReporter(CrashReporter.reportsDir(this)) {
            "versi=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) sdk=${Build.VERSION.SDK_INT}"
        }.install()
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) {
                resumedActivities++
                container.onActivityResumed()
            }

            override fun onActivityPaused(activity: Activity) {
                resumedActivities = (resumedActivities - 1).coerceAtLeast(0)
                if (resumedActivities == 0) {
                    // Android 12+ refuses a foreground service started from onStop (the app
                    // is already background). onPause still counts as foreground, so the
                    // socket service must be started here or background replies never arrive.
                    container.onActivityPaused()
                }
            }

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

    /** Set when the platform refuses the pause-time start; the service then stays up. */
    private var keepServiceRunning = false

    /**
     * Called from `onPause`, while the activity is still foreground. Starting the service
     * from `onStop` is refused on Android 12+, which silently disabled background replies.
     */
    fun onActivityPaused() {
        val result = startBackgroundServiceIfAllowed(
            isSignedIn = repo.isSignedIn(),
            backgroundEnabled = repo.state.value.backgroundEnabled,
        )
        if (result == BackgroundStart.REFUSED) {
            // Some OEM builds still refuse a pause-time start. Keeping the service alive
            // from the next resume is the only way left to deliver replies in the background.
            keepServiceRunning = true
            repo.noteBackgroundUnavailable()
        }
    }

    internal fun startBackgroundServiceIfAllowed(isSignedIn: Boolean, backgroundEnabled: Boolean): BackgroundStart {
        if (!isSignedIn || !backgroundEnabled) return BackgroundStart.NOT_ALLOWED
        return if (ChatService.start(context.applicationContext as App)) {
            BackgroundStart.STARTED
        } else {
            BackgroundStart.REFUSED
        }
    }

    fun onActivityResumed() {
        val app = context.applicationContext as App
        if (keepServiceRunning && repo.isSignedIn() && repo.state.value.backgroundEnabled) {
            ChatService.start(app)
        } else {
            ChatService.stop(app)
        }
        repo.onForeground()
    }
}
