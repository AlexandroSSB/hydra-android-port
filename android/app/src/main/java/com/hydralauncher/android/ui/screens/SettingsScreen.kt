package com.hydralauncher.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydralauncher.android.BuildConfig
import com.hydralauncher.android.core.ExecutableCandidate
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.ReleaseUpdateInfo
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.StorageRoot
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.HydraLocale
import com.hydralauncher.android.ui.i18n.HydraSupportedLanguages
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerStepperRow
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyRowFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import com.hydralauncher.android.ui.theme.HydraThemePresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    repo: HydraRepository,
    focusRequestToken: Int,
    triggerStepSignal: Pair<Int, Int>,
    dismissOverlaySignal: Int,
    dismissEditSignal: Pair<Int, Int>,
    onOverlayActiveChange: (Boolean) -> Unit,
    onEditingTextChange: (Boolean) -> Unit,
    onRequestSignIn: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = S
    val providerOptions = remember(s.lang) { preferredDownloaderOptions(s) }
    val prefs by repo.prefs.collectAsState()
    val auth by repo.auth.collectAsState()
    val notifications by repo.notifications.collectAsState()
    val logs by repo.logs.collectAsState()
    val listState = rememberLazyListState()
    val sectionRowState = rememberLazyListState()
    val sectionRowCoordinator = rememberLazyRowFocusCoordinator(sectionRowState)
    val firstContentFocus = remember { FocusRequester() }
    val browseFolderFocus = remember { FocusRequester() }

    val sections = remember(s.lang) {
        val isEs = s.lang == AppLang.ES
        listOf(
            "general" to s.secGeneral,
            "debrid" to s.secDebrid,
            "droiddeck" to s.secDroidDeck,
            "account" to s.secAccount,
            "about" to (if (isEs) "Acerca de" else "About"),
            "logs" to s.secLogs,
        )
    }
    var section by remember { mutableStateOf("general") }
    var showProfileOverlay by remember { mutableStateOf(false) }
    var showNotificationsOverlay by remember { mutableStateOf(false) }
    var showGamepadDiag by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var syncingCloud by remember { mutableStateOf(false) }
    var cacheSizeBytes by remember { mutableStateOf(0L) }
    var clearingCache by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var latestRelease by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var folderPickerMode by remember { mutableStateOf<String?>(null) }
    var disconnectTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var lastTrigger by remember { mutableIntStateOf(triggerStepSignal.first) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }

    var roots by remember { mutableStateOf<List<StorageRoot>>(emptyList()) }
    var scannedGames by remember { mutableStateOf<List<Pair<String, List<ExecutableCandidate>>>>(emptyList()) }
    var scanningGames by remember { mutableStateOf(false) }
    var foldersCount by remember { mutableIntStateOf(0) }

    // Hoisted Debrid drafts & busy state so switching tabs/scrolling never wipes typed tokens.
    val debridDrafts = remember { mutableStateMapOf<String, String>() }
    val debridBusy = remember { mutableStateMapOf<String, Boolean>() }

    val speedOptions = remember(s.lang) {
        listOf(
            0L to s.unlimited,
            5L * 1024 * 1024 to "5 MB/s",
            10L * 1024 * 1024 to "10 MB/s",
            25L * 1024 * 1024 to "25 MB/s",
            50L * 1024 * 1024 to "50 MB/s",
            100L * 1024 * 1024 to "100 MB/s",
        )
    }
    val uploadSpeedOptions = remember(s.lang) {
        listOf(
            0L to s.unlimited,
            1L * 1024 * 1024 to "1 MB/s",
            5L * 1024 * 1024 to "5 MB/s",
            10L * 1024 * 1024 to "10 MB/s",
            25L * 1024 * 1024 to "25 MB/s",
        )
    }
    val systemResolvedCode = remember(s.langCode) { HydraLocale.resolveLangCode("auto") }
    val systemResolvedName = remember(systemResolvedCode) { HydraLocale.languageInfo(systemResolvedCode).nativeName }
    val languageOptions = remember(s.langCode, systemResolvedName) {
        val sysLabel = if (s.lang == AppLang.ES) "Sistema ($systemResolvedName)" else "System ($systemResolvedName)"
        listOf("auto" to sysLabel) + HydraSupportedLanguages.map { it.code to it.nativeName }
    }

    val overlayOpen = showProfileOverlay || showNotificationsOverlay || showGamepadDiag || showLanguagePicker || folderPickerMode != null || disconnectTarget != null
    BindRightStickScroll(listState, enabled = !overlayOpen)

    LaunchedEffect(overlayOpen) { onOverlayActiveChange(overlayOpen) }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            when {
                disconnectTarget != null -> disconnectTarget = null
                folderPickerMode != null -> folderPickerMode = null
                showLanguagePicker -> showLanguagePicker = false
                showGamepadDiag -> showGamepadDiag = false
                showProfileOverlay -> showProfileOverlay = false
                showNotificationsOverlay -> showNotificationsOverlay = false
            }
        }
    }

    LaunchedEffect(triggerStepSignal.first) {
        if (triggerStepSignal.first > lastTrigger) {
            lastTrigger = triggerStepSignal.first
            if (!overlayOpen) {
                val idx = sections.indexOfFirst { it.first == section }.coerceAtLeast(0)
                val next = (idx + triggerStepSignal.second + sections.size) % sections.size
                section = sections[next].first
                listState.scrollToItem(0)
            }
        }
    }

    LaunchedEffect(focusRequestToken) {
        roots = withContext(Dispatchers.IO) { StorageHelper.storageRoots(ctx) }
        cacheSizeBytes = withContext(Dispatchers.IO) { computeDirSize(ctx.cacheDir) }
        if (!overlayOpen) {
            listState.scrollToItem(0)
        }
    }

    RequestInitialFocus(
        firstContentFocus,
        section,
        roots.isNotEmpty(),
        focusRequestToken,
        overlayOpen,
        auth.loggedIn,
        enabled = !overlayOpen,
    )

    val downloadsPath = prefs["downloadsPath"]?.jsonPrimitive?.contentOrNull ?: StorageHelper.defaultDownloadDir()
    val installPath = prefs["installPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: downloadsPath
    val autoExtract = prefs["extractFilesByDefault"]?.jsonPrimitive?.booleanOrNull ?: true
    val deleteArchives = prefs["deleteArchiveFilesAfterExtractionByDefault"]?.jsonPrimitive?.booleanOrNull ?: true
    val seedAfter = prefs["seedAfterDownloadComplete"]?.jsonPrimitive?.booleanOrNull ?: false
    val wifiOnly = prefs["wifiOnlyDownloads"]?.jsonPrimitive?.booleanOrNull ?: false
    val currentSpeed = prefs["maxDownloadSpeedBytesPerSecond"]?.jsonPrimitive?.longOrNull ?: 0L
    val currentUploadSpeed = prefs["maxUploadSpeedBytesPerSecond"]?.jsonPrimitive?.longOrNull ?: 0L
    val currentLang = prefs["language"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "auto"
    val showNsfw = prefs["showNsfwContent"]?.jsonPrimitive?.booleanOrNull == true
    val currentThemePreset = prefs["themePreset"]?.jsonPrimitive?.contentOrNull ?: "hydra"
    val currentStartupTab = prefs["startupTab"]?.jsonPrimitive?.contentOrNull ?: "home"
    val currentSpeedUnit = prefs["speedUnit"]?.jsonPrimitive?.contentOrNull ?: "MB/s"
    val showLibraryBadges = prefs["showLibraryBadges"]?.jsonPrimitive?.booleanOrNull != false
    val downloadNotifsEnabled = prefs["downloadNotificationsEnabled"]?.jsonPrimitive?.booleanOrNull != false
    val navSoundsEnabled = prefs["navSoundsEnabled"]?.jsonPrimitive?.booleanOrNull == true
    val startupTabOptions = remember(s.lang) {
        listOf(
            "home" to s.tabHome,
            "catalogue" to s.tabCatalogue,
            "library" to s.tabLibrary,
            "downloads" to s.tabDownloads,
        )
    }
    val speedUnitOptions = remember { listOf("MB/s" to "MB/s", "mbps" to "Mbps") }
    val preferredDownloader = prefs["preferredDownloader"]?.jsonPrimitive?.intOrNull
    val appendTrackers = prefs["appendGlobalTrackers"]?.jsonPrimitive?.booleanOrNull == true
    val appendTrackersUrl = prefs["appendGlobalTrackersUrl"]?.jsonPrimitive?.booleanOrNull == true
    val savedManualTrackers = remember(prefs["globalTrackers"]) {
        (prefs["globalTrackers"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.joinToString("\n")
            .orEmpty()
    }
    val savedTrackersUrl = prefs["globalTrackersUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
    var manualTrackersDraft by remember(savedManualTrackers) { mutableStateOf(savedManualTrackers) }
    var trackersUrlDraft by remember(savedTrackersUrl) { mutableStateOf(savedTrackersUrl) }
    var refreshingTrackers by remember { mutableStateOf(false) }

    LaunchedEffect(downloadsPath, installPath) {
        scannedGames = emptyList()
        foldersCount = withContext(Dispatchers.IO) {
            listOf(installPath, downloadsPath)
                .distinct()
                .flatMap { path -> runCatching { File(path).listFiles()?.filter { it.isDirectory }.orEmpty() }.getOrDefault(emptyList()) }
                .distinctBy { it.absolutePath }
                .size
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 600.dp
        val activeSectionIdx = sections.indexOfFirst { it.first == section }.coerceAtLeast(0)
        val activeSectionFocus = sectionRowCoordinator.requesterFor(activeSectionIdx)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .focusProperties { canFocus = !overlayOpen },
        ) {
            LazyRow(
                state = sectionRowState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(sections, key = { _, pair -> pair.first }) { idx, (id, label) ->
                    val sel = section == id
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(14.dp),
                                cornerRadius = 14.dp,
                                scaleOnFocus = 1.04f,
                                focusRequester = sectionRowCoordinator.requesterFor(idx),
                                onLeftRight = { d -> sectionRowCoordinator.handleHorizontal(idx, d, sections.size) },
                                onUpDown = { d ->
                                    if (d > 0) {
                                        scope.launch {
                                            listState.scrollToItem(0)
                                            repeat(2) { withFrameNanos { } }
                                            runCatching { firstContentFocus.requestFocus() }
                                        }
                                        true
                                    } else {
                                        true
                                    }
                                },
                                onFocusStateChanged = { focused = it },
                                onClick = {
                                    section = id
                                    scope.launch { listState.scrollToItem(0) }
                                },
                            )
                            .background(
                                when {
                                    sel -> HydraColors.TealFocused
                                    focused -> HydraColors.SurfaceFocused
                                    else -> HydraColors.Surface
                                },
                                RoundedCornerShape(14.dp),
                            )
                            .border(1.dp, if (sel) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(label, color = if (sel) HydraColors.TealBright else HydraColors.Body, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (section) {
                    "general" -> {
                        item(key = "dl_folder") {
                            SettingsCard(s.downloadFolder) {
                                Text(downloadsPath, color = HydraColors.TealBright, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
                                roots.forEachIndexed { idx, r ->
                                    var focused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (idx == roots.lastIndex) {
                                                    Modifier.focusProperties { down = browseFolderFocus }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .hydraFocusable(
                                                shape = RoundedCornerShape(8.dp),
                                                cornerRadius = 8.dp,
                                                scaleOnFocus = 1.015f,
                                                focusRequester = if (idx == 0) firstContentFocus else null,
                                                upFocus = if (idx == 0) activeSectionFocus else null,
                                                onFocusStateChanged = { focused = it },
                                                onClick = {
                                                    scope.launch {
                                                        repo.updatePrefs(buildJsonObject { put("downloadsPath", r.path) })
                                                        repo.rememberSavedDownloadPath(r.path)
                                                        repo.showToast(s.toastDownloadsSetTo(r.path))
                                                    }
                                                },
                                            )
                                            .background(
                                                when {
                                                    r.path == downloadsPath -> HydraColors.TealSoft
                                                    focused -> HydraColors.SurfaceFocused
                                                    else -> HydraColors.SurfaceElevated
                                                },
                                                RoundedCornerShape(8.dp),
                                            )
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(r.label, color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(r.path, color = HydraColors.Subtle, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text("${formatBytes(r.freeBytes)} ${s.free}", color = HydraColors.Body, fontSize = 11.sp, lineHeight = 14.sp)
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SmallActionBtn(
                                        Icons.Default.Folder,
                                        s.browseFolder,
                                        HydraColors.TealBright,
                                        focusRequester = if (roots.isEmpty()) firstContentFocus else browseFolderFocus,
                                        upFocus = if (roots.isEmpty()) activeSectionFocus else null,
                                    ) {
                                        folderPickerMode = "download"
                                    }
                                    SmallActionBtn(Icons.Default.FolderOpen, s.allFilesPermission) {
                                        if (!StorageHelper.openAllFilesAccessSettings(ctx)) {
                                            repo.showToast(s.allFilesPermission)
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "hdr_behavior") {
                            Text(
                                s.downloadsAndBehavior,
                                color = HydraColors.Muted,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                            )
                        }
                        item(key = "preferred_provider") {
                            val prefIdx = providerOptions.indexOfFirst { it.first == preferredDownloader }.coerceAtLeast(0)
                            ControllerStepperRow(
                                label = s.defaultDownloadProvider,
                                subtitle = s.preferredInDownloadModal,
                                valueText = providerOptions[prefIdx].second,
                                onStep = { delta ->
                                    val next = (prefIdx + delta + providerOptions.size) % providerOptions.size
                                    val (id, label) = providerOptions[next]
                                    scope.launch {
                                        repo.setPreferredDownloader(id)
                                        repo.showToast(s.toastDefaultProviderSet(label))
                                    }
                                },
                            )
                        }
                        item(key = "speed") {
                            val speedIdx = speedOptions.indexOfFirst { it.first == currentSpeed }.coerceAtLeast(0)
                            ControllerStepperRow(
                                label = s.maxDownloadSpeed,
                                subtitle = s.dpadOrAHint,
                                valueText = speedOptions[speedIdx].second,
                                onStep = { delta ->
                                    val next = (speedIdx + delta + speedOptions.size) % speedOptions.size
                                    val (bps, name) = speedOptions[next]
                                    scope.launch {
                                        repo.setSpeedLimit(if (bps == 0L) null else bps)
                                        repo.showToast(s.toastSpeedLimitSet(name))
                                    }
                                },
                            )
                        }
                        item(key = "upload_speed") {
                            val isEs = s.lang == AppLang.ES
                            val upIdx = uploadSpeedOptions.indexOfFirst { it.first == currentUploadSpeed }.coerceAtLeast(0)
                            ControllerStepperRow(
                                label = if (isEs) "Velocidad máx. de subida (Torrent)" else "Max Upload Speed (Torrent)",
                                subtitle = s.dpadOrAHint,
                                valueText = uploadSpeedOptions[upIdx].second,
                                onStep = { delta ->
                                    val next = (upIdx + delta + uploadSpeedOptions.size) % uploadSpeedOptions.size
                                    val (bps, name) = uploadSpeedOptions[next]
                                    scope.launch {
                                        repo.setUploadSpeedLimit(if (bps == 0L) null else bps)
                                        repo.showToast(if (isEs) "Límite de subida: $name" else "Upload limit: $name")
                                    }
                                },
                            )
                        }
                        item(key = "language") {
                            val langIdx = languageOptions.indexOfFirst { it.first.equals(currentLang, ignoreCase = true) }.coerceAtLeast(0)
                            val isEs = s.lang == AppLang.ES
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(10.dp),
                                        cornerRadius = 10.dp,
                                        scaleOnFocus = 1.015f,
                                        onFocusStateChanged = { focused = it },
                                        onLeftRight = { delta ->
                                            val next = (langIdx + delta + languageOptions.size) % languageOptions.size
                                            val (code, name) = languageOptions[next]
                                            scope.launch {
                                                repo.updatePrefs(buildJsonObject { put("language", code) })
                                                repo.showToast(s.toastLanguageSet(name))
                                            }
                                            true
                                        },
                                        onClick = { showLanguagePicker = true },
                                    )
                                    .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text(s.languageLabel, color = HydraColors.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (isEs) "A Abrir lista (${HydraSupportedLanguages.size} idiomas)  •  Izq/Der cambiar"
                                        else "A Open list (${HydraSupportedLanguages.size} languages)  •  Left/Right step",
                                        color = HydraColors.Subtle,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                    )
                                }
                                Text(
                                    "‹  ${languageOptions[langIdx].second}  ›",
                                    color = HydraColors.TealBright,
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        item(key = "theme_preset") {
                            val isEs = s.lang == AppLang.ES
                            val tIdx = HydraThemePresets.indexOfFirst { it.id == currentThemePreset }.coerceAtLeast(0)
                            val curPreset = HydraThemePresets[tIdx]
                            ControllerStepperRow(
                                label = if (isEs) "Tema y color de acento" else "Theme & Accent Color",
                                subtitle = s.dpadOrAHint,
                                valueText = if (isEs) curPreset.nameEs else curPreset.nameEn,
                                onStep = { delta ->
                                    val next = (tIdx + delta + HydraThemePresets.size) % HydraThemePresets.size
                                    val preset = HydraThemePresets[next]
                                    scope.launch {
                                        repo.updatePrefs(buildJsonObject { put("themePreset", preset.id) })
                                        repo.showToast(if (isEs) "Tema: ${preset.nameEs}" else "Theme: ${preset.nameEn}")
                                    }
                                },
                            )
                        }
                        item(key = "startup_tab") {
                            val isEs = s.lang == AppLang.ES
                            val stIdx = startupTabOptions.indexOfFirst { it.first == currentStartupTab }.coerceAtLeast(0)
                            ControllerStepperRow(
                                label = if (isEs) "Pestaña de inicio" else "Startup Tab",
                                subtitle = s.dpadOrAHint,
                                valueText = startupTabOptions[stIdx].second,
                                onStep = { delta ->
                                    val next = (stIdx + delta + startupTabOptions.size) % startupTabOptions.size
                                    val (code, name) = startupTabOptions[next]
                                    scope.launch {
                                        repo.updatePrefs(buildJsonObject { put("startupTab", code) })
                                        repo.showToast(if (isEs) "Inicio: $name" else "Startup: $name")
                                    }
                                },
                            )
                        }
                        item(key = "speed_unit") {
                            val isEs = s.lang == AppLang.ES
                            val uIdx = speedUnitOptions.indexOfFirst { it.first == currentSpeedUnit }.coerceAtLeast(0)
                            ControllerStepperRow(
                                label = if (isEs) "Unidad de velocidad" else "Speed Display Unit",
                                subtitle = s.dpadOrAHint,
                                valueText = speedUnitOptions[uIdx].second,
                                onStep = { delta ->
                                    val next = (uIdx + delta + speedUnitOptions.size) % speedUnitOptions.size
                                    val (code, label) = speedUnitOptions[next]
                                    scope.launch {
                                        repo.updatePrefs(buildJsonObject { put("speedUnit", code) })
                                        repo.showToast(if (isEs) "Unidad: $label" else "Unit: $label")
                                    }
                                },
                            )
                        }
                        item(key = "showNsfw") {
                            ToggleRow(s.showNsfwCatalogue, showNsfw) { v ->
                                scope.launch {
                                    repo.setShowNsfw(v)
                                    repo.showToast(if (v) s.nsfwToastOn else s.nsfwToastOff)
                                }
                            }
                        }
                        item(key = "showLibraryBadges") {
                            val isEs = s.lang == AppLang.ES
                            ToggleRow(
                                if (isEs) "Mostrar insignias en biblioteca" else "Show Library Card Badges",
                                showLibraryBadges,
                            ) { v ->
                                scope.launch {
                                    repo.updatePrefs(buildJsonObject { put("showLibraryBadges", v) })
                                }
                            }
                        }
                        item(key = "downloadNotifs") {
                            val isEs = s.lang == AppLang.ES
                            ToggleRow(
                                if (isEs) "Notificaciones al completar descarga" else "Download Completion Notifications",
                                downloadNotifsEnabled,
                            ) { v ->
                                scope.launch {
                                    repo.updatePrefs(buildJsonObject { put("downloadNotificationsEnabled", v) })
                                }
                            }
                        }
                        item(key = "navSounds") {
                            val isEs = s.lang == AppLang.ES
                            ToggleRow(
                                if (isEs) "Sonidos de navegación con mando" else "Controller UI Navigation Sounds",
                                navSoundsEnabled,
                            ) { v ->
                                scope.launch {
                                    repo.updatePrefs(buildJsonObject { put("navSoundsEnabled", v) })
                                }
                            }
                        }
                        item(key = "autoExtract") {
                            ToggleRow(s.autoExtractArchives, autoExtract) { v ->
                                scope.launch {
                                    repo.updatePrefs(buildJsonObject { put("extractFilesByDefault", v) })
                                    repo.showToast("${s.autoExtractArchives}: ${if (v) s.on else s.off}")
                                }
                            }
                        }
                        item(key = "deleteArchives") {
                            ToggleRow(s.deleteArchivesAfterExtract, deleteArchives) { v ->
                                scope.launch {
                                    repo.updatePrefs(buildJsonObject { put("deleteArchiveFilesAfterExtractionByDefault", v) })
                                    repo.showToast("${s.deleteArchivesAfterExtract}: ${if (v) s.on else s.off}")
                                }
                            }
                        }
                        item(key = "seedAfter") {
                            ToggleRow(s.seedAfterDownload, seedAfter) { v ->
                                scope.launch {
                                    repo.updatePrefs(buildJsonObject { put("seedAfterDownloadComplete", v) })
                                    repo.showToast("${s.seedAfterDownload}: ${if (v) s.on else s.off}")
                                }
                            }
                        }
                        item(key = "wifiOnly") {
                            ToggleRow(s.wifiOnlyDownloads, wifiOnly) { v ->
                                scope.launch {
                                    repo.updatePrefs(buildJsonObject { put("wifiOnlyDownloads", v) })
                                    repo.showToast("${s.wifiOnlyDownloads}: ${if (v) s.on else s.off}")
                                }
                            }
                        }
                        item(key = "batteryOpt") {
                            val isEs = s.lang == AppLang.ES
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 2.dp),
                            ) {
                                SmallActionBtn(Icons.Default.BatteryChargingFull, s.disableBatteryOptimization) {
                                    StorageHelper.openBatteryOptimizationSettings(ctx)
                                }
                                SmallActionBtn(
                                    Icons.Default.DeleteSweep,
                                    if (clearingCache) "..." else (if (isEs) "Borrar caché (${formatBytes(cacheSizeBytes)})" else "Clear Cache (${formatBytes(cacheSizeBytes)})"),
                                    HydraColors.Warning,
                                    enabled = !clearingCache,
                                ) {
                                    clearingCache = true
                                    scope.launch {
                                        try {
                                            val freed = withContext(Dispatchers.IO) { clearCacheDir(ctx.cacheDir) }
                                            cacheSizeBytes = withContext(Dispatchers.IO) { computeDirSize(ctx.cacheDir) }
                                            repo.showToast(
                                                if (isEs) "Caché liberada: ${formatBytes(freed)}"
                                                else "Cleared cache: ${formatBytes(freed)}",
                                            )
                                        } finally {
                                            clearingCache = false
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "global_trackers") {
                            val isEs = s.lang == AppLang.ES
                            SettingsCard(if (isEs) "Trackers globales de Torrent" else "Global Torrent Trackers") {
                                ToggleRow(
                                    if (isEs) "Añadir lista manual de trackers" else "Append manual tracker list",
                                    appendTrackers,
                                ) { v ->
                                    scope.launch {
                                        repo.updatePrefs(buildJsonObject { put("appendGlobalTrackers", v) })
                                    }
                                }
                                if (appendTrackers) {
                                    ControllerTextField(
                                        value = manualTrackersDraft,
                                        onValueChange = { manualTrackersDraft = it },
                                        placeholder = "udp://tracker.opentrackr.org:1337/announce",
                                        dismissEditingSignal = dismissEditSignal,
                                        modifier = Modifier.fillMaxWidth(),
                                        onEditingChanged = onEditingTextChange,
                                    )
                                    SmallActionBtn(Icons.Default.Check, if (isEs) "Guardar trackers" else "Save Trackers", HydraColors.TealBright) {
                                        val list = manualTrackersDraft.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                                        scope.launch {
                                            repo.updatePrefs(buildJsonObject {
                                                put("globalTrackers", buildJsonArray { list.forEach { add(JsonPrimitive(it)) } })
                                            })
                                            repo.showToast(if (isEs) "${list.size} tracker(s) guardados" else "Saved ${list.size} tracker(s)")
                                        }
                                    }
                                }
                                ToggleRow(
                                    if (isEs) "Usar lista remota de trackers (URL)" else "Append remote tracker list URL",
                                    appendTrackersUrl,
                                ) { v ->
                                    scope.launch {
                                        repo.updatePrefs(buildJsonObject { put("appendGlobalTrackersUrl", v) })
                                    }
                                }
                                if (appendTrackersUrl) {
                                    ControllerTextField(
                                        value = trackersUrlDraft,
                                        onValueChange = { trackersUrlDraft = it },
                                        placeholder = "https://raw.githubusercontent.com/.../trackers_best.txt",
                                        dismissEditingSignal = dismissEditSignal,
                                        modifier = Modifier.fillMaxWidth(),
                                        onEditingChanged = onEditingTextChange,
                                    )
                                    SmallActionBtn(
                                        Icons.Default.Refresh,
                                        if (refreshingTrackers) "..." else (if (isEs) "Guardar y actualizar URL" else "Save & Fetch URL"),
                                        HydraColors.TealBright,
                                        enabled = !refreshingTrackers,
                                    ) {
                                        val cleanUrl = trackersUrlDraft.trim()
                                        refreshingTrackers = true
                                        scope.launch {
                                            try {
                                                repo.updatePrefs(buildJsonObject { put("globalTrackersUrl", cleanUrl) })
                                                repo.refreshTrackers(cleanUrl)
                                                    .onSuccess { count ->
                                                        repo.showToast(if (isEs) "$count trackers cargados desde URL" else "Loaded $count trackers from URL")
                                                    }
                                                    .onFailure { err ->
                                                        repo.showToast("${err.message}")
                                                    }
                                            } finally {
                                                refreshingTrackers = false
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "debrid" -> {
                        val providers = listOf(
                            Triple("realDebrid", "Real-Debrid", "realDebridApiToken"),
                            Triple("torbox", "TorBox", "torBoxApiToken"),
                            Triple("allDebrid", "AllDebrid", "allDebridApiToken"),
                            Triple("premiumize", "Premiumize", "premiumizeApiToken"),
                        )
                        providers.forEachIndexed { idx, (id, name, tokenKey) ->
                            item(key = id) {
                                val linked = !prefs[tokenKey]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
                                val key = debridDrafts[id] ?: ""
                                val busy = debridBusy[id] == true
                                SettingsCard(if (linked) "$name  •  ${s.connectedSuffix}" else name) {
                                    if (linked) {
                                        Text(s.apiTokenSaved, color = HydraColors.TealBright, fontSize = 11.sp, lineHeight = 14.sp)
                                    }
                                    ControllerTextField(
                                        value = key,
                                        onValueChange = { debridDrafts[id] = it },
                                        placeholder = if (linked) s.replaceApiToken else s.pasteOrTypeToken,
                                        passwordMask = true,
                                        focusRequester = if (idx == 0) firstContentFocus else null,
                                        upFocus = if (idx == 0) activeSectionFocus else null,
                                        dismissEditingSignal = dismissEditSignal,
                                        modifier = Modifier.fillMaxWidth(),
                                        onEditingChanged = onEditingTextChange,
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .hydraFocusable(
                                                    shape = RoundedCornerShape(7.dp),
                                                    cornerRadius = 7.dp,
                                                    enabled = !busy,
                                                    onClick = {
                                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        val clip = cm?.primaryClip
                                                        val pasted = if (clip != null && clip.itemCount > 0) {
                                                            clip.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty().trim()
                                                        } else {
                                                            ""
                                                        }
                                                        if (pasted.isNotEmpty()) {
                                                            debridDrafts[id] = pasted
                                                            repo.showToast(s.toastPasted, log = false)
                                                        } else {
                                                            repo.showToast(s.toastClipboardEmpty, log = false)
                                                        }
                                                    },
                                                )
                                                .background(HydraColors.SurfaceElevated, RoundedCornerShape(7.dp))
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Default.ContentPaste, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                                            Text(s.paste, color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 14.sp)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .hydraFocusable(
                                                    shape = RoundedCornerShape(7.dp),
                                                    cornerRadius = 7.dp,
                                                    enabled = !busy,
                                                    onClick = {
                                                        val trimmed = key.trim()
                                                        if (trimmed.isEmpty()) {
                                                            repo.showToast(s.toastEnterTokenFirst)
                                                            return@hydraFocusable
                                                        }
                                                        debridBusy[id] = true
                                                        scope.launch {
                                                            try {
                                                                repo.testDebrid(id, trimmed).onSuccess {
                                                                    debridDrafts[id] = ""
                                                                    repo.refreshPrefs()
                                                                }
                                                            } finally {
                                                                debridBusy.remove(id)
                                                            }
                                                        }
                                                    },
                                                )
                                                .background(if (busy) HydraColors.SurfaceElevated else HydraColors.Teal, RoundedCornerShape(7.dp))
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                        ) {
                                            Text(
                                                if (busy) s.testing else s.connectAndTest,
                                                color = if (busy) HydraColors.Subtle else Color(0xFF071A16),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                lineHeight = 14.sp,
                                            )
                                        }
                                        if (linked) {
                                            Box(
                                                modifier = Modifier
                                                    .hydraFocusable(
                                                        shape = RoundedCornerShape(7.dp),
                                                        cornerRadius = 7.dp,
                                                        enabled = !busy,
                                                        onClick = { disconnectTarget = Triple(id, name, tokenKey) },
                                                    )
                                                    .background(HydraColors.SurfaceElevated, RoundedCornerShape(7.dp))
                                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                            ) {
                                                Text(s.disconnect, color = HydraColors.Error, fontSize = 12.sp, lineHeight = 14.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "droiddeck" -> {
                        item(key = "dd_card") {
                            val installed = remember { StorageHelper.isDroidDeckInstalled(ctx) }
                            val runners = remember { StorageHelper.detectExternalRunners(ctx) }
                            SettingsCard(s.droidDeckAndRunners) {
                                Text(
                                    if (installed) "${s.detectedPrefix} ${StorageHelper.activeDroidDeckPackage(ctx)}" else s.droidDeckNotDetected,
                                    color = if (installed) HydraColors.TealBright else HydraColors.Warning,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (runners.isNotEmpty()) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        runners.forEach { r ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(HydraColors.TealSoft)
                                                    .border(1.dp, HydraColors.Teal.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            ) {
                                                Text(r.label, color = HydraColors.TealBright, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                                Text(
                                    s.droidDeckGuideFmt(installPath, foldersCount, downloadsPath),
                                    color = HydraColors.Body,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (installed) {
                                        SmallActionBtn(
                                            Icons.Default.SportsEsports,
                                            s.openDroidDeck,
                                            HydraColors.TealBright,
                                            focusRequester = firstContentFocus,
                                            upFocus = activeSectionFocus,
                                        ) {
                                            StorageHelper.launchDroidDeck(ctx)
                                        }
                                    }
                                    val autoArtSyncState = remember {
                                        mutableStateOf(com.hydralauncher.android.core.DroidDeckSyncHelper.isAutoSyncEnabled(ctx))
                                    }
                                    var syncingAllArt by remember { mutableStateOf(false) }
                                    SmallActionBtn(
                                        Icons.Default.Refresh,
                                        if (s.lang == AppLang.ES) {
                                            "Arte y .hydra.json auto: ${if (autoArtSyncState.value) "ON" else "OFF"}"
                                        } else {
                                            "Auto Art & .hydra.json: ${if (autoArtSyncState.value) "ON" else "OFF"}"
                                        },
                                        if (autoArtSyncState.value) HydraColors.TealBright else HydraColors.Muted,
                                        upFocus = activeSectionFocus,
                                    ) {
                                        val next = !autoArtSyncState.value
                                        autoArtSyncState.value = next
                                        com.hydralauncher.android.core.DroidDeckSyncHelper.setAutoSyncEnabled(ctx, next)
                                    }
                                    SmallActionBtn(
                                        Icons.Default.Refresh,
                                        if (syncingAllArt) {
                                            if (s.lang == AppLang.ES) "Sincronizando..." else "Syncing..."
                                        } else {
                                            if (s.lang == AppLang.ES) "Sincronizar arte ahora" else "Sync All Installed Games Now"
                                        },
                                        HydraColors.TealBright,
                                        enabled = !syncingAllArt,
                                        upFocus = activeSectionFocus,
                                    ) {
                                        syncingAllArt = true
                                        scope.launch {
                                            try {
                                                val n = repo.syncAllInstalledToDroidDeck(ctx)
                                                repo.showToast(
                                                    if (s.lang == AppLang.ES) "Sincronizados $n juegos con DroidDeck"
                                                    else "Synced $n games to DroidDeck",
                                                )
                                            } finally {
                                                syncingAllArt = false
                                            }
                                        }
                                    }
                                    SmallActionBtn(
                                        Icons.Default.Refresh,
                                        if (scanningGames) s.scanning else s.scanGames,
                                        enabled = !scanningGames,
                                        focusRequester = if (!installed) firstContentFocus else null,
                                        upFocus = activeSectionFocus,
                                    ) {
                                        scanningGames = true
                                        scope.launch {
                                            try {
                                                val result = withContext(Dispatchers.IO) {
                                                    val dirs = listOf(installPath, downloadsPath)
                                                        .distinct()
                                                        .flatMap { path ->
                                                            runCatching {
                                                                File(path).listFiles()?.filter { it.isDirectory }.orEmpty()
                                                            }.getOrDefault(emptyList())
                                                        }
                                                        .distinctBy { it.absolutePath }
                                                        .sortedBy { it.name.lowercase() }
                                                    dirs.map { dir ->
                                                        val exes = repo.scanExecutables(dir.absolutePath).getOrDefault(emptyList())
                                                        dir.absolutePath to exes
                                                    }
                                                }
                                                scannedGames = result
                                                foldersCount = result.size
                                                repo.showToast(s.toastScannedFolders(result.size), log = false)
                                            } finally {
                                                scanningGames = false
                                            }
                                        }
                                    }
                                }
                                if (scanningGames) {
                                    LinearProgressIndicator(
                                        color = HydraColors.Teal,
                                        trackColor = HydraColors.DarkBackground,
                                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                                    )
                                }
                            }
                        }
                        item(key = "dd_install_folder") {
                            SettingsCard(s.installedGamesFolder) {
                                Text(installPath, color = HydraColors.TealBright, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
                                roots.forEach { r ->
                                    var focused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .hydraFocusable(
                                                shape = RoundedCornerShape(8.dp),
                                                cornerRadius = 8.dp,
                                                scaleOnFocus = 1.015f,
                                                onFocusStateChanged = { focused = it },
                                                onClick = {
                                                    scope.launch {
                                                        repo.setInstallPath(r.path)
                                                    }
                                                },
                                            )
                                            .background(
                                                when {
                                                    r.path == installPath -> HydraColors.TealSoft
                                                    focused -> HydraColors.SurfaceFocused
                                                    else -> HydraColors.DarkBackground
                                                },
                                                RoundedCornerShape(8.dp),
                                            )
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(r.label, color = if (r.path == installPath) HydraColors.TealBright else HydraColors.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
                                            Text(r.path, color = HydraColors.Subtle, fontSize = 11.sp, lineHeight = 14.sp)
                                        }
                                        Text("${formatBytes(r.freeBytes)} ${s.free}", color = HydraColors.Body, fontSize = 11.sp, lineHeight = 14.sp)
                                    }
                                }
                                SmallActionBtn(Icons.Default.Folder, s.browseFolder, HydraColors.TealBright) {
                                    folderPickerMode = "install"
                                }
                            }
                        }
                        items(scannedGames, key = { it.first }) { (fullPath, exes) ->
                            val name = File(fullPath).name
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(10.dp),
                                        cornerRadius = 10.dp,
                                        scaleOnFocus = 1.015f,
                                        onFocusStateChanged = { focused = it },
                                        onClick = {
                                            val recExe = exes.firstOrNull { it.recommended }?.absolutePath
                                            if (recExe != null && StorageHelper.launchGameInDroidDeck(ctx, recExe)) {
                                                repo.showToast(s.toastLaunchingInDroidDeck, log = false)
                                            } else {
                                                val target = recExe ?: fullPath
                                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("DroidDeck EXE", target))
                                                repo.showToast(s.toastCopied(target), log = false)
                                            }
                                        },
                                    )
                                    .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(name, color = HydraColors.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
                                    val rec = exes.firstOrNull { it.recommended }
                                    Text(
                                        rec?.let { "★ ${it.relativePath} (${formatBytes(it.sizeBytes)})" } ?: s.exesFoundFmt(exes.size),
                                        color = if (rec != null) HydraColors.TealBright else HydraColors.Subtle,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(if (exes.any { it.recommended }) s.aLaunch else s.aCopy, color = HydraColors.TealBright, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    "account" -> {
                        item(key = "auth_card") {
                            val isEs = s.lang == AppLang.ES
                            SettingsCard(s.hydraCloudAccount) {
                                if (auth.loggedIn) {
                                    Text(s.signedInAs(auth.displayName ?: auth.username ?: "Hydra"), color = HydraColors.TealBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SmallActionBtn(
                                            Icons.Default.Person,
                                            if (isEs) "Perfil y privacidad" else "Profile & Privacy",
                                            HydraColors.TealBright,
                                            focusRequester = firstContentFocus,
                                            upFocus = activeSectionFocus,
                                        ) {
                                            showProfileOverlay = true
                                        }
                                        SmallActionBtn(
                                            Icons.Default.Sync,
                                            if (syncingCloud) "..." else (if (isEs) "Sincronizar biblioteca" else "Sync Library"),
                                            HydraColors.TealBright,
                                            enabled = !syncingCloud,
                                            upFocus = activeSectionFocus,
                                        ) {
                                            syncingCloud = true
                                            scope.launch {
                                                try {
                                                    repo.syncCloudLibrary()
                                                } finally {
                                                    syncingCloud = false
                                                }
                                            }
                                        }
                                        SmallActionBtn(Icons.AutoMirrored.Filled.Logout, s.signOut, HydraColors.Error, upFocus = activeSectionFocus) {
                                            scope.launch { repo.logout() }
                                        }
                                    }
                                } else {
                                    Text(s.signInOptionalDesc, color = HydraColors.Body, fontSize = 12.sp)
                                    SmallActionBtn(Icons.AutoMirrored.Filled.Login, s.signIn, HydraColors.TealBright, focusRequester = firstContentFocus, upFocus = activeSectionFocus) {
                                        onRequestSignIn()
                                    }
                                }
                            }
                        }
                        item(key = "notifications_card") {
                            val isEs = s.lang == AppLang.ES
                            SettingsCard(s.dt("notifications_page.title", "Notifications", "Notificaciones")) {
                                Text(
                                    if (isEs) "${notifications.unreadCount} sin leer  •  ${notifications.items.size} total (locales y Hydra Cloud)"
                                    else "${notifications.unreadCount} unread  •  ${notifications.items.size} total (local & Hydra Cloud)",
                                    color = HydraColors.Body,
                                    fontSize = 12.sp,
                                )
                                SmallActionBtn(
                                    Icons.Default.Notifications,
                                    if (isEs) "Abrir bandeja de notificaciones" else "Open Notifications Inbox",
                                    HydraColors.TealBright,
                                ) {
                                    showNotificationsOverlay = true
                                }
                            }
                        }
                    }
                    "about" -> {
                        item(key = "about_info") {
                            val isEs = s.lang == AppLang.ES
                            SettingsCard(if (isEs) "Hydra Android Fork" else "Hydra Android Fork") {
                                Text(
                                    "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})  •  Rust Core Hydra v5.0.4",
                                    color = HydraColors.TealBright,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "${Build.MANUFACTURER} ${Build.MODEL}  •  Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})  •  arm64-v8a",
                                    color = HydraColors.Body,
                                    fontSize = 11.sp,
                                )
                                Text(
                                    if (isEs) "Caché de imágenes y temporales: ${formatBytes(cacheSizeBytes)}"
                                    else "Image & temp cache usage: ${formatBytes(cacheSizeBytes)}",
                                    color = HydraColors.Subtle,
                                    fontSize = 11.sp,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SmallActionBtn(
                                        Icons.Default.SportsEsports,
                                        if (isEs) "Diagnóstico de mando" else "Gamepad Diagnostics",
                                        HydraColors.TealBright,
                                        focusRequester = firstContentFocus,
                                        upFocus = activeSectionFocus,
                                    ) {
                                        showGamepadDiag = true
                                    }
                                    SmallActionBtn(
                                        Icons.Default.SystemUpdate,
                                        if (checkingUpdate) "..." else (if (isEs) "Buscar actualizaciones" else "Check for Updates"),
                                        HydraColors.Muted,
                                        enabled = !checkingUpdate,
                                        upFocus = activeSectionFocus,
                                    ) {
                                        checkingUpdate = true
                                        updateError = null
                                        scope.launch {
                                            try {
                                                repo.checkLatestRelease(BuildConfig.VERSION_NAME)
                                                    .onSuccess { rel ->
                                                        latestRelease = rel
                                                        repo.showToast(
                                                            if (rel.isNewer) {
                                                                if (isEs) "Nueva versión upstream: ${rel.tagName}" else "New upstream release: ${rel.tagName}"
                                                            } else {
                                                                if (isEs) "Al día con Hydra ${rel.tagName}" else "Up to date with Hydra ${rel.tagName}"
                                                            },
                                                        )
                                                    }
                                                    .onFailure { err ->
                                                        updateError = err.message
                                                        repo.showToast("${err.message}")
                                                    }
                                            } finally {
                                                checkingUpdate = false
                                            }
                                        }
                                    }
                                }
                                latestRelease?.let { rel ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(HydraColors.SurfaceElevated)
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            if (rel.isNewer) {
                                                if (isEs) "Actualización upstream disponible: ${rel.tagName} (${rel.publishedAt})"
                                                else "Upstream update available: ${rel.tagName} (${rel.publishedAt})"
                                            } else {
                                                if (isEs) "Actualizado — última versión upstream: ${rel.tagName} (${rel.publishedAt})"
                                                else "Up to date — latest upstream: ${rel.tagName} (${rel.publishedAt})"
                                            },
                                            color = if (rel.isNewer) HydraColors.Warning else HydraColors.TealBright,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (rel.body.isNotBlank()) {
                                            Text(rel.body, color = HydraColors.Body, fontSize = 10.sp, lineHeight = 14.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                if (updateError != null) {
                                    Text(updateError ?: "", color = HydraColors.Error, fontSize = 11.sp)
                                }
                            }
                        }
                        item(key = "whats_new") {
                            val isEs = s.lang == AppLang.ES
                            SettingsCard(if (isEs) "Novedades (Paridad PC v5.0.4)" else "What's New (PC v5.0.4 Parity)") {
                                Text(
                                    if (isEs) {
                                        "• Catálogo completo: 7 ordenaciones, ProtonDB, Steam Deck, año, etiquetas, historial y sugerencias\n" +
                                            "• Ficha de juego: HLTB, requisitos, idiomas, tráilers (ExoPlayer), similares, reseñas y logros\n" +
                                            "• Descargas y DroidDeck: instalador setup.exe en 1 toque, límite de subida, trackers globales, Pause/Resume All, compartir torrent\n" +
                                            "• Biblioteca: colecciones personalizadas, ocultar juegos, escáner de juegos instalados, mover juego, SteamGridDB\n" +
                                            "• Hydra Cloud: sincronización de biblioteca, perfil/privacidad, bandeja de notificaciones\n" +
                                            "• Portátil: 6 temas (incluido OLED puro), MB/s vs Mbps, sonidos de navegación, diagnóstico de mando y enlaces hydralauncher://"
                                    } else {
                                        "• Full Catalogue: 7 sorts, ProtonDB, Steam Deck, release year, tags, search history & suggestions\n" +
                                            "• Game Details: HLTB, PC specs, languages, trailers (ExoPlayer), similar games, reviews & achievements\n" +
                                            "• Downloads & DroidDeck: 1-tap setup.exe installer, upload limit, global trackers, Pause/Resume All, seeding\n" +
                                            "• Library: custom collections, hidden games, installed-games scanner, transfer/move game, SteamGridDB artwork\n" +
                                            "• Hydra Cloud: bidirectional library sync, profile & privacy, merged notifications inbox\n" +
                                            "• Handheld: 6 themes (including OLED Black), MB/s vs Mbps, UI nav sounds, gamepad diagnostics & hydralauncher:// deep links"
                                    },
                                    color = HydraColors.Body,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }
                    }
                    "logs" -> {
                        item(key = "log_actions") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallActionBtn(Icons.Default.ContentCopy, s.copyLogs, HydraColors.TealBright, focusRequester = firstContentFocus, upFocus = activeSectionFocus) {
                                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Hydra Logs", logs.joinToString("\n") { it.message }))
                                    repo.showToast(s.toastLogsCopied, log = false)
                                }
                                SmallActionBtn(Icons.Default.DeleteSweep, s.clear, HydraColors.Error, upFocus = activeSectionFocus) {
                                    repo.clearLogs()
                                    repo.showToast(s.toastLogsCleared, log = false)
                                }
                            }
                        }
                        items(logs.asReversed(), key = { it.id }) { entry ->
                            var focused by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(6.dp),
                                        cornerRadius = 6.dp,
                                        scaleOnFocus = 1.005f,
                                        onFocusStateChanged = { focused = it },
                                        onClick = {
                                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Hydra Log", entry.message))
                                            repo.showToast(if (s.lang == AppLang.ES) "Línea copiada" else "Copied line", log = false)
                                        },
                                    )
                                    .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Text(entry.message, color = HydraColors.Body, fontSize = 10.sp, lineHeight = 13.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        val disc = disconnectTarget
        if (disc != null) {
            val (id, name, tokenKey) = disc
            val cancelFocus = remember { FocusRequester() }
            RequestInitialFocus(cancelFocus, id)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD2060608))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isCompact) 0.92f else 0.56f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(HydraColors.DarkBackground)
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(s.disconnectProviderTitle(name), color = HydraColors.Error, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(s.disconnectProviderBody(name), color = HydraColors.Body, fontSize = 12.sp)
                    MenuActionRow(Icons.Default.LinkOff, s.confirmDisconnect, HydraColors.Error) {
                        scope.launch {
                            repo.updatePrefs(buildJsonObject { put(tokenKey, "") })
                            repo.showToast("$name: ${s.disconnect}")
                            disconnectTarget = null
                            withFrameNanos { }
                            runCatching { firstContentFocus.requestFocus() }
                        }
                    }
                    MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted, focusRequester = cancelFocus) {
                        disconnectTarget = null
                    }
                }
            }
        }

        val activePickerMode = folderPickerMode
        if (activePickerMode != null) {
            FolderPickerOverlay(
                repo = repo,
                roots = roots,
                initialPath = if (activePickerMode == "install") installPath else downloadsPath,
                isCompact = isCompact,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onSelect = { chosen ->
                    folderPickerMode = null
                    scope.launch {
                        if (activePickerMode == "install") {
                            repo.setInstallPath(chosen)
                        } else {
                            repo.updatePrefs(buildJsonObject { put("downloadsPath", chosen) })
                            repo.rememberSavedDownloadPath(chosen)
                            repo.showToast(s.toastDownloadsSetTo(chosen))
                        }
                    }
                },
                onDismiss = { folderPickerMode = null },
            )
        }

        if (showProfileOverlay) {
            ProfileOverlay(
                repo = repo,
                isCompact = isCompact,
                onDismiss = { showProfileOverlay = false },
            )
        }

        if (showNotificationsOverlay) {
            NotificationsOverlay(
                repo = repo,
                isCompact = isCompact,
                onDismiss = { showNotificationsOverlay = false },
            )
        }

        if (showLanguagePicker) {
            LanguagePickerOverlay(
                currentPrefCode = currentLang,
                isCompact = isCompact,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onSelect = { code, name ->
                    showLanguagePicker = false
                    scope.launch {
                        repo.updatePrefs(buildJsonObject { put("language", code) })
                        repo.showToast(s.toastLanguageSet(name))
                    }
                },
                onDismiss = { showLanguagePicker = false },
            )
        }

        if (showGamepadDiag) {
            GamepadDiagnosticsOverlay(
                isCompact = isCompact,
                onDismiss = { showGamepadDiag = false },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderPickerOverlay(
    repo: HydraRepository,
    roots: List<StorageRoot>,
    initialPath: String,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val minRoot = remember { StorageHelper.externalStorageRoot() }
    var currentDir by remember {
        val f = File(initialPath)
        mutableStateOf(if (f.exists() && f.isDirectory && f.canRead()) f else minRoot)
    }
    var subDirs by remember { mutableStateOf<List<File>>(emptyList()) }
    var dirError by remember { mutableStateOf<String?>(null) }
    var dirLoading by remember { mutableStateOf(true) }
    var dirWritable by remember { mutableStateOf(true) }
    var showNewFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val selectFocus = remember { FocusRequester() }
    BindRightStickScroll(listState)
    RequestInitialFocus(selectFocus, currentDir.absolutePath, showNewFolder, enabled = !showNewFolder)

    LaunchedEffect(currentDir.absolutePath, refreshTick) {
        dirLoading = true
        dirError = null
        listState.scrollToItem(0)
        val result = withContext(Dispatchers.IO) {
            val writable = runCatching { currentDir.canWrite() }.getOrDefault(false)
            val list = runCatching { currentDir.listFiles() }.getOrNull()
            if (list == null) {
                Triple(emptyList<File>(), "Cannot read this folder (check All Files permission).", writable)
            } else {
                Triple(
                    list.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() },
                    null,
                    writable,
                )
            }
        }
        subDirs = result.first
        dirError = result.second
        dirWritable = result.third
        dirLoading = false
    }

    val allowedRoots = remember(roots) {
        val base = mutableListOf(StorageHelper.externalStorageRoot())
        roots.forEach { r ->
            val p = r.path.substringBefore("/JuegosPC").takeIf { it.isNotBlank() }?.let(::File)
            if (p != null && p.exists() && p.canRead() && base.none { it.absolutePath == p.absolutePath }) {
                base.add(p)
            }
        }
        base
    }

    fun canGoParent(dir: File): Boolean {
        val parent = dir.parentFile ?: return false
        if (!parent.canRead()) return false
        return allowedRoots.any { root ->
            parent.absolutePath == root.absolutePath || parent.absolutePath.startsWith(root.absolutePath + "/")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .onPreviewKeyEvent { event ->
                if (!showNewFolder && event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BUTTON_X && event.nativeKeyEvent.repeatCount == 0) {
                    onSelect(currentDir.absolutePath)
                    true
                } else {
                    false
                }
            }
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.94f else 0.76f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(S.chooseFolderTitle, color = HydraColors.Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        currentDir.absolutePath + if (!dirWritable) "  (read-only)" else "",
                        color = if (dirWritable) HydraColors.TealBright else HydraColors.Warning,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .hydraFocusable(
                                cornerRadius = 7.dp,
                                shape = RoundedCornerShape(7.dp),
                                focusRequester = selectFocus,
                                onClick = { onSelect(currentDir.absolutePath) },
                            )
                            .background(HydraColors.Teal, RoundedCornerShape(7.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.Check, null, tint = Color(0xFF071A16), modifier = Modifier.size(14.dp))
                        Text("${S.useThisFolder} (X)", color = Color(0xFF071A16), fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    Box(
                        modifier = Modifier
                            .hydraFocusable(cornerRadius = 7.dp, shape = RoundedCornerShape(7.dp), onClick = onDismiss)
                            .background(HydraColors.Surface, RoundedCornerShape(7.dp))
                            .padding(6.dp),
                    ) {
                        Icon(Icons.Default.Close, null, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                allowedRoots.forEach { root ->
                    val label = if (StorageHelper.isExternalStorageRoot(root)) (if (S.lang == AppLang.ES) "Interno" else "Internal") else root.name.ifEmpty { root.absolutePath }
                    SmallActionBtn(Icons.Default.Folder, label, if (currentDir.absolutePath.startsWith(root.absolutePath)) HydraColors.TealBright else HydraColors.Muted) {
                        currentDir = root
                    }
                }
                SmallActionBtn(Icons.Default.CreateNewFolder, if (S.lang == AppLang.ES) "Nueva carpeta" else "New Folder") {
                    showNewFolder = !showNewFolder
                    newFolderName = ""
                }
            }

            if (showNewFolder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ControllerTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        placeholder = S.newFolderPlaceholder,
                        dismissEditingSignal = dismissEditSignal,
                        modifier = Modifier.weight(1f),
                        onEditingChanged = onEditingTextChange,
                    )
                    val sFolder = S
                    SmallActionBtn(Icons.Default.Check, sFolder.createFolder, HydraColors.TealBright) {
                        val name = newFolderName.trim()
                        if (name.isEmpty() || name.contains('/') || name == "." || name == "..") {
                            repo.showToast(sFolder.toastCouldNotCreateFolder)
                            return@SmallActionBtn
                        }
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { File(currentDir, name).mkdirs() }.getOrDefault(false)
                            }
                            if (ok) {
                                repo.showToast(sFolder.toastFolderCreated(name))
                                showNewFolder = false
                                newFolderName = ""
                                refreshTick++
                            } else {
                                repo.showToast(sFolder.toastCouldNotCreateFolder)
                            }
                        }
                    }
                }
            }

            when {
                dirLoading -> {
                    Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
                dirError != null -> {
                    Text(dirError ?: "", color = HydraColors.Error, fontSize = 12.sp, modifier = Modifier.padding(vertical = 18.dp))
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.height(210.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val parent = currentDir.parentFile
                        if (parent != null && canGoParent(currentDir)) {
                            item(key = "..") {
                                FolderRow(S.parentFolder, parent.absolutePath) { currentDir = parent }
                            }
                        }
                        items(subDirs, key = { it.absolutePath }) { dir ->
                            FolderRow(dir.name, dir.absolutePath) { currentDir = dir }
                        }
                        if (subDirs.isEmpty()) {
                            item {
                                Text(S.noSubfolders, color = HydraColors.Subtle, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(name: String, path: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hydraFocusable(
                shape = RoundedCornerShape(8.dp),
                cornerRadius = 8.dp,
                scaleOnFocus = 1.015f,
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Folder, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
            Text(path, color = HydraColors.Subtle, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(HydraColors.Surface)
            .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = HydraColors.Muted, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hydraFocusable(
                shape = RoundedCornerShape(8.dp),
                cornerRadius = 8.dp,
                scaleOnFocus = 1.015f,
                onFocusStateChanged = { focused = it },
                onClick = { onChange(!checked) },
            )
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = HydraColors.Body, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF071A16), checkedTrackColor = HydraColors.Teal),
            modifier = Modifier.focusProperties { canFocus = false },
        )
    }
}

private fun computeDirSize(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    dir.walkTopDown().forEach { f ->
        if (f.isFile) total += f.length()
    }
    return total
}

private fun clearCacheDir(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    val before = computeDirSize(dir)
    dir.listFiles()?.forEach { child ->
        runCatching { child.deleteRecursively() }
    }
    val after = computeDirSize(dir)
    return (before - after).coerceAtLeast(0L)
}
