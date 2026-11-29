package dev.rollink.chat.data

import android.annotation.SuppressLint
import android.content.Context
import dev.rollink.chat.domain.ConversationMeta
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/**
 * Everything needed to resume the same conversation, sealed with a key that never
 * leaves the Android keystore. Backups are disabled, so this blob cannot leak off-device.
 */
class TokenStore(
    context: Context,
    private val secretBox: SecretBox = Crypto,
    prefsName: String = DEFAULT_PREFS,
) {
    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private val json = ApiClient.defaultJson()

    @Serializable
    data class Profile(
        val token: String,
        val userId: String,
        val email: String? = null,
        val profileId: String = "",
        /** One sandbox is reused by every conversation of this account. */
        val sandboxId: String? = null,
        val conversations: List<ConversationMeta> = emptyList(),
        val activeConversationId: String? = null,
        val backgroundEnabled: Boolean = true,
        /** 0 = cursor written by builds that used the device clock; reset on upgrade. */
        val cursorVersion: Int = 0,
        // Legacy single-conversation fields, kept so upgrades keep working.
        val conversationId: String? = null,
        val conversationUrl: String? = null,
        val lastEventTs: Long = 0,
    ) {
        /** Folds a pre-0.2.0 single-conversation profile into the list model. */
        fun migrate(): Profile {
            val resetSummaryClock = cursorVersion < CURSOR_VERSION
            val migrated = conversations.map { meta ->
                val base = if (resetSummaryClock) {
                    meta.copy(
                        summaryFetchedAt = 0,
                        summaryFailures = 0,
                        nextSummaryAttemptAt = 0,
                    )
                } else {
                    meta
                }
                if (base.lastSeenAgentReplyAt == 0L && !base.unread) {
                    base.copy(lastSeenAgentReplyAt = base.lastReplyAt)
                } else {
                    base
                }
            }
            if (conversations.isNotEmpty() || conversationId.isNullOrBlank()) {
                return copy(
                    conversations = migrated,
                    cursorVersion = maxOf(cursorVersion, CURSOR_VERSION),
                )
            }
            val legacy = ConversationMeta(
                id = conversationId,
                title = "Percakapan",
                lastEventTs = if (cursorVersion >= 2) lastEventTs else 0,
            )
            return copy(
                conversations = listOf(legacy),
                activeConversationId = legacy.id,
                conversationId = null,
                lastEventTs = 0,
                cursorVersion = maxOf(cursorVersion, CURSOR_VERSION),
            )
        }
    }

    fun load(): Profile? {
        val sealed = prefs.getString(KEY, null) ?: return null
        val plain = secretBox.open(sealed) ?: return null
        return runCatching { json.decodeFromString<Profile>(plain) }.getOrNull()
    }

    fun save(profile: Profile) {
        prefs.edit().putString(KEY, secretBox.seal(json.encodeToString(profile))).apply()
    }

    @SuppressLint("ApplySharedPref")
    fun clear() {
        // commit(), not apply(): a process killed right after logout must not keep the token.
        prefs.edit().remove(KEY).commit()
    }

    companion object {
        const val CURSOR_VERSION = 3
        private const val DEFAULT_PREFS = "rollink.profile"
        private const val KEY = "profile.v1"
    }
}
