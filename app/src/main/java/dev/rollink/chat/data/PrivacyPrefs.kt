package dev.rollink.chat.data

import android.content.Context

/**
 * Device-local privacy switches. They are intentionally not part of the encrypted profile:
 * they must be readable before login and must never be uploaded.
 */
class PrivacyPrefs(
    context: Context,
    prefsName: String = "privacy",
) {
    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    var secureScreen: Boolean
        get() = prefs.getBoolean(KEY_SECURE_SCREEN, false)
        set(value) = prefs.edit().putBoolean(KEY_SECURE_SCREEN, value).apply()

    var hideNotificationPreview: Boolean
        get() = prefs.getBoolean(KEY_HIDE_NOTIFICATION_PREVIEW, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_NOTIFICATION_PREVIEW, value).apply()

    private companion object {
        const val KEY_SECURE_SCREEN = "secure_screen"
        const val KEY_HIDE_NOTIFICATION_PREVIEW = "hide_notification_preview"
    }
}
