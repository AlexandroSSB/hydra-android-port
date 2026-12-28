package com.hydralauncher.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.hydralauncher.android.core.GameSummary
import com.hydralauncher.android.core.HydraEndpoints
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.HydraLocale
import com.hydralauncher.android.ui.i18n.HydraStrings
import com.hydralauncher.android.ui.i18n.LocalStrings
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.AnalogStickNavigator
import com.hydralauncher.android.ui.input.ControllerEditHost
import com.hydralauncher.android.ui.input.ControllerHint
import com.hydralauncher.android.ui.input.ControllerHintBar
import com.hydralauncher.android.ui.input.ControllerScrollBus
import com.hydralauncher.android.ui.input.GamepadDiagnosticsBus
import com.hydralauncher.android.ui.input.HydraFocusTracker
import com.hydralauncher.android.ui.input.LocalControllerEditHost
import com.hydralauncher.android.ui.input.LocalControllerScrollBus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.screens.AuthWebViewOverlay
import com.hydralauncher.android.ui.screens.CatalogueScreen
import com.hydralauncher.android.ui.screens.DownloadsScreen
import com.hydralauncher.android.ui.screens.GameDetailsScreen
import com.hydralauncher.android.ui.screens.HomeScreen
import com.hydralauncher.android.ui.screens.LibraryScreen
import com.hydralauncher.android.ui.screens.SettingsScreen
import com.hydralauncher.android.ui.screens.SocialScreen
import com.hydralauncher.android.ui.screens.SourcesBrowserOverlay
import com.hydralauncher.android.ui.screens.SourcesScreen
import com.hydralauncher.android.ui.theme.HydraColors
import com.hydralauncher.android.ui.theme.HydraTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

enum class HydraTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    CATALOGUE("Catalogue", Icons.Default.Explore),
    LIBRARY("Library", Icons.AutoMirrored.Filled.LibraryBooks),
    DOWNLOADS("Downloads", Icons.Default.CloudDownload),
    SOURCES("Sources", Icons.Default.RssFeed),
    SOCIAL("Social", Icons.Default.Group),
    SETTINGS("Settings", Icons.Default.Settings);

    fun title(s: HydraStrings): String = when (this) {
        HOME -> s.tabHome
        CATALOGUE -> s.tabCatalogue
        LIBRARY -> s.tabLibrary
        DOWNLOADS -> s.tabDownloads
        SOURCES -> s.tabSources
        SOCIAL -> s.tabSocial
        SETTINGS -> s.tabSettings
    }
}

class MainActivity : ComponentActivity() {
    private val scrollBus = ControllerScrollBus()
    private val editHost = ControllerEditHost()
    private val consumedDownKeys = mutableSetOf<Int>()
    private var isOverlayOpenFlag = false
    private var isAuthWebViewOpenFlag = false
    private var isEditingTextFlag = false
    private var onTabStep: ((Int) -> Unit)? = null
    private var onTriggerStep: ((Int) -> Unit)? = null
    private var onBackPressedCustom: (() -> Boolean)? = null
    private var onDismissEdit: ((Int) -> Unit)? = null
    private var onPrimaryX: (() -> Unit)? = null
    private var onActionY: (() -> Unit)? = null
    private var onToggleRailSelect: (() -> Unit)? = null
    private var onStartDownloads: (() -> Unit)? = null
    private var onRecoverFocus: (() -> Unit)? = null
    private var onStorageRefresh: (() -> Unit)? = null
    private var onWindowFocusGain: (() -> Unit)? = null
    private var onOpenGameDeepLink: ((GameSummary) -> Unit)? = null
    private var onOpenProfileDeepLink: (() -> Unit)? = null
    private var onOpenSourcesDeepLink: ((String?) -> Unit)? = null
    private var pendingSourcesDeepLink: Pair<Boolean, String?>? = null
    private var pendingOpenDownloads = false
    private var deepLinkHandledStartup = false
    private var lastTriggerLeftMs: Long = 0L
    private var lastTriggerRightMs: Long = 0L
    private var lastAnalogDirMs: Long = 0L
    private var lastAnalogKeyCode: Int = 0
    private var dispatchingSyntheticDir = false

    private fun dispatchDirectionalKey(dir: FocusDirection) {
        if (isFinishing || isDestroyed || !hasWindowFocus()) return
        val keyCode = when (dir) {
            FocusDirection.Left -> KeyEvent.KEYCODE_DPAD_LEFT
            FocusDirection.Right -> KeyEvent.KEYCODE_DPAD_RIGHT
            FocusDirection.Up -> KeyEvent.KEYCODE_DPAD_UP
            FocusDirection.Down -> KeyEvent.KEYCODE_DPAD_DOWN
            else -> return
        }
        val now = SystemClock.uptimeMillis()
        lastAnalogDirMs = now
        lastAnalogKeyCode = keyCode
        dispatchingSyntheticDir = true
        try {
            dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        } finally {
            dispatchingSyntheticDir = false
        }
    }

    private val analogNav = AnalogStickNavigator(
        onDirection = { dir -> dispatchDirectionalKey(dir) },
        onRightStickScroll = { deltaPx -> scrollBus.emitDelta(deltaPx) },
        onTriggerStep = { delta -> dispatchTriggerStep(delta) },
    )

    private fun dispatchTriggerStep(delta: Int) {
        val now = SystemClock.uptimeMillis()
        if (delta < 0) {
            if (now - lastTriggerLeftMs < 180L) return
            lastTriggerLeftMs = now
        } else {
            if (now - lastTriggerRightMs < 180L) return
            lastTriggerRightMs = now
        }
        onTriggerStep?.invoke(delta)
    }

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val launchedFromHistory = (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !launchedFromHistory) {
            handleDeepLink(intent)
        }

