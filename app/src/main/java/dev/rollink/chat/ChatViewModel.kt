package dev.rollink.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.rollink.chat.domain.OutgoingAttachment
import dev.rollink.chat.service.ChatService
import kotlinx.coroutines.launch

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as App).container

    val state = container.repo.state

    fun login(token: String) = container.repo.login(token)

    fun send(text: String) = container.repo.send(text)

    fun sendWithAttachments(text: String, attachments: List<OutgoingAttachment>) =
        container.repo.send(text, attachments)

    fun setDraft(text: String) = container.repo.setDraft(text)

    fun resend(messageId: String) = container.repo.resend(messageId)

    fun editFailedMessage(messageId: String, text: String) = container.repo.editFailedMessage(messageId, text)

    fun deleteMessage(messageId: String): Boolean = container.repo.deleteMessage(messageId)

    fun cancelUpload() = container.repo.cancelUpload()

    fun pauseAgent() = container.repo.pauseAgent()

    fun resumeAgent() = container.repo.resumeAgent()

    fun logout() {
        ChatService.stop(getApplication())
        container.repo.logout()
    }

    fun setBackgroundEnabled(enabled: Boolean) {
        container.repo.setBackgroundEnabled(enabled)
        // Starting while the app is open would leave a persistent notification on screen.
        // onActivityPaused starts it at the moment the app actually goes to the background.
        if (!enabled) ChatService.stop(getApplication())
    }

    fun noteNotificationsBlocked() = container.repo.noteNotificationsBlocked()

    fun startFreshConversation() = container.repo.startFreshConversation()

    fun showList() = container.repo.showList()

    fun refreshConversations() = container.repo.refreshConversations()

    fun openConversation(id: String) = container.repo.openConversation(id)

    fun newConversation() = container.repo.newConversation()

    fun deleteConversation(id: String) = container.repo.deleteConversation(id)

    fun deleteConversations(ids: Set<String>) = container.repo.deleteConversations(ids)

    fun renameConversation(id: String, title: String) = container.repo.renameConversation(id, title)

    fun setPinned(id: String, pinned: Boolean) = container.repo.setPinned(id, pinned)

    fun setArchived(id: String, archived: Boolean) = container.repo.setArchived(id, archived)

    fun clearBanner() = container.repo.clearBanner()

    fun loadOlder() = container.repo.loadOlderMessages()

    fun setMemoryEnabled(enabled: Boolean) = container.repo.setMemoryEnabled(enabled)

    fun refresh() {
        viewModelScope.launch {
            runCatching { container.repo.syncNow() }
        }
    }
}
