package dev.rollink.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.rollink.chat.domain.ConversationAccess
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.service.Notifications
import dev.rollink.chat.ui.AuthScreen
import dev.rollink.chat.ui.ChatScreen
import dev.rollink.chat.ui.ConversationListScreen
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.ui.RollinkTheme
import dev.rollink.chat.ui.SettingsDialog

class MainActivity : ComponentActivity() {
    /**
     * Conversation requested by a notification tap. Kept here (not in the view model) so a
     * cold start and an already-running app take exactly the same path.
     */
    internal val pendingConversation = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingConversation.value = conversationFrom(intent)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            // App bar is dark teal in both themes, so status bar icons stay light.
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = !night
        }
        setContent {
            RollinkTheme {
                Root(pendingConversation = pendingConversation)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app means the reply is on screen; a notification left behind is stale.
        (application as App).container.notifications.clearAll()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        conversationFrom(intent)?.let { pendingConversation.value = it }
    }

    /**
     * The activity is exported, so the id in the intent is untrusted input: another app can
     * send any string. Drop it here when this account provably does not own it; while the
     * profile is still loading the id is kept and checked again once the session is ready.
     */
    internal fun conversationFrom(intent: Intent?): String? {
        val session = (application as App).container.repo.state.value
        return ConversationAccess.resolve(
            requested = intent?.getStringExtra(Notifications.EXTRA_CONVERSATION_ID),
            ownedIds = session.conversations.map { it.id },
            sessionReady = session.phase == Phase.CHAT,
        )
    }
}

@Composable
private fun Root(pendingConversation: MutableState<String?> = mutableStateOf(null), vm: ChatViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    // A notification tap is consumed once the session is ready: opening it earlier would
    // race the profile load and drop the request.
    LaunchedEffect(pendingConversation.value, state.phase) {
        val target = pendingConversation.value ?: return@LaunchedEffect
        if (state.phase == Phase.CHAT) {
            // Checked again here because an id kept while the profile was loading belongs to
            // whichever account signs in next, not to the one that was asked for.
            val accepted = ConversationAccess.resolve(
                requested = target,
                ownedIds = state.conversations.map { it.id },
                sessionReady = true,
            )
            pendingConversation.value = null
            accepted?.let(vm::openConversation)
        }
    }

    when (state.phase) {
        Phase.LOADING -> Splash()
        Phase.AUTH -> AuthScreen(state = state, onLogin = vm::login)
        Phase.CHAT -> {
            RequestNotificationsPermission()
            when (state.screen) {
                Screen.LIST -> ConversationListScreen(
                    state = state,
                    onOpen = vm::openConversation,
                    onNew = vm::newConversation,
                    onDelete = vm::deleteConversation,
                    onDeleteMany = vm::deleteConversations,
                    onRename = vm::renameConversation,
                    onOpenSettings = { settingsOpen = true },
                    onRefresh = vm::refreshConversations,
                )
                Screen.CHAT -> ChatScreen(
                    state = state,
                    onSend = vm::send,
                    onSendAttachments = vm::sendWithAttachments,
                    onDraftChange = vm::setDraft,
                    onResend = vm::resend,
                    onOpenSettings = { settingsOpen = true },
                    onDismissBanner = vm::clearBanner,
                    onStartFresh = vm::startFreshConversation,
                    onBack = vm::showList,
                    onLoadOlder = vm::loadOlder,
                    onPauseAgent = vm::pauseAgent,
                    onResumeAgent = vm::resumeAgent,
                )
            }
            if (settingsOpen) {
                SettingsDialog(
                    state = state,
                    onDismiss = { settingsOpen = false },
                    onToggleBackground = vm::setBackgroundEnabled,
                    onLogout = {
                        settingsOpen = false
                        vm.logout()
                    },
                    onStartFresh = {
                        settingsOpen = false
                        vm.startFreshConversation()
                    },
                    onRefresh = vm::refresh,
                    onToggleMemory = vm::setMemoryEnabled,
                )
            }
        }
    }
}

@Composable
private fun Splash() {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier.fillMaxSize().background(palette.brand),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = stringResource(R.string.app_name),
            style = TextStyle(
                color = palette.textOnBrand,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun RequestNotificationsPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
