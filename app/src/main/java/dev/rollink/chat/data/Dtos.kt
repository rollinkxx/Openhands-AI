package dev.rollink.chat.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class UserMe(
    val id: String? = null,
    val email: String? = null,
    @SerialName("org_id") val orgId: String? = null,
)

@Serializable
sealed interface ContentPart

@Serializable
@SerialName("text")
data class TextPart(val text: String) : ContentPart

@Serializable
@SerialName("image")
data class ImagePart(@SerialName("image_urls") val imageUrls: List<String>) : ContentPart

@Serializable
data class SendMessageRequest(
    val role: String = "user",
    val content: List<ContentPart>,
    val run: Boolean = true,
)

@Serializable
data class StartConversationRequest(
    /**
     * Null starts a fresh conversation. A non-null id asks the server to
     * re-provision that existing conversation, so a new chat must leave it null.
     */
    @SerialName("conversation_id") val conversationId: String? = null,
    /** Reuse an existing sandbox so a new conversation starts fast and cheap. */
    @SerialName("sandbox_id") val sandboxId: String? = null,
    @SerialName("initial_message") val initialMessage: SendMessageRequest? = null,
    /** Appended to the system prompt; used to share memory across conversations. */
    @SerialName("system_message_suffix") val systemMessageSuffix: String? = null,
)

@Serializable
data class StartTask(
    val id: String,
    val status: String,
    @SerialName("app_conversation_id") val appConversationId: String? = null,
    @SerialName("sandbox_id") val sandboxId: String? = null,
    @SerialName("agent_server_url") val agentServerUrl: String? = null,
    val detail: String? = null,
)

@Serializable
data class AppRepository(
    val repository: String? = null,
    val branch: String? = null,
    @SerialName("git_provider") val gitProvider: String? = null,
    val status: String? = null,
    val primary: Boolean = false,
    val path: String? = null,
    val folder: String? = null,
    val error: String? = null,
)

@Serializable
data class AppConversation(
    val id: String,
    @SerialName("sandbox_id") val sandboxId: String? = null,
    @SerialName("sandbox_status") val sandboxStatus: String? = null,
    @SerialName("execution_status") val executionStatus: String? = null,
    @SerialName("conversation_url") val conversationUrl: String? = null,
    @SerialName("session_api_key") val sessionApiKey: String? = null,
    val title: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("selected_repository") val selectedRepository: String? = null,
    @SerialName("selected_branch") val selectedBranch: String? = null,
    @SerialName("git_provider") val gitProvider: String? = null,
    val repositories: List<AppRepository> = emptyList(),
    @SerialName("additional_repositories") val additionalRepositories: List<AppRepository> = emptyList(),
)

@Serializable
data class UpdateAppConversationRequest(
    val title: String? = null,
)

@Serializable
data class UserSettings(
    @SerialName("enable_memory_context") val enableMemoryContext: Boolean = false,
    @SerialName("memory_context") val memoryContext: String? = null,
)

@Serializable
data class AppConversationPage(
    val items: List<AppConversation> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)

@Serializable
data class Sandbox(
    val id: String,
    val status: String,
    @SerialName("session_api_key") val sessionApiKey: String? = null,
)

@Serializable
data class SendMessageResponse(
    val success: Boolean = false,
    @SerialName("sandbox_status") val sandboxStatus: String? = null,
    val message: String? = null,
)

@Serializable
data class EventPage(
    val items: List<JsonObject> = emptyList(),
    @SerialName("next_page_id") val nextPageId: String? = null,
)

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data object Unauthorized : ApiResult<Nothing>

    /**
     * A non-2xx answer. Rate-limit metadata is kept when the server sent it, so the caller can
     * show a reset time instead of a bare "HTTP 429".
     */
    data class Http(
        val code: Int,
        val body: String,
        val retryAfter: String? = null,
        val rateLimitRemaining: Int? = null,
        val rateLimitResetMs: Long? = null,
        val rateLimitLimit: Int? = null,
    ) : ApiResult<Nothing>

    data class Network(val cause: Throwable) : ApiResult<Nothing>
    data class Decode(val cause: Throwable) : ApiResult<Nothing>
}