        setContent {
            HydraTheme {
                val repo = remember { HydraRepository.instance }
                val prefs by repo.prefs.collectAsState()
                val config = LocalConfiguration.current
                val sysLocale = remember(config) {
                    if (config.locales.size() > 0) config.locales[0] else Locale.getDefault()
                }
                val resolvedLangCode = remember(prefs["language"], sysLocale) {
                    val prefLang = prefs["language"]?.jsonPrimitive?.contentOrNull
                    HydraLocale.resolveLangCode(prefLang, sysLocale).also { code ->
                        HydraLocale.currentCode = code
                        HydraLocale.current = if (code.startsWith("es", ignoreCase = true)) AppLang.ES else AppLang.EN
                    }
                }
                val strings = remember(resolvedLangCode) { HydraLocale.stringsForCode(resolvedLangCode) }
                val layoutDir = remember(resolvedLangCode) {
                    if (HydraLocale.languageInfo(resolvedLangCode).isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                }

                CompositionLocalProvider(
                    LocalStrings provides strings,
                    LocalLayoutDirection provides layoutDir,
                    LocalControllerScrollBus provides scrollBus,
                    LocalControllerEditHost provides editHost,
                ) {
                    val ready by repo.ready.collectAsState()
                    val initError by repo.initError.collectAsState()
                    val downloads by repo.downloads.collectAsState()
                    val auth by repo.auth.collectAsState()
                    val social by repo.social.collectAsState()
                    val postInstall by repo.postInstallState.collectAsState()
                    val snackbarHost = remember { SnackbarHostState() }
                    val ctx = LocalContext.current
                    val focusManager = LocalFocusManager.current
                    val inputModeManager = LocalInputModeManager.current
                    val railFocus = remember { FocusRequester() }

                    var activeTab by remember { mutableStateOf(HydraTab.HOME) }
                    var startupTabApplied by remember { mutableStateOf(false) }
                    var gameBackstack by remember { mutableStateOf<List<Pair<GameSummary, Boolean>>>(emptyList()) }
                    val selectedEntry = gameBackstack.lastOrNull()
                    val selectedGame = selectedEntry?.first
                    val selectedFromRandomizer = selectedEntry?.second == true
                    var openDownloadImmediately by remember { mutableStateOf(false) }
                    var hoveredGame by remember { mutableStateOf<GameSummary?>(null) }
                    var hoveredRailTab by remember { mutableStateOf<HydraTab?>(null) }
                    var overlayOpen by remember { mutableStateOf(false) }
                    var showAuthWebView by remember { mutableStateOf(false) }
                    var sourcesBrowserUrl by remember { mutableStateOf<String?>(null) }
                    var isEditingText by remember { mutableStateOf(false) }
                    var isCompactLayout by remember { mutableStateOf(false) }
                    var windowFocusTick by remember { mutableIntStateOf(0) }

                    var focusRequestToken by remember { mutableIntStateOf(0) }
                    var browserFocusToken by remember { mutableIntStateOf(0) }
                    var pendingSearchEdit by remember { mutableStateOf(false) }
                    var libraryMenuSignal by remember { mutableIntStateOf(0) }
                    var downloadModalSignal by remember { mutableIntStateOf(0) }
                    var downloadsActionSignal by remember { mutableIntStateOf(0) }
                    var downloadsMenuSignal by remember { mutableIntStateOf(0) }
                    var dismissOverlaySignal by remember { mutableIntStateOf(0) }
                    var dismissEditSignal by remember { mutableStateOf(Pair(0, 0)) }
                    var triggerStepSignal by remember { mutableStateOf(Pair(0, 0)) }
                    var overlayTabStepSignal by remember { mutableStateOf(Pair(0, 0)) }
                    var needsStorage by remember { mutableStateOf(!StorageHelper.hasStorageAccess(ctx)) }

                    fun switchToTab(tab: HydraTab, requestContentFocus: Boolean = true) {
                        if (isEditingText) {
                            editHost.dismissCurrent(0)
                        }
                        gameBackstack = emptyList()
                        openDownloadImmediately = false
                        hoveredGame = null
                        hoveredRailTab = null
                        overlayOpen = false
                        isEditingText = false
                        pendingSearchEdit = false
                        activeTab = tab
                        if (requestContentFocus) {
                            inputModeManager.requestInputMode(InputMode.Keyboard)
                            focusRequestToken++
                        }
                    }

                    fun pushGame(game: GameSummary, downloadImmediately: Boolean = false, fromRandomizer: Boolean = false) {
                        openDownloadImmediately = downloadImmediately
                        gameBackstack = (gameBackstack + (game to fromRandomizer)).takeLast(12)
                    }

                    fun popGame() {
                        val wasLast = gameBackstack.size <= 1
                        gameBackstack = if (gameBackstack.size > 1) gameBackstack.dropLast(1) else emptyList()
                        openDownloadImmediately = false
                        if (!wasLast) focusRequestToken++
                    }

                    fun exitRailToContent() {
                        hoveredRailTab = null
                        if (!focusManager.moveFocus(FocusDirection.Right)) {
                            focusRequestToken++
                        }
                    }

                    SideEffect {
                        isOverlayOpenFlag = overlayOpen || sourcesBrowserUrl != null
                        isAuthWebViewOpenFlag = showAuthWebView
                        isEditingTextFlag = isEditingText
                        onStorageRefresh = { needsStorage = !StorageHelper.hasStorageAccess(ctx) }
                        onWindowFocusGain = { windowFocusTick++ }
                        onOpenGameDeepLink = { g ->
                            deepLinkHandledStartup = true
                            pushGame(g)
                        }
                        onOpenProfileDeepLink = {
                            deepLinkHandledStartup = true
                            switchToTab(HydraTab.SOCIAL)
                        }
                        onOpenSourcesDeepLink = { browserUrl ->
                            deepLinkHandledStartup = true
                            switchToTab(HydraTab.SOURCES)
                            if (browserUrl != null) {
                                sourcesBrowserUrl = browserUrl
                            }
                        }
                        if (pendingOpenDownloads) {
                            pendingOpenDownloads = false
                            deepLinkHandledStartup = true
                            switchToTab(HydraTab.DOWNLOADS)
                        }
                        pendingSourcesDeepLink?.let { (_, browserUrl) ->
                            pendingSourcesDeepLink = null
                            deepLinkHandledStartup = true
                            switchToTab(HydraTab.SOURCES)
                            if (browserUrl != null) {
                                sourcesBrowserUrl = browserUrl
                            }
                        }
                        onDismissEdit = { dir ->
                            dismissEditSignal = Pair(dismissEditSignal.first + 1, dir)
                        }
                        onTabStep = { delta ->
                            if (!overlayOpen && !isEditingText) {
                                val tabs = HydraTab.entries
                                val next = (tabs.indexOf(activeTab) + delta + tabs.size) % tabs.size
                                switchToTab(tabs[next])
                            } else if (overlayOpen && !isEditingText) {
                                overlayTabStepSignal = Pair(overlayTabStepSignal.first + 1, delta)
                            }
                        }
                        onTriggerStep = { delta ->
                            if ((!overlayOpen || sourcesBrowserUrl != null) && !showAuthWebView && !isEditingText) {
                                triggerStepSignal = Pair(triggerStepSignal.first + 1, delta)
                            }
                        }
                        onToggleRailSelect = {
                            if (!overlayOpen && !isEditingText) {
                                if (hoveredRailTab != null) {
                                    exitRailToContent()
                                } else {
                                    runCatching { railFocus.requestFocus() }
                                }
                            }
                        }
                        onBackPressedCustom = {
                            when {
                                sourcesBrowserUrl != null -> {
                                    sourcesBrowserUrl = null
                                    true
                                }
                                showAuthWebView -> {
                                    showAuthWebView = false
                                    true
                                }
                                isEditingText -> {
                                    if (!editHost.dismissCurrent(0)) {
                                        dismissEditSignal = Pair(dismissEditSignal.first + 1, 0)
                                    }
                                    true
                                }
                                overlayOpen || postInstall != null -> {
                                    if (postInstall != null) {
                                        repo.dismissPostInstallState()
                                    } else {
                                        dismissOverlaySignal++
                                    }
                                    true
                                }
                                selectedGame != null -> {
                                    popGame()
                                    true
                                }
                                activeTab != HydraTab.HOME -> {
                                    switchToTab(HydraTab.HOME)
                                    true
                                }
                                else -> false
                            }
                        }
                        onPrimaryX = {
                            when {
                                overlayOpen || isEditingText -> {}
                                selectedGame != null -> downloadModalSignal++
                                hoveredGame != null -> {
                                    pushGame(hoveredGame!!, downloadImmediately = true)
                                }
                                activeTab == HydraTab.SOURCES -> lifecycleScope.launch { repo.syncSources() }
                                activeTab == HydraTab.DOWNLOADS -> downloadsActionSignal++
                            }
                        }
                        onActionY = {
                            if (!overlayOpen && !isEditingText && selectedGame == null) {
                                when {
                                    activeTab == HydraTab.LIBRARY && hoveredGame != null -> {
                                        libraryMenuSignal++
                                    }
                                    activeTab == HydraTab.DOWNLOADS -> {
                                        downloadsMenuSignal++
                                    }
                                    else -> {
                                        switchToTab(HydraTab.CATALOGUE, requestContentFocus = false)
                                        pendingSearchEdit = true
                                    }
                                }
                            }
                        }
                        onStartDownloads = {
                            if (!overlayOpen && !isEditingText) {
                                switchToTab(HydraTab.DOWNLOADS)
                            }
                        }
                        onRecoverFocus = {
                            inputModeManager.requestInputMode(InputMode.Keyboard)
                            if (sourcesBrowserUrl != null) {
                                browserFocusToken++
                            } else if (!showAuthWebView) {
                                focusRequestToken++
                            }
                        }
                    }

                    BackHandler(enabled = sourcesBrowserUrl != null || showAuthWebView || isEditingText || overlayOpen || selectedGame != null || activeTab != HydraTab.HOME) {
                        onBackPressedCustom?.invoke()
                    }

                    var hadRootOverlay by remember { mutableStateOf(false) }
                    val rootOverlayOpen = sourcesBrowserUrl != null || showAuthWebView || postInstall != null
                    LaunchedEffect(rootOverlayOpen) {
                        if (rootOverlayOpen) {
                            hadRootOverlay = true
                        } else if (hadRootOverlay) {
                            hadRootOverlay = false
                            focusRequestToken++
                        }
                    }

                    LaunchedEffect(auth.loggedIn) {
                        if (auth.loggedIn && showAuthWebView) {
                            showAuthWebView = false
                        }
                    }

                    LaunchedEffect(ready, prefs["startupTab"]) {
                        if (ready && !startupTabApplied && !deepLinkHandledStartup && gameBackstack.isEmpty()) {
                            val prefTab = prefs["startupTab"]?.jsonPrimitive?.contentOrNull
                            if (prefTab != null) {
                                startupTabApplied = true
                                val target = when (prefTab) {
                                    "catalogue" -> HydraTab.CATALOGUE
                                    "library" -> HydraTab.LIBRARY
                                    "downloads" -> HydraTab.DOWNLOADS
                                    else -> HydraTab.HOME
                                }
                                if (target != activeTab) {
                                    activeTab = target
                                    focusRequestToken++
                                }
                            }
                        }
                    }

                    LaunchedEffect(ready) {
                        inputModeManager.requestInputMode(InputMode.Keyboard)
                        if (ready && !overlayOpen && !isEditingText) {
                            focusRequestToken++
                        }
                    }

                    LaunchedEffect(windowFocusTick) {
                        if (windowFocusTick > 0) {
                            inputModeManager.requestInputMode(InputMode.Keyboard)
                        }
                    }

                    LaunchedEffect(Unit) {
                        repo.toast.collectLatest { msg ->
                            snackbarHost.currentSnackbarData?.dismiss()
                            snackbarHost.showSnackbar(msg, duration = SnackbarDuration.Short)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(HydraColors.DarkBackground)
                            .safeDrawingPadding()
                            .focusProperties { canFocus = !rootOverlayOpen },
                    ) {
                        when {
                            initError != null -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            if (S.lang == AppLang.ES) "Error en el núcleo nativo de Hydra" else "Hydra native core failed",
                                            color = HydraColors.Error,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(initError ?: "", color = HydraColors.Subtle, fontSize = 12.sp)
                                    }
                                }
                            }
                            !ready -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        CircularProgressIndicator(color = HydraColors.Teal, strokeWidth = 3.dp)
                                        Text(
                                            if (S.lang == AppLang.ES) "Iniciando el núcleo de Hydra..." else "Starting Hydra Rust core...",
                                            color = HydraColors.Subtle,
                                            fontSize = 13.sp,
                                        )
                                    }
                                }
                            }
                            else -> {
                                val contentSlot = remember {
                                    movableContentOf<Boolean> { compact ->
                                        val topGameEntry = gameBackstack.lastOrNull()
                                        MainContent(
                                            repo = repo,
                                            isCompact = compact,
                                            activeTab = activeTab,
                                            selectedGame = topGameEntry?.first,
                                            fromRandomizer = topGameEntry?.second == true,
                                            openDownloadImmediately = openDownloadImmediately,
                                            needsStorage = needsStorage,
                                            focusRequestToken = focusRequestToken,
                                            pendingSearchEdit = pendingSearchEdit,
                                            onPendingSearchEditConsumed = { pendingSearchEdit = false },
                                            libraryMenuSignal = libraryMenuSignal,
                                            downloadModalSignal = downloadModalSignal,
                                            downloadsActionSignal = downloadsActionSignal,
                                            downloadsMenuSignal = downloadsMenuSignal,
                                            dismissOverlaySignal = dismissOverlaySignal,
                                            dismissEditSignal = dismissEditSignal,
                                            triggerStepSignal = triggerStepSignal,
                                            overlayTabStepSignal = overlayTabStepSignal,
                                            onOverlayActiveChange = { overlayOpen = it },
                                            onEditingTextChange = { isEditingText = it },
                                            onGrantStorage = {
                                                if (!StorageHelper.openAllFilesAccessSettings(ctx)) {
                                                    repo.showToast(if (HydraLocale.current == AppLang.ES) "No se pudieron abrir los ajustes de almacenamiento" else "Could not open storage permission settings")
                                                }
                                                needsStorage = !StorageHelper.hasStorageAccess(ctx)
                                            },
                                            onHoverGame = {
                                                hoveredRailTab = null
                                                hoveredGame = it
                                            },
                                            onOpenGame = { pushGame(it, downloadImmediately = false, fromRandomizer = false) },
                                            onOpenRandomGame = { pushGame(it, downloadImmediately = false, fromRandomizer = true) },
                                            onResolveGameTitle = { resolvedTitle ->
                                                gameBackstack = gameBackstack.mapIndexed { idx, pair ->
                                                    if (idx == gameBackstack.lastIndex && pair.first.title != resolvedTitle) {
                                                        pair.first.copy(title = resolvedTitle) to pair.second
                                                    } else {
                                                        pair
                                                    }
                                                }
                                            },
                                            onDownloadGame = { pushGame(it, downloadImmediately = true, fromRandomizer = false) },
                                            onCloseGame = { popGame() },
                                            onSelectTab = { switchToTab(it) },
                                            onRequestSignIn = { showAuthWebView = true },
                                            onOpenHydraLibrary = { sourcesBrowserUrl = HydraEndpoints.HYDRA_LIBRARY_WEB_URL },
                                        )
                                    }
                                }

                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val isCompact = maxWidth < 600.dp
                                    SideEffect { isCompactLayout = isCompact }
                                    val hasActiveDl = downloads.active != null
                                    val dlBadgeCount = downloads.queue.size + if (hasActiveDl) 1 else 0
                                    val socialBadgeCount = (social.chatUnreadTotal + social.requests.count { it.type == "RECEIVED" }).toInt()

                                    Column(modifier = Modifier.fillMaxSize()) {
                                        if (isCompact) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                contentSlot(true)
                                            }
                                            val railTouchEnabled = !overlayOpen && !showAuthWebView && sourcesBrowserUrl == null && postInstall == null
                                            val railFocusEnabled = railTouchEnabled && !isEditingText
                                            CompactBottomBar(
                                                activeTab = activeTab,
                                                dlCount = dlBadgeCount,
                                                socialBadgeCount = socialBadgeCount,
                                                enabled = railFocusEnabled,
                                                touchEnabled = railTouchEnabled,
                                                railFocusRequester = railFocus,
                                                onHoverTab = { tab, focused ->
                                                    if (focused) {
                                                        hoveredGame = null
                                                        hoveredRailTab = tab
                                                    } else if (hoveredRailTab == tab) {
                                                        hoveredRailTab = null
                                                    }
                                                },
                                                onExitRail = { exitRailToContent() },
                                                onSelect = { switchToTab(it) },
                                            )
                                        } else {
                                            val railTouchEnabled = !overlayOpen && !showAuthWebView && sourcesBrowserUrl == null && postInstall == null
                                            val railFocusEnabled = railTouchEnabled && !isEditingText
                                            Row(modifier = Modifier.weight(1f)) {
                                                HandheldRail(
                                                    activeTab = activeTab,
                                                    dlCount = dlBadgeCount,
                                                    socialBadgeCount = socialBadgeCount,
                                                    enabled = railFocusEnabled,
                                                    touchEnabled = railTouchEnabled,
                                                    railFocusRequester = railFocus,
                                                    onHoverTab = { tab, focused ->
                                                        if (focused) {
                                                            hoveredGame = null
                                                            hoveredRailTab = tab
                                                        } else if (hoveredRailTab == tab) {
                                                            hoveredRailTab = null
                                                        }
                                                    },
                                                    onExitRail = { exitRailToContent() },
                                                    onSelect = { switchToTab(it) },
                                                )
                                                Box(modifier = Modifier.weight(1f)) {
                                                    contentSlot(false)
                                                }
                                            }
                                        }

                                        val s = S
                                        val focusedLabel = when {
                                            overlayOpen -> selectedGame?.title ?: activeTab.title(s)
                                            hoveredRailTab != null -> "${s.tabPrefix} ${hoveredRailTab!!.title(s)}"
                                            hoveredGame != null -> buildString {
                                                append(hoveredGame!!.title)
                                                if (hoveredGame!!.downloadSources.isNotEmpty()) {
                                                    append("  •  ")
                                                    append(hoveredGame!!.downloadSources.joinToString(", "))
                                                }
                                            }
                                            selectedGame != null -> selectedGame!!.title
                                            else -> activeTab.title(s)
                                        }

                                        val hints = when {
                                            isEditingText -> listOf(
                                                ControllerHint("Enter", s.done),
                                                ControllerHint("B", s.back),
                                            )
                                            overlayOpen -> listOf(
                                                ControllerHint("LB/RB", s.tabs),
                                                ControllerHint("A", s.select),
                                                ControllerHint("R-Stick", s.scroll),
                                                ControllerHint("B", s.close),
                                            )
                                            selectedGame != null -> listOf(
                                                ControllerHint("A", s.select),
                                                ControllerHint("X", s.download),
                                                ControllerHint("R-Stick", s.scroll),
                                                ControllerHint("B", s.back),
                                            )
                                            activeTab == HydraTab.LIBRARY && hoveredGame != null -> listOf(
                                                ControllerHint("A", s.open),
                                                ControllerHint("Y", s.actions),
                                                ControllerHint("X", s.download),
                                                ControllerHint("LB/RB", s.tabs),
                                            )
                                            hoveredGame != null -> listOf(
                                                ControllerHint("A", s.open),
                                                ControllerHint("X", s.download),
                                                ControllerHint("Y", s.search),
                                                ControllerHint("LB/RB", s.tabs),
                                            )
                                            activeTab == HydraTab.SETTINGS || activeTab == HydraTab.SOCIAL -> listOf(
                                                ControllerHint("A", s.editToggle),
                                                ControllerHint("LT/RT", s.section),
                                                ControllerHint("R-Stick", s.scroll),
                                                ControllerHint("LB/RB", s.tabs),
                                            )
                                            activeTab == HydraTab.DOWNLOADS -> listOf(
                                                ControllerHint("A", s.action),
                                                ControllerHint("X", s.pauseResume),
                                                ControllerHint("Y", s.options),
                                                ControllerHint("LB/RB", s.tabs),
                                            )
                                            activeTab == HydraTab.SOURCES -> listOf(
                                                ControllerHint("A", s.select),
                                                ControllerHint("X", s.syncAll),
                                                ControllerHint("LB/RB", s.tabs),
                                            )
                                            else -> listOf(
                                                ControllerHint("A", s.open),
                                                ControllerHint("LT/RT", s.sortFilter),
                                                ControllerHint("Select", s.rail),
                                                ControllerHint("LB/RB", s.tabs),
                                            )
                                        }
                                        ControllerHintBar(hints = hints, focusedLabel = focusedLabel)
                                    }
                                }
                            }
                        }

                        val pi = postInstall
                        if (pi != null) {
                            val s = S
                            val isEs = s.lang == com.hydralauncher.android.ui.i18n.AppLang.ES
                            val primaryBtn = remember { FocusRequester() }
                            var showPostExePicker by remember { mutableStateOf(false) }
                            com.hydralauncher.android.ui.input.RequestInitialFocus(primaryBtn, pi)
                            if (showPostExePicker && pi is com.hydralauncher.android.core.PostInstallState.Success) {
                                com.hydralauncher.android.ui.screens.ExecutablePickerOverlay(
                                    repo = repo,
                                    shop = pi.shop,
                                    objectId = pi.objectId,
                                    title = pi.title,
                                    initialFolder = java.io.File(pi.boundExe).parent,
                                    currentExecutable = pi.boundExe,
                                    initialCandidates = pi.info?.playableExes.orEmpty(),
                                    installRoot = java.io.File(pi.boundExe).parent ?: StorageHelper.defaultDownloadDir(),
                                    isCompact = isCompactLayout,
                                    dismissOverlaySignal = 0,
                                    onBound = {
                                        showPostExePicker = false
                                        repo.dismissPostInstallState()
                                    },
                                    onDismiss = { showPostExePicker = false },
                                )
                            } else Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xD8060608))
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth(if (isCompactLayout) 0.94f else 0.56f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(HydraColors.DarkBackground)
                                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    when (pi) {
                                        is com.hydralauncher.android.core.PostInstallState.Success -> {
                                            Text(
                                                if (isEs) "Instalación completada" else "Installation Complete",
                                                color = HydraColors.TealBright,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(pi.title, color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                java.io.File(pi.boundExe).name,
                                                color = HydraColors.Body,
                                                fontSize = 12.sp,
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .hydraFocusable(
                                                            shape = RoundedCornerShape(8.dp),
                                                            cornerRadius = 8.dp,
                                                            focusRequester = primaryBtn,
                                                            onClick = {
                                                                val steamId = if (pi.shop == "steam") pi.objectId else null
                                                                repo.recordGameLaunch(pi.shop, pi.objectId)
                                                                StorageHelper.launchGameInDroidDeck(
                                                                    ctx, pi.boundExe, steamId,
                                                                    shop = pi.shop, objectId = pi.objectId, title = pi.title,
                                                                )
                                                                repo.dismissPostInstallState()
                                                            },
                                                        )
                                                        .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                ) {
                                                    Text(
                                                        if (isEs) "Jugar ahora en DroidDeck" else "Play Now in DroidDeck",
                                                        color = Color(0xFF0A0A0D),
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                if (pi.canCleanup && pi.info != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .hydraFocusable(
                                                                shape = RoundedCornerShape(8.dp),
                                                                cornerRadius = 8.dp,
                                                                onClick = {
                                                                    lifecycleScope.launch {
                                                                        repo.deleteInstallerFiles(pi.shop, pi.objectId)
                                                                        repo.dismissPostInstallState()
                                                                    }
                                                                },
                                                            )
                                                            .background(HydraColors.Error, RoundedCornerShape(8.dp))
                                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    ) {
                                                        Text(
                                                            if (isEs) "Borrar setup y .bin — Liberar ${formatBytes(pi.info.folderSizeBytes)}"
                                                            else "Delete Setup & .bin — Reclaim ${formatBytes(pi.info.folderSizeBytes)}",
                                                            color = Color.White,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }
                                                if ((pi.info?.playableExes?.size ?: 0) > 1) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .hydraFocusable(
                                                                shape = RoundedCornerShape(8.dp),
                                                                cornerRadius = 8.dp,
                                                                onClick = { showPostExePicker = true },
                                                            )
                                                            .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                                    ) {
                                                        Text(
                                                            if (isEs) "Cambiar .exe vinculado" else "Change Bound .exe",
                                                            color = HydraColors.Muted,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .hydraFocusable(
                                                            shape = RoundedCornerShape(8.dp),
                                                            cornerRadius = 8.dp,
                                                            onClick = {
                                                                lifecycleScope.launch {
                                                                    val art = repo.library.value.firstOrNull { it.shop == pi.shop && it.objectId == pi.objectId }?.bestCardImage
                                                                    val ok = com.hydralauncher.android.core.ShortcutHelper.pinGameShortcut(ctx, pi.shop, pi.objectId, pi.title, art)
                                                                    repo.showToast(
                                                                        if (ok) (if (isEs) "Acceso directo añadido" else "Shortcut pinned")
                                                                        else (if (isEs) "No soportado por el launcher" else "Not supported by launcher"),
                                                                    )
                                                                }
                                                            },
                                                        )
                                                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                                ) {
                                                    Text(
                                                        if (isEs) "Fijar acceso directo en inicio" else "Pin Shortcut to Home Screen",
                                                        color = HydraColors.Muted,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .hydraFocusable(
                                                            shape = RoundedCornerShape(8.dp),
                                                            cornerRadius = 8.dp,
                                                            onClick = { repo.dismissPostInstallState() },
                                                        )
                                                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                                ) {
                                                    Text(s.close, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                        is com.hydralauncher.android.core.PostInstallState.Failure -> {
                                            Text(
                                                if (isEs) "Error en instalación (código ${pi.exitCode})"
                                                else "Setup Failed (exit code ${pi.exitCode})",
                                                color = HydraColors.Error,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(pi.title, color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            pi.logHint?.let {
                                                Text(it, color = HydraColors.Body, fontSize = 11.sp, lineHeight = 15.sp)
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (!pi.installerPath.isNullOrBlank()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .hydraFocusable(
                                                                shape = RoundedCornerShape(8.dp),
                                                                cornerRadius = 8.dp,
                                                                focusRequester = primaryBtn,
                                                                onClick = {
                                                                    repo.launchOneTapInstaller(
                                                                        ctx,
                                                                        pi.shop,
                                                                        pi.objectId,
                                                                        pi.title,
                                                                        pi.installerPath,
                                                                        pi.info?.installerKind ?: "repack_inno",
                                                                        mode = "guided",
                                                                    )
                                                                    repo.dismissPostInstallState()
                                                                },
                                                            )
                                                            .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    ) {
                                                        Text(
                                                            if (isEs) "Reintentar en modo Guiado" else "Retry in Guided Mode",
                                                            color = Color(0xFF0A0A0D),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .hydraFocusable(
                                                            shape = RoundedCornerShape(8.dp),
                                                            cornerRadius = 8.dp,
                                                            onClick = {
                                                                lifecycleScope.launch {
                                                                    repo.verifyRepack(pi.shop, pi.objectId, verifyMd5 = true)
                                                                        .onSuccess { vr ->
                                                                            repo.showToast(
                                                                                if (vr.passed) "MD5 OK (${vr.checkedFiles}/${vr.totalFiles})"
                                                                                else "Check failed: ${(vr.missingParts + vr.mismatchedFiles).joinToString(", ")}",
                                                                            )
                                                                        }
                                                                }
                                                            },
                                                        )
                                                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                                ) {
                                                    Text(
                                                        if (isEs) "Verificar archivos .bin (MD5)" else "Verify .bin Files (MD5)",
                                                        color = HydraColors.Muted,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                                pi.info?.downloadFolder?.let { folder ->
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .hydraFocusable(
                                                                shape = RoundedCornerShape(8.dp),
                                                                cornerRadius = 8.dp,
                                                                onClick = { StorageHelper.openFolderInFileManager(ctx, folder) },
                                                            )
                                                            .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                                            .padding(horizontal = 14.dp, vertical = 9.dp),
                                                    ) {
                                                        Text(
                                                            if (isEs) "Abrir carpeta" else "Open Folder",
                                                            color = HydraColors.Muted,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .hydraFocusable(
                                                            shape = RoundedCornerShape(8.dp),
                                                            cornerRadius = 8.dp,
                                                            onClick = {
                                                                lifecycleScope.launch {
                                                                    val art = repo.library.value.firstOrNull { it.shop == pi.shop && it.objectId == pi.objectId }?.bestCardImage
                                                                    val ok = com.hydralauncher.android.core.ShortcutHelper.pinGameShortcut(ctx, pi.shop, pi.objectId, pi.title, art)
                                                                    repo.showToast(
                                                                        if (ok) (if (isEs) "Acceso directo añadido" else "Shortcut pinned")
                                                                        else (if (isEs) "No soportado por el launcher" else "Not supported by launcher"),
                                                                    )
                                                                }
                                                            },
                                                        )
                                                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                                ) {
                                                    Text(
                                                        if (isEs) "Fijar acceso directo en inicio" else "Pin Shortcut to Home Screen",
                                                        color = HydraColors.Muted,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .hydraFocusable(
                                                            shape = RoundedCornerShape(8.dp),
                                                            cornerRadius = 8.dp,
                                                            onClick = { repo.dismissPostInstallState() },
                                                        )
                                                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                                ) {
                                                    Text(s.close, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SnackbarHost(
                            hostState = snackbarHost,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 24.dp, vertical = if (isCompactLayout) 92.dp else 42.dp),
                        ) { data ->
                            Snackbar(
                                modifier = Modifier
                                    .border(1.dp, HydraColors.Teal.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                                shape = RoundedCornerShape(10.dp),
                                containerColor = HydraColors.SurfaceElevated,
                                contentColor = HydraColors.Muted,
                            ) {
                                Text(
                                    text = data.visuals.message,
                                    color = HydraColors.Muted,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (showAuthWebView) {
                        AuthWebViewOverlay(
                            baseUrl = auth.authUrl,
                            onCallback = { callback ->
                                showAuthWebView = false
                                lifecycleScope.launch { repo.applyAuthCallback(callback) }
                            },
                            onDismiss = { showAuthWebView = false },
                        )
                    }

                    val browserUrl = sourcesBrowserUrl
                    if (browserUrl != null) {
                        SourcesBrowserOverlay(
                            repo = repo,
                            initialUrl = browserUrl,
                            focusRequestToken = browserFocusToken,
                            triggerStepSignal = triggerStepSignal,
                            dismissEditSignal = dismissEditSignal,
                            onEditingTextChange = { isEditingText = it },
                            onDismiss = { sourcesBrowserUrl = null },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        onStorageRefresh?.invoke()
        HydraRepository.instance.onAppResumed()
    }

    override fun onPause() {
        analogNav.cancel()
        consumedDownKeys.clear()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            onWindowFocusGain?.invoke()
        } else {
            analogNav.cancel()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val notifyAction = intent?.getStringExtra(com.hydralauncher.android.core.DownloadForegroundService.EXTRA_NOTIFY_ACTION)
        if (!notifyAction.isNullOrBlank()) {
            intent.removeExtra(com.hydralauncher.android.core.DownloadForegroundService.EXTRA_NOTIFY_ACTION)
            val shop = intent.getStringExtra(com.hydralauncher.android.core.DownloadForegroundService.EXTRA_SHOP) ?: "steam"
            val oid = intent.getStringExtra(com.hydralauncher.android.core.DownloadForegroundService.EXTRA_OBJECT_ID).orEmpty()
            val title = intent.getStringExtra(com.hydralauncher.android.core.DownloadForegroundService.EXTRA_TITLE) ?: oid
            if (oid.isNotBlank()) {
                deepLinkHandledStartup = true
                lifecycleScope.launch {
                    val info = HydraRepository.instance.fetchInstallerInfo(shop, oid).getOrNull()
                    if (notifyAction == "install" && !info?.installerPath.isNullOrBlank()) {
                        HydraRepository.instance.launchOneTapInstaller(
                            context = this@MainActivity,
                            shop = shop,
                            objectId = oid,
                            title = title,
                            installerPath = info!!.installerPath!!,
                            installerKind = info.installerKind,
                            mode = info.defaultMode,
                        )
                    } else if (notifyAction == "play" && !info?.executablePath.isNullOrBlank()) {
                        StorageHelper.launchGameInDroidDeck(
                            context = this@MainActivity,
                            executablePath = info!!.executablePath,
                            steamAppId = if (shop == "steam") oid else null,
                        )
                    }
                }
            }
            return
        }
        val openTab = intent?.getStringExtra(com.hydralauncher.android.core.DownloadForegroundService.EXTRA_OPEN_TAB)
        if (!openTab.isNullOrBlank()) {
            intent.removeExtra(com.hydralauncher.android.core.DownloadForegroundService.EXTRA_OPEN_TAB)
            if (openTab == "downloads") {
                deepLinkHandledStartup = true
                val cb = onStartDownloads
                if (cb != null) cb.invoke() else pendingOpenDownloads = true
            }
            return
        }
        val data = intent?.data ?: return
        val scheme = data.scheme?.lowercase() ?: return
        val host = data.host?.lowercase() ?: data.pathSegments.firstOrNull()?.lowercase() ?: return
        val url = data.toString()

        // Direct https://library.hydra.wiki/sources... link opened with Hydra
        if ((scheme == "https" || scheme == "http") && host == "library.hydra.wiki") {
            intent.data = null
            deepLinkHandledStartup = true
            val openCb = onOpenSourcesDeepLink
            if (openCb != null) {
                openCb.invoke(url)
            } else {
                pendingSourcesDeepLink = true to url
            }
            return
        }

        if (scheme != "hydra" && scheme != "hydralauncher") return
        intent.data = null

        val repo = HydraRepository.instance
        if (host == "install-source") {
            deepLinkHandledStartup = true
            val openCb = onOpenSourcesDeepLink
            if (openCb != null) {
                openCb.invoke(null)
            } else {
                pendingSourcesDeepLink = true to null
            }
        }
        lifecycleScope.launch {
            repo.ready.first { it }
            when (host) {
                "install-source" -> {
                    repo.installSourcesFromUri(data)
                }
                "set-debrid" -> {
                    val provider = data.getQueryParameter("provider")
                    val token = data.getQueryParameter("token")
                    if (!provider.isNullOrBlank() && !token.isNullOrBlank()) {
                        repo.testDebrid(provider, token).onSuccess { repo.refreshPrefs() }
                    }
                }
                "auth" -> repo.applyAuthCallback(url)
                "run" -> {
                    val segs = data.pathSegments
                    val shop = segs.getOrNull(0) ?: data.getQueryParameter("shop") ?: "steam"
                    val objectId = segs.getOrNull(1) ?: data.getQueryParameter("objectId") ?: return@launch
                    val lib = repo.library.value.firstOrNull { it.shop == shop && it.objectId == objectId }
                    if (lib != null && !lib.executablePath.isNullOrBlank()) {
                        repo.recordGameLaunch(shop, objectId)
                        StorageHelper.launchGameInDroidDeck(
                            this@MainActivity,
                            lib.executablePath,
                            if (shop == "steam") objectId else null,
                            shop = shop,
                            objectId = objectId,
                            title = lib.title,
                        )
                    } else {
                        repo.showToast("Game executable not bound yet")
                    }
                }
                "game" -> {
                    val segs = data.pathSegments
                    val shop = segs.getOrNull(0) ?: data.getQueryParameter("shop") ?: "steam"
                    val objectId = segs.getOrNull(1) ?: data.getQueryParameter("objectId") ?: return@launch
                    val libTitle = repo.library.value.firstOrNull { it.shop == shop && it.objectId == objectId }?.title
                    val title = data.getQueryParameter("title") ?: libTitle ?: objectId
                    onOpenGameDeepLink?.invoke(GameSummary(shop = shop, objectId = objectId, title = title))
                }
                "profile" -> {
                    onOpenProfileDeepLink?.invoke()
                }
            }
        }
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (GamepadDiagnosticsBus.active) {
            GamepadDiagnosticsBus.emitMotion(ev)
            return true
        }
        if (isAuthWebViewOpenFlag) {
            return super.dispatchGenericMotionEvent(ev)
        }
        if (analogNav.handleMotionEvent(ev)) return true
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (GamepadDiagnosticsBus.active) {
            GamepadDiagnosticsBus.emitKey(event)
        }
        if (isAuthWebViewOpenFlag) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
                (event.keyCode == KeyEvent.KEYCODE_BUTTON_B || event.keyCode == KeyEvent.KEYCODE_BACK)
            ) {
                if (onBackPressedCustom?.invoke() == true) return true
            }
            return super.dispatchKeyEvent(event)
        }
        val kc = event.keyCode
        // Belt-and-suspenders guard: drop any OS-synthesized DPAD event that mirrors an
        // AnalogStickNavigator step within 95ms so joysticks never skip 1 -> 3.
        if (!dispatchingSyntheticDir &&
            (kc == KeyEvent.KEYCODE_DPAD_LEFT || kc == KeyEvent.KEYCODE_DPAD_RIGHT ||
                kc == KeyEvent.KEYCODE_DPAD_UP || kc == KeyEvent.KEYCODE_DPAD_DOWN) &&
            kc == lastAnalogKeyCode &&
            (event.source and android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK &&
            SystemClock.uptimeMillis() - lastAnalogDirMs < 95L
        ) {
            return true
        }
        if (event.action == KeyEvent.ACTION_UP) {
            if (consumedDownKeys.remove(kc)) return true
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (!isEditingTextFlag && event.repeatCount == 0 && !HydraFocusTracker.hasFocus) {
                when (kc) {
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    KeyEvent.KEYCODE_BUTTON_A,
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    -> {
                        onRecoverFocus?.invoke()
                        consumedDownKeys.add(kc)
                        return true
                    }
                }
            }
            if (isEditingTextFlag) {
                when (kc) {
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                        if (event.repeatCount == 0) {
                            if (!editHost.dismissCurrent(0)) onDismissEdit?.invoke(0)
                        }
                        consumedDownKeys.add(kc)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (event.repeatCount == 0) {
                            if (!editHost.dismissCurrent(1)) onDismissEdit?.invoke(1)
                        }
                        consumedDownKeys.add(kc)
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (event.repeatCount == 0) {
                            if (!editHost.dismissCurrent(-1)) onDismissEdit?.invoke(-1)
                        }
                        consumedDownKeys.add(kc)
                        return true
                    }
                    else -> return super.dispatchKeyEvent(event)
                }
            }
            if (isOverlayOpenFlag) {
                when (kc) {
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                        if (event.repeatCount == 0 && onBackPressedCustom?.invoke() == true) {
                            consumedDownKeys.add(kc)
                            return true
                        }
                        return super.dispatchKeyEvent(event)
                    }
                    KeyEvent.KEYCODE_BUTTON_L2 -> {
                        if (event.repeatCount == 0) dispatchTriggerStep(-1)
                        consumedDownKeys.add(kc)
                        return true
                    }
                    KeyEvent.KEYCODE_BUTTON_R2 -> {
                        if (event.repeatCount == 0) dispatchTriggerStep(1)
                        consumedDownKeys.add(kc)
                        return true
                    }
                    KeyEvent.KEYCODE_BUTTON_L1 -> {
                        if (super.dispatchKeyEvent(event)) return true
                        if (event.repeatCount == 0) onTabStep?.invoke(-1)
                        consumedDownKeys.add(kc)
                        return true
                    }
                    KeyEvent.KEYCODE_BUTTON_R1 -> {
                        if (super.dispatchKeyEvent(event)) return true
                        if (event.repeatCount == 0) onTabStep?.invoke(1)
                        consumedDownKeys.add(kc)
                        return true
                    }
                    // Let overlays handle X (FolderPicker Use Folder) and other keys
                    else -> return super.dispatchKeyEvent(event)
                }
            }
            when (kc) {
                KeyEvent.KEYCODE_BUTTON_L1 -> {
                    if (event.repeatCount == 0) onTabStep?.invoke(-1)
                    consumedDownKeys.add(kc)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_R1 -> {
                    if (event.repeatCount == 0) onTabStep?.invoke(1)
                    consumedDownKeys.add(kc)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_L2 -> {
                    if (event.repeatCount == 0) dispatchTriggerStep(-1)
                    consumedDownKeys.add(kc)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_R2 -> {
                    if (event.repeatCount == 0) dispatchTriggerStep(1)
                    consumedDownKeys.add(kc)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_SELECT -> {
                    if (event.repeatCount == 0) onToggleRailSelect?.invoke()
                    consumedDownKeys.add(kc)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                    if (event.repeatCount == 0 && onBackPressedCustom?.invoke() == true) {
                        consumedDownKeys.add(kc)
                        return true
                    }
                }
                KeyEvent.KEYCODE_BUTTON_X -> {
                    if (event.repeatCount == 0) onPrimaryX?.invoke()
                    consumedDownKeys.add(kc)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_Y -> {
                    if (event.repeatCount == 0) onActionY?.invoke()
                    consumedDownKeys.add(kc)
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_START -> {
                    if (event.repeatCount == 0) onStartDownloads?.invoke()
                    consumedDownKeys.add(kc)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        analogNav.cancel()
        HydraFocusTracker.reset()
        super.onDestroy()
    }
}

@Composable
private fun MainContent(
    repo: HydraRepository,
    isCompact: Boolean,
    activeTab: HydraTab,
    selectedGame: GameSummary?,
    fromRandomizer: Boolean,
    openDownloadImmediately: Boolean,
    needsStorage: Boolean,
    focusRequestToken: Int,
    pendingSearchEdit: Boolean,
    onPendingSearchEditConsumed: () -> Unit,
    libraryMenuSignal: Int,
    downloadModalSignal: Int,
    downloadsActionSignal: Int,
    downloadsMenuSignal: Int,
    dismissOverlaySignal: Int,
    dismissEditSignal: Pair<Int, Int>,
    triggerStepSignal: Pair<Int, Int>,
    overlayTabStepSignal: Pair<Int, Int> = Pair(0, 0),
    onOverlayActiveChange: (Boolean) -> Unit,
    onEditingTextChange: (Boolean) -> Unit,
    onGrantStorage: () -> Unit,
    onHoverGame: (GameSummary?) -> Unit,
    onOpenGame: (GameSummary) -> Unit,
    onOpenRandomGame: (GameSummary) -> Unit,
    onResolveGameTitle: (String) -> Unit,
    onDownloadGame: (GameSummary) -> Unit,
    onCloseGame: () -> Unit,
    onSelectTab: (HydraTab) -> Unit,
    onRequestSignIn: () -> Unit,
    onOpenHydraLibrary: () -> Unit,
) {
    val coveredByDetails = selectedGame != null
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = !coveredByDetails },
        ) {
            when (activeTab) {
                HydraTab.HOME -> HomeScreen(
                    repo = repo,
                    isCompact = isCompact,
                    needsStoragePermission = needsStorage,
                    focusRequestToken = focusRequestToken,
                    triggerStepSignal = triggerStepSignal,
                    dismissOverlaySignal = dismissOverlaySignal,
                    coveredByDetails = coveredByDetails,
                    onOverlayActiveChange = onOverlayActiveChange,
                    onGrantStorage = onGrantStorage,
                    onHoverGame = onHoverGame,
                    onOpenGame = onOpenGame,
                    onOpenRandomGame = onOpenRandomGame,
                    onOpenCatalogue = { onSelectTab(HydraTab.CATALOGUE) },
                )
                HydraTab.CATALOGUE -> CatalogueScreen(
                    repo = repo,
                    isCompact = isCompact,
                    pendingSearchEdit = pendingSearchEdit,
                    onPendingSearchEditConsumed = onPendingSearchEditConsumed,
                    focusRequestToken = focusRequestToken,
                    dismissOverlaySignal = dismissOverlaySignal,
                    dismissEditSignal = dismissEditSignal,
                    triggerStepSignal = triggerStepSignal,
                    coveredByDetails = coveredByDetails,
                    onOverlayActiveChange = onOverlayActiveChange,
                    onEditingTextChange = onEditingTextChange,
                    onHoverGame = onHoverGame,
                    onOpenGame = onOpenGame,
                )
                HydraTab.LIBRARY -> LibraryScreen(
                    repo = repo,
                    isCompact = isCompact,
                    focusRequestToken = focusRequestToken,
                    triggerStepSignal = triggerStepSignal,
                    overlayTabStepSignal = overlayTabStepSignal,
                    menuSignal = libraryMenuSignal,
                    dismissOverlaySignal = dismissOverlaySignal,
                    dismissEditSignal = dismissEditSignal,
                    coveredByDetails = coveredByDetails,
                    onOverlayActiveChange = onOverlayActiveChange,
                    onEditingTextChange = onEditingTextChange,
                    onHoverGame = onHoverGame,
                    onOpenGame = onOpenGame,
                    onDownloadGame = onDownloadGame,
                )
                HydraTab.DOWNLOADS -> DownloadsScreen(
                    repo = repo,
                    focusRequestToken = focusRequestToken,
                    primaryActionSignal = downloadsActionSignal,
                    menuSignal = downloadsMenuSignal,
                    dismissOverlaySignal = dismissOverlaySignal,
                    onOverlayActiveChange = onOverlayActiveChange,
                )
                HydraTab.SOURCES -> SourcesScreen(
                    repo = repo,
                    focusRequestToken = focusRequestToken,
                    dismissOverlaySignal = dismissOverlaySignal,
                    dismissEditSignal = dismissEditSignal,
                    onOverlayActiveChange = onOverlayActiveChange,
                    onEditingTextChange = onEditingTextChange,
                    onOpenHydraLibrary = onOpenHydraLibrary,
                )
                HydraTab.SOCIAL -> SocialScreen(
                    repo = repo,
                    isCompact = isCompact,
                    focusRequestToken = focusRequestToken,
                    triggerStepSignal = triggerStepSignal,
                    dismissOverlaySignal = dismissOverlaySignal,
                    dismissEditSignal = dismissEditSignal,
                    onOverlayActiveChange = onOverlayActiveChange,
                    onEditingTextChange = onEditingTextChange,
                    onRequestSignIn = onRequestSignIn,
                    onOpenGame = onOpenGame,
                )
                HydraTab.SETTINGS -> SettingsScreen(
                    repo = repo,
                    focusRequestToken = focusRequestToken,
                    triggerStepSignal = triggerStepSignal,
                    dismissOverlaySignal = dismissOverlaySignal,
                    dismissEditSignal = dismissEditSignal,
                    onOverlayActiveChange = onOverlayActiveChange,
                    onEditingTextChange = onEditingTextChange,
                    onRequestSignIn = onRequestSignIn,
                )
            }
        }

        if (selectedGame != null) {
            GameDetailsScreen(
                repo = repo,
                shop = selectedGame.shop,
                objectId = selectedGame.objectId,
                fallbackTitle = selectedGame.title,
                fromRandomizer = fromRandomizer,
                isCompact = isCompact,
                focusRequestToken = focusRequestToken,
                openDownloadImmediately = openDownloadImmediately,
                openDownloadSignal = downloadModalSignal,
                dismissOverlaySignal = dismissOverlaySignal,
                onOverlayActiveChange = onOverlayActiveChange,
                onBack = onCloseGame,
                onOpenGame = onOpenGame,
                onOpenRandomGame = onOpenRandomGame,
                onTitleResolved = onResolveGameTitle,
                onNavigateToDownloads = { onSelectTab(HydraTab.DOWNLOADS) },
                dismissEditSignal = dismissEditSignal,
                overlayTabStepSignal = overlayTabStepSignal,
                onEditingTextChange = onEditingTextChange,
            )
        }
    }
}

@Composable
private fun HandheldRail(
    activeTab: HydraTab,
    dlCount: Int,
    socialBadgeCount: Int,
    enabled: Boolean,
    touchEnabled: Boolean,
    railFocusRequester: FocusRequester,
    onHoverTab: (HydraTab, Boolean) -> Unit,
    onExitRail: () -> Unit,
    onSelect: (HydraTab) -> Unit,
) {
    val tabs = HydraTab.entries
    val tabRequesters = remember { List(tabs.size) { FocusRequester() } }
    fun requesterAt(index: Int): FocusRequester =
        if (tabs[index] == activeTab) railFocusRequester else tabRequesters[index]

    Column(
        modifier = Modifier
            .zIndex(2f)
            .width(64.dp)
            .fillMaxHeight()
            .background(HydraColors.DarkBackground)
            .border(width = 1.dp, color = HydraColors.Border)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(touchEnabled) {
                    if (touchEnabled) {
                        detectTapGestures(onTap = { onSelect(HydraTab.HOME) })
                    }
                }
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(HydraColors.TealSoft)
                    .border(1.dp, HydraColors.Teal.copy(alpha = 0.55f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text("H", color = HydraColors.TealBright, fontWeight = FontWeight.Black, fontSize = 16.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(2.dp))
        tabs.forEachIndexed { idx, tab ->
            val selected = activeTab == tab
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .pointerInput(touchEnabled, tab) {
                        if (touchEnabled) {
                            detectTapGestures(onTap = { onSelect(tab) })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(3.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                            .background(HydraColors.TealBright),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .hydraFocusable(
                            shape = RoundedCornerShape(10.dp),
                            cornerRadius = 10.dp,
                            enabled = enabled,
                            scaleOnFocus = 1.05f,
                            focusRequester = requesterAt(idx),
                            upFocus = if (idx > 0) requesterAt(idx - 1) else null,
                            downFocus = if (idx < tabs.lastIndex) requesterAt(idx + 1) else null,
                            onUpDown = { delta ->
                                (delta < 0 && idx == 0) || (delta > 0 && idx == tabs.lastIndex)
                            },
                            onFocusStateChanged = { onHoverTab(tab, it) },
                            onLeftRight = { delta ->
                                if (delta > 0) {
                                    onExitRail()
                                    true
                                } else {
                                    true
                                }
                            },
                            onClick = { onSelect(tab) },
                        )
                        .background(if (selected) HydraColors.TealFocused else Color.Transparent, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) HydraColors.TealBright else HydraColors.Subtle,
                        modifier = Modifier.size(20.dp),
                    )
                    val badgeCount = when (tab) {
                        HydraTab.DOWNLOADS -> dlCount
                        HydraTab.SOCIAL -> socialBadgeCount
                        else -> 0
                    }
                    if (badgeCount > 0) {
                        val badgeText = if (badgeCount > 99) "99+" else "$badgeCount"
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                                .clip(CircleShape)
                                .background(HydraColors.Teal)
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(badgeText, color = Color(0xFF071A16), fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBottomBar(
    activeTab: HydraTab,
    dlCount: Int,
    socialBadgeCount: Int,
    enabled: Boolean,
    touchEnabled: Boolean,
    railFocusRequester: FocusRequester,
    onHoverTab: (HydraTab, Boolean) -> Unit,
    onExitRail: () -> Unit,
    onSelect: (HydraTab) -> Unit,
) {
    val tabs = HydraTab.entries
    val tabRequesters = remember { List(tabs.size) { FocusRequester() } }
    fun requesterAt(index: Int): FocusRequester =
        if (tabs[index] == activeTab) railFocusRequester else tabRequesters[index]

    Row(
        modifier = Modifier
            .zIndex(2f)
            .fillMaxWidth()
            .height(54.dp)
            .background(HydraColors.DarkBackground)
            .border(1.dp, HydraColors.Border)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { idx, tab ->
            val selected = activeTab == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(touchEnabled, tab) {
                        if (touchEnabled) {
                            detectTapGestures(onTap = { onSelect(tab) })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .hydraFocusable(
                            shape = RoundedCornerShape(10.dp),
                            cornerRadius = 10.dp,
                            enabled = enabled,
                            focusRequester = requesterAt(idx),
                            leftFocus = if (idx > 0) requesterAt(idx - 1) else null,
                            rightFocus = if (idx < tabs.lastIndex) requesterAt(idx + 1) else null,
                            onLeftRight = { delta ->
                                (delta < 0 && idx == 0) || (delta > 0 && idx == tabs.lastIndex)
                            },
                            onFocusStateChanged = { onHoverTab(tab, it) },
                            onUpDown = { delta ->
                                if (delta < 0) {
                                    onExitRail()
                                    true
                                } else {
                                    true
                                }
                            },
                            onClick = { onSelect(tab) },
                        )
                        .background(if (selected) HydraColors.TealFocused else Color.Transparent, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(tab.icon, tab.label, tint = if (selected) HydraColors.TealBright else HydraColors.Subtle, modifier = Modifier.size(20.dp))
                    val badgeCount = when (tab) {
                        HydraTab.DOWNLOADS -> dlCount
                        HydraTab.SOCIAL -> socialBadgeCount
                        else -> 0
                    }
                    if (badgeCount > 0) {
                        val badgeText = if (badgeCount > 99) "99+" else "$badgeCount"
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                                .clip(CircleShape)
                                .background(HydraColors.Teal)
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(badgeText, color = Color(0xFF071A16), fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
