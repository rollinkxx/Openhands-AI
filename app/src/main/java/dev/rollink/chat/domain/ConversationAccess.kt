package dev.rollink.chat.domain

/**
 * A conversation id arriving from an activity intent is untrusted input: the launcher activity
 * is exported, so any app on the device can put any string in `CONVERSATION_ID`.
 */
object ConversationAccess {

    /**
     * The id to open, or null when the request must be dropped.
     *
     * [sessionReady] is false while the profile is still loading. The owned list is not
     * authoritative then, so the request is kept and checked again once the session is ready.
     * Once ready, an empty list is authoritative: an account with no conversations owns no ids.
     */
    fun resolve(requested: String?, ownedIds: Collection<String>, sessionReady: Boolean): String? {
        val id = requested?.takeIf { it.isNotBlank() } ?: return null
        if (!sessionReady) return id
        return id.takeIf { ownedIds.contains(it) }
    }
}
