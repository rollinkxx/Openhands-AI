package dev.rollink.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.rollink.chat.data.AppPrefs
import dev.rollink.chat.data.PrivacyPrefs
import dev.rollink.chat.domain.ConversationAccess
import dev.rollink.chat.domain.Phase
import dev.rollink.chat.domain.Screen
import dev.rollink.chat.service.Notifications
import dev.rollink.chat.ui.AuthScreen
import dev.rollink.chat.ui.ChatScreen
import dev.rollink.chat.ui.ConversationListScreen
import dev.rollink.chat.ui.LocalPalette
import dev.rollink.chat.ui.OnboardingScreen
import dev.rollink.chat.ui.RollinkTheme
import dev.rollink.chat.ui.SettingsDialog

class MainActivity : ComponentActivity() {
    /**
     * Conversation requested by a notification tap. Kept here (not in the view model) so a
     * cold start and an already-running app take exactly the same path.
     */
    internal val pendingConversation = mutableStateOf<String?>(null)

    /** Text handed over by ACTION_SEND, waiting for a conversation to receive it as a draft. */
    internal val pendingShareText = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingConversation.value = conversationFrom(intent)
        pendingShareText.value = sharedTextForCreate(intent, hasSavedState = savedInstanceState != null)
        if (PrivacyPrefs(this).secureScreen) {
            window.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
            )
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val prefs = AppPrefs(this)
        val dark = when (prefs.themeMode) {
            AppPrefs.ThemeMode.SYSTEM -> night
            AppPrefs.ThemeMode.LIGHT -> false
            AppPrefs.ThemeMode.DARK -> true
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            // App bar is dark teal in both themes, so status bar icons stay light.
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = !dark
        }
        setContent {
            val appearance = remember { AppPrefs(this@MainActivity) }
            val darkTheme = when (appearance.themeMode) {
                AppPrefs.ThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppPrefs.ThemeMode.LIGHT -> false
                AppPrefs.ThemeMode.DARK -> true
            }
            RollinkTheme(darkTheme = darkTheme, fontScale = appearance.fontScale) {
                Root(pendingConversation = pendingConversation, pendingShareText = pendingShareText)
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
        // A notification tap is not a share, so an earlier pending share must survive it.
        sharedTextFrom(intent)?.let { pendingShareText.value = it }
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

/** Longer shares are cut instead of being pasted into the composer as a wall of text. */
internal const val MAX_SHARED_TEXT = 20_000

/** Shared text is untrusted input from another app: trim it, reject blanks, cap the length. */
internal fun sanitizeSharedText(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    return if (text.length > MAX_SHARED_TEXT) text.take(MAX_SHARED_TEXT) else text
}

/** Reads ACTION_SEND text/plain. A malformed extra is ignored instead of crashing the app. */
internal fun sharedTextFrom(intent: Intent?): String? {
    if (intent == null || intent.action != Intent.ACTION_SEND) return null
    if (intent.type?.startsWith("text/") != true) return null
    val raw = runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() }.getOrNull()
    return sanitizeSharedText(raw)
}

/**
 * Reads the share only on a fresh create. A recreated activity (rotation, process restore) still
 * holds the original ACTION_SEND intent while the draft already carries its text, so reading it
 * again would append the same text a second time.
 */
internal fun sharedTextForCreate(intent: Intent?, hasSavedState: Boolean): String? =
    if (hasSavedState) null else sharedTextFrom(intent)

/** Appends to what the user already typed instead of silently replacing that draft. */
internal fun draftWithSharedText(existing: String, shared: String): String {
    val current = existing.trimEnd()
    val merged = if (current.isBlank()) shared else "$current\n\n$shared"
    return merged.take(MAX_SHARED_TEXT)
}

/** What a pending share should do in the current screen state. */
internal sealed interface ShareAction {
    data object Wait : ShareAction

    data class Open(val conversationId: String) : ShareAction

    data class Apply(val draft: String) : ShareAction
}

/**
 * A share waits for a signed-in session with an active conversation, opens that conversation
 * when the list is showing, and otherwise merges into the composer draft. Kept pure so the
 * decision is testable without a live Compose tree.
 */
internal fun shareAction(
    shared: String?,
    phase: Phase,
    screen: Screen,
    activeConversationId: String?,
    loadingHistory: Boolean,
    draft: String,
): ShareAction = when {
    shared == null || phase != Phase.CHAT -> ShareAction.Wait
    activeConversationId == null -> ShareAction.Wait
    // The activation's own draft load would overwrite a draft written before it ends.
    loadingHistory -> ShareAction.Wait
    screen != Screen.CHAT -> ShareAction.Open(activeConversationId)
    else -> ShareAction.Apply(draftWithSharedText(draft, shared))
}

/** Applies [shareAction] to the screen; the share never sends, it only becomes a draft. */
@Composable
internal fun ShareDraftEffect(
    pending: MutableState<String?>,
    phase: Phase,
    screen: Screen,
    activeConversationId: String?,
    loadingHistory: Boolean,
    draft: String,
    onOpenConversation: (String) -> Unit,
    onSetDraft: (String) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(pending.value, phase, screen, activeConversationId, loadingHistory, draft) {
        when (
            val action = shareAction(
                shared = pending.value,
                phase = phase,
                screen = screen,
                activeConversationId = activeConversationId,
                loadingHistory = loadingHistory,
                draft = draft,
            )
        ) {
            ShareAction.Wait -> Unit
            is ShareAction.Open -> onOpenConversation(action.conversationId)
            is ShareAction.Apply -> {
                pending.value = null
                onSetDraft(action.draft)
                Toast.makeText(context, R.string.share_draft_saved, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun Root(
    pendingConversation: MutableState<String?> = mutableStateOf(null),
    pendingShareText: MutableState<String?> = mutableStateOf(null),
    vm: ChatViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val onboardingContext = LocalContext.current
    val onboardingPrefs = remember(onboardingContext) { AppPrefs(onboardingContext) }
    var onboardingSeen by rememberSaveable { mutableStateOf(onboardingPrefs.onboardingSeen) }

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

    ShareDraftEffect(
        pending = pendingShareText,
        phase = state.phase,
        screen = state.screen,
        activeConversationId = state.activeConversationId,
        loadingHistory = state.loadingHistory,
        draft = state.draft,
        onOpenConversation = vm::openConversation,
        onSetDraft = vm::setDraft,
    )

    when (state.phase) {
        Phase.LOADING -> Splash()
        Phase.AUTH -> if (onboardingSeen) {
            AuthScreen(state = state, onLogin = vm::login)
        } else {
            OnboardingScreen(
                onDone = {
                    onboardingPrefs.onboardingSeen = true
                    onboardingSeen = true
                },
            )
        }
        Phase.CHAT -> {
            RequestNotificationsPermission(onDenied = vm::noteNotificationsBlocked)
            val listPane: @Composable (Modifier) -> Unit = { modifier ->
                ConversationListScreen(
                    state = state,
                    onOpen = vm::openConversation,
                    onNew = vm::newConversation,
                    onDelete = vm::deleteConversation,
                    onDeleteMany = vm::deleteConversations,
                    onRename = vm::renameConversation,
                    onOpenSettings = { settingsOpen = true },
                    onRefresh = vm::refreshConversations,
                    onSetPinned = vm::setPinned,
                    onSetArchived = vm::setArchived,
                    modifier = modifier,
                )
            }
            val chatPane: @Composable (Modifier) -> Unit = { modifier ->
                ChatScreen(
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
                    onDeleteMessage = vm::deleteMessage,
                    onCancelUpload = vm::cancelUpload,
                    modifier = modifier,
                )
            }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                if (maxWidth >= 840.dp) {
                    Row(Modifier.fillMaxSize()) {
                        listPane(Modifier.width(360.dp))
                        Box(Modifier.weight(1f)) {
                            if (state.screen == Screen.CHAT) {
                                chatPane(Modifier.fillMaxSize())
                            } else {
                                ChatPanePlaceholder()
                            }
                        }
                    }
                } else {
                    when (state.screen) {
                        Screen.LIST -> listPane(Modifier.fillMaxSize())
                        Screen.CHAT -> chatPane(Modifier.fillMaxSize())
                    }
                }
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
private fun ChatPanePlaceholder() {
    val palette = LocalPalette.current
    Box(
        modifier = Modifier.fillMaxSize().background(palette.background).padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = stringResource(R.string.chat_pick_conversation),
            style = TextStyle(color = palette.textSecondary, fontSize = 14.sp),
        )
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
private fun RequestNotificationsPermission(onDenied: () -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) onDenied()
    }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
