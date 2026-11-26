package dev.rollink.chat.domain

import java.util.UUID

/**
 * Stable per-person conversation id.
 *
 * Derived from the signed-in OpenHands user id (not the token, so token rotation
 * does not break continuity) and a per-install profile id. Two people on the same
 * account still get different conversations, and a reinstall can recover the same
 * one when the profile id is restored.
 */
object ConversationId {
    private val NAMESPACE: UUID = UUID.fromString("6f8f1c2e-3b7a-4d59-9c1e-0a5b8d2f7c31")

    fun derive(userId: String, profileId: String): String =
        UUID.nameUUIDFromBytes("$NAMESPACE:v1:$userId:$profileId".toByteArray(Charsets.UTF_8))
            .toString()
}
