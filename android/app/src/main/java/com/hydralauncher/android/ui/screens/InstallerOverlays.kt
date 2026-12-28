package com.hydralauncher.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydralauncher.android.core.ExecutableCandidate
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.InstallerInfo
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyListFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Controller-first overlay to pick & persist a game's playable `.exe`
 * (either from ranked detected candidates or by browsing storage folders).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExecutablePickerOverlay(
    repo: HydraRepository,
    shop: String,
    objectId: String,
    title: String,
    initialFolder: String?,
    currentExecutable: String?,
    initialCandidates: List<ExecutableCandidate> = emptyList(),
    installRoot: String? = null,
    isCompact: Boolean = false,
    dismissOverlaySignal: Int = 0,
    onBound: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val s = S
    val prefs by repo.prefs.collectAsState()
    val resolvedInstallRoot = installRoot?.takeIf { it.isNotBlank() }
        ?: prefs["installPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: prefs["downloadsPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: StorageHelper.defaultDownloadDir()
    val startMode = if (initialCandidates.isNotEmpty()) "detected" else "browse"
    var mode by remember { mutableStateOf(startMode) }
    var candidates by remember { mutableStateOf(initialCandidates) }
    var loadingCandidates by remember { mutableStateOf(initialCandidates.isEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }

    val startDir = remember(initialFolder, resolvedInstallRoot) {
        val f = initialFolder?.let(::File)
        val rootDir = File(resolvedInstallRoot)
        when {
            f != null && f.exists() && f.isDirectory -> f
            rootDir.isDirectory -> rootDir
            else -> StorageHelper.externalStorageRoot()
        }
    }
    var currentDir by remember { mutableStateOf(startDir) }
    var dirEntries by remember { mutableStateOf<List<File>>(emptyList()) }
    var dirLoading by remember { mutableStateOf(false) }

    val detectedListState = rememberLazyListState()
    val browseListState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            onDismiss()
        }
    }

    LaunchedEffect(shop, objectId) {
        if (initialCandidates.isEmpty()) {
            loadingCandidates = true
            repo.scanInstalledExecutables(shop, objectId).onSuccess { res ->
                candidates = res.candidates
                if (candidates.isNotEmpty()) mode = "detected"
            }
            loadingCandidates = false
        }
    }

    LaunchedEffect(mode, currentDir.absolutePath) {
        if (mode != "browse") return@LaunchedEffect
        dirLoading = true
        browseListState.scrollToItem(0)
        dirEntries = withContext(Dispatchers.IO) {
            runCatching {
                currentDir.listFiles().orEmpty()
                    .filter { !it.name.startsWith(".") && (it.isDirectory || it.name.lowercase().endsWith(".exe")) }
                    .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
            }.getOrDefault(emptyList())
        }
        dirLoading = false
    }

    BindRightStickScroll(if (mode == "detected") detectedListState else browseListState)
    RequestInitialFocus(
        firstFocus,
        mode,
        loadingCandidates,
        dirLoading,
        candidates.isNotEmpty(),
        dirEntries.isNotEmpty(),
        enabled = !saving,
    )

    fun bind(path: String?) {
        if (saving) return
        saving = true
        scope.launch {
            try {
                repo.setGameExecutable(shop, objectId, path, title).onSuccess {
                    onBound(path)
                }
            } finally {
                saving = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC060608))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.95f else 0.78f)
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
                    Text(s.selectGameExeTitle, color = HydraColors.Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(title, color = HydraColors.TealBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(cornerRadius = 7.dp, shape = RoundedCornerShape(7.dp), focusRequester = closeFocus, onClick = onDismiss)
                        .background(HydraColors.Surface, RoundedCornerShape(7.dp))
                        .padding(6.dp),
                ) {
                    Icon(Icons.Default.Close, s.close, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                }
            }

            if (!currentExecutable.isNullOrBlank()) {
                Text(
                    "${s.currentlyBoundPrefix} $currentExecutable",
                    color = HydraColors.Subtle,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallActionBtn(
                    Icons.Default.Search,
                    s.detectedTab(candidates.size),
                    if (mode == "detected") HydraColors.TealBright else HydraColors.Muted,
                ) { mode = "detected" }
                SmallActionBtn(
                    Icons.Default.Folder,
                    s.browseFoldersTab,
                    if (mode == "browse") HydraColors.TealBright else HydraColors.Muted,
                ) { mode = "browse" }
                SmallActionBtn(
                    Icons.Default.FolderOpen,
                    s.gamesFolderBtn,
                    HydraColors.Muted,
                ) {
                    val target = File(resolvedInstallRoot)
                    if (target.isDirectory) currentDir = target
                    mode = "browse"
                }
                if (!currentExecutable.isNullOrBlank()) {
                    SmallActionBtn(Icons.Default.Close, s.clearBinding, HydraColors.Warning, enabled = !saving) {
                        bind(null)
                    }
                }
            }

            if (mode == "detected") {
                when {
                    loadingCandidates -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("  ${s.scanningForExes}", color = HydraColors.Subtle, fontSize = 12.sp)
                        }
                    }
                    candidates.isEmpty() -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(s.noExesAutoFound, color = HydraColors.Subtle, fontSize = 12.sp)
                            SmallActionBtn(Icons.Default.Folder, s.browseStorage, HydraColors.TealBright, focusRequester = firstFocus) {
                                mode = "browse"
                            }
                        }
                    }
                    else -> {
                        val detectedCoord = rememberLazyListFocusCoordinator(detectedListState)
                        LazyColumn(
                            state = detectedListState,
                            modifier = Modifier.height(225.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(candidates, key = { _, c -> c.absolutePath }) { idx, exe ->
                                var focused by remember { mutableStateOf(false) }
                                val isCurrent = exe.absolutePath == currentExecutable
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(8.dp),
                                            cornerRadius = 8.dp,
                                            enabled = !saving,
                                            scaleOnFocus = 1.015f,
                                            focusRequester = if (idx == 0) firstFocus else detectedCoord.requesterFor(idx),
                                            onUpDown = { d ->
                                                when {
                                                    d < 0 && idx == 1 -> runCatching { firstFocus.requestFocus() }.isSuccess
                                                    d < 0 && idx > 1 -> detectedCoord.moveTo(idx - 1, candidates.size)
                                                    d > 0 && idx + 1 < candidates.size -> detectedCoord.moveTo(idx + 1, candidates.size)
                                                    else -> false
                                                }
                                            },
                                            onFocusStateChanged = { focused = it },
                                            onClick = { bind(exe.absolutePath) },
                                        )
                                        .background(
                                            when {
                                                isCurrent -> HydraColors.TealSoft
                                                focused -> HydraColors.SurfaceFocused
                                                else -> HydraColors.Surface
                                            },
                                            RoundedCornerShape(8.dp),
                                        )
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        if (isCurrent) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.InsertDriveFile,
                                        null,
                                        tint = if (exe.recommended || isCurrent) HydraColors.TealBright else HydraColors.Subtle,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            (if (exe.recommended) "★ " else "") + exe.name,
                                            color = if (exe.recommended || isCurrent) HydraColors.TealBright else HydraColors.Muted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            exe.absolutePath,
                                            color = HydraColors.Subtle,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(formatBytes(exe.sizeBytes), color = HydraColors.Body, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                Text(currentDir.absolutePath, color = HydraColors.TealBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!StorageHelper.isExternalStorageRoot(currentDir)) {
                    SmallActionBtn(
                        Icons.Default.CheckCircle,
                        s.useThisFolderFindExe,
                        HydraColors.TealBright,
                        enabled = !saving && !dirLoading,
                    ) {
                        scope.launch {
                            repo.scanExecutables(currentDir.absolutePath).onSuccess { found ->
                                val playable = found.filter { exe ->
                                    val lower = exe.name.lowercase()
                                    lower != "setup.exe" &&
                                        !lower.startsWith("setup") &&
                                        !lower.startsWith("install") &&
                                        !lower.startsWith("unins") &&
                                        !lower.contains("quicksfv")
                                }
                                val recommended = playable.filter { it.recommended }
                                when {
                                    recommended.size == 1 -> bind(recommended.first().absolutePath)
                                    playable.isNotEmpty() -> {
                                        candidates = playable
                                        mode = "detected"
                                    }
                                    else -> repo.showToast(s.toastNoPlayableExeInFolder)
                                }
                            }.onFailure {
                                repo.showToast("${it.message}")
                            }
                        }
                    }
                }
                if (dirLoading) {
                    Box(modifier = Modifier.fillMaxWidth().height(210.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    }
                } else {
                    val readableParent = currentDir.parentFile?.takeIf { it.canRead() && !StorageHelper.isExternalStorageRoot(currentDir) }
                    val browseCoord = rememberLazyListFocusCoordinator(browseListState, itemIndexOffset = if (readableParent != null) 1 else 0)
                    val parentFocus = remember { FocusRequester() }
                    LazyColumn(
                        state = browseListState,
                        modifier = Modifier.height(210.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (readableParent != null) {
                            item(key = "..") {
                                PickerRow(
                                    name = s.parentFolder,
                                    subtitle = readableParent.absolutePath,
                                    isDir = true,
                                    focusRequester = if (dirEntries.isEmpty()) firstFocus else parentFocus,
                                    onUpDown = { d ->
                                        if (d > 0 && dirEntries.isNotEmpty()) runCatching { firstFocus.requestFocus() }.isSuccess else false
                                    },
                                ) {
                                    currentDir = readableParent
                                }
                            }
                        }
                        itemsIndexed(dirEntries, key = { _, f -> f.absolutePath }) { idx, f ->
                            PickerRow(
                                name = f.name,
                                subtitle = if (f.isDirectory) f.absolutePath else formatBytes(f.length()),
                                isDir = f.isDirectory,
                                focusRequester = if (idx == 0) firstFocus else browseCoord.requesterFor(idx),
                                onUpDown = { d ->
                                    when {
                                        d < 0 && idx == 0 && readableParent != null -> runCatching { parentFocus.requestFocus() }.isSuccess
                                        d < 0 && idx == 1 -> runCatching { firstFocus.requestFocus() }.isSuccess
                                        d < 0 && idx > 1 -> browseCoord.moveTo(idx - 1, dirEntries.size)
                                        d > 0 && idx + 1 < dirEntries.size -> browseCoord.moveTo(idx + 1, dirEntries.size)
                                        else -> false
                                    }
                                },
                            ) {
                                if (f.isDirectory) currentDir = f else bind(f.absolutePath)
                            }
                        }
                        if (dirEntries.isEmpty()) {
                            item(key = "empty") {
                                Text("No folders or .exe files here.", color = HydraColors.Subtle, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(
    name: String,
    subtitle: String,
    isDir: Boolean,
    focusRequester: FocusRequester? = null,
    onUpDown: ((Int) -> Boolean)? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hydraFocusable(
                shape = RoundedCornerShape(8.dp),
                cornerRadius = 8.dp,
                scaleOnFocus = 1.015f,
                focusRequester = focusRequester,
                onUpDown = onUpDown,
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            if (isDir) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
            null,
            tint = if (isDir) HydraColors.TealBright else HydraColors.Muted,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(name, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = HydraColors.Subtle, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Android Repack Installer assistant: guides installing `setup.exe` repacks
 * (FitGirl, DODI, Inno Setup, NSIS) via DroidDeck / Winlator / GameHub / ZArchiver,
 * scans for the installed `.exe` afterwards, and safely cleans up repack files.
 */
@Composable
fun RepackInstallerOverlay(
    repo: HydraRepository,
    shop: String,
    objectId: String,
    title: String,
    isCompact: Boolean = false,
    dismissOverlaySignal: Int = 0,
    onExecutableBound: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = S
    val scroll = rememberScrollState()
    val primaryFocus = remember { FocusRequester() }
    val prefs by repo.prefs.collectAsState()
    val installRoot = prefs["installPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: prefs["downloadsPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: StorageHelper.defaultDownloadDir()
    val directInstallerSupported = remember { StorageHelper.supportsDroidDeckDirectInstaller(ctx) }
    val runners = remember { StorageHelper.detectExternalRunners(ctx) }
    val windowsRunners = remember(runners) {
        runners.filter { it.kind in setOf("winlator", "gamehub", "micewine") }
    }

    var info by remember { mutableStateOf<InstallerInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var scanning by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var verifyResult by remember { mutableStateOf<com.hydralauncher.android.core.RepackVerifyResult?>(null) }
    var installMode by remember { mutableStateOf("guided") }
    var showExePicker by remember { mutableStateOf(false) }
    var pickerCandidates by remember { mutableStateOf<List<ExecutableCandidate>>(emptyList()) }
    var confirmCleanup by remember { mutableStateOf(false) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }
    val lowRamDevice = remember(ctx) {
        val am = ctx.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo()
        am?.getMemoryInfo(mi)
        mi.totalMem in 1L..(12L * 1024 * 1024 * 1024)
    }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            when {
                showExePicker -> showExePicker = false
                confirmCleanup -> confirmCleanup = false
                else -> onDismiss()
            }
        }
    }

    LaunchedEffect(shop, objectId) {
        loading = true
        repo.fetchInstallerInfo(shop, objectId).onSuccess {
            info = it
            installMode = it.defaultMode
        }.onFailure {
            val isEs = s.lang == AppLang.ES
            repo.showToast(if (isEs) "Error al comprobar el instalador: ${it.message}" else "Installer check failed: ${it.message}")
        }
        loading = false
    }

    if (showExePicker) {
        ExecutablePickerOverlay(
            repo = repo,
            shop = shop,
            objectId = objectId,
            title = title,
            initialFolder = if (info?.playableExes.isNullOrEmpty()) installRoot else info?.downloadFolder,
            currentExecutable = info?.executablePath,
            initialCandidates = pickerCandidates,
            installRoot = installRoot,
            isCompact = isCompact,
            dismissOverlaySignal = 0,
            onBound = { path ->
                showExePicker = false
                info = info?.copy(executablePath = path, finishedStep = if (path != null) "play" else "install")
                onExecutableBound(path)
            },
            onDismiss = { showExePicker = false },
        )
        return
    }

    BindRightStickScroll(scroll)
    RequestInitialFocus(primaryFocus, loading, confirmCleanup, info?.installerPath, enabled = !loading)

    val current = info
    val lowSpace = current != null && current.folderSizeBytes > 0L && current.freeBytes in 1 until (current.folderSizeBytes * 2L)
    val canCleanup = remember(current) {
        val exe = current?.executablePath
        val folder = current?.downloadFolder
        if (exe.isNullOrBlank() || folder.isNullOrBlank()) {
            false
        } else {
            val ef = File(exe)
            ef.isFile && !ef.absolutePath.startsWith(File(folder).absolutePath.trimEnd('/') + "/")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC060608))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.95f else 0.66f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .verticalScroll(scroll)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (confirmCleanup) s.deleteRepackFilesTitle else s.installRepackTitle,
                            color = if (confirmCleanup) HydraColors.Error else HydraColors.Muted,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (current != null && !confirmCleanup) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(HydraColors.TealSoft)
                                    .border(1.dp, HydraColors.Teal.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(s.localizeInstallerType(current.installerType), color = HydraColors.TealBright, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(title, color = HydraColors.Body, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(cornerRadius = 7.dp, shape = RoundedCornerShape(7.dp), onClick = {
                            if (confirmCleanup) confirmCleanup = false else onDismiss()
                        })
                        .background(HydraColors.Surface, RoundedCornerShape(7.dp))
                        .padding(6.dp),
                ) {
                    Icon(Icons.Default.Close, s.close, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                }
            }

            if (loading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("  ${s.inspectingInstaller}", color = HydraColors.Subtle, fontSize = 12.sp)
                }
            } else if (confirmCleanup && current != null) {
                Text(
                    s.deleteRepackConfirmBody(
                        formatBytes(current.folderSizeBytes),
                        current.downloadFolder.orEmpty(),
                        current.executablePath.orEmpty(),
                    ),
                    color = HydraColors.Body,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                MenuActionRow(Icons.Default.DeleteForever, s.confirmDeleteRepackFiles, HydraColors.Error, primaryFocus) {
                    scope.launch {
                        repo.deleteInstallerFiles(shop, objectId).onSuccess {
                            confirmCleanup = false
                            onDismiss()
                        }
                    }
                }
                MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted) {
                    confirmCleanup = false
                }
            } else if (current != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    current.installerPath?.let {
                        Text("${s.installerPrefix} $it", color = HydraColors.TealBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        s.installerStatsFmt(formatBytes(current.folderSizeBytes), current.binCount, formatBytes(current.freeBytes)),
                        color = HydraColors.Body,
                        fontSize = 11.sp,
                    )
                    if (current.missingParts.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Warning, null, tint = HydraColors.Error, modifier = Modifier.size(14.dp))
                            Text(
                                if (s.lang == AppLang.ES) "Faltan partes: ${current.missingParts.joinToString(", ")}"
                                else "Missing parts: ${current.missingParts.joinToString(", ")}",
                                color = HydraColors.Error,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                            )
                        }
                    }
                    if (current.installerKind == "repack_inno" && lowRamDevice) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Warning, null, tint = HydraColors.Warning, modifier = Modifier.size(14.dp))
                            Text(
                                if (s.lang == AppLang.ES) "Consejo RAM (≤12 GB): marca 'Limit installer to 2 GB of RAM' en el asistente."
                                else "RAM tip (≤12 GB): keep 'Limit installer to 2 GB of RAM' checked in the wizard.",
                                color = HydraColors.Warning,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                            )
                        }
                    }
                    verifyResult?.let { vr ->
                        val ok = vr.passed
                        Text(
                            when {
                                !ok && vr.mismatchedFiles.isNotEmpty() ->
                                    if (s.lang == AppLang.ES) "Error MD5: ${vr.mismatchedFiles.joinToString(", ")}"
                                    else "MD5 mismatch: ${vr.mismatchedFiles.joinToString(", ")}"
                                !ok && vr.missingParts.isNotEmpty() ->
                                    if (s.lang == AppLang.ES) "Faltan archivos: ${vr.missingParts.joinToString(", ")}"
                                    else "Missing files: ${vr.missingParts.joinToString(", ")}"
                                vr.md5Available ->
                                    if (s.lang == AppLang.ES) "Integridad OK (${vr.checkedFiles}/${vr.totalFiles} archivos)"
                                    else "Integrity OK (${vr.checkedFiles}/${vr.totalFiles} files)"
                                else ->
                                    if (s.lang == AppLang.ES) "Partes .bin completas (sin archivo MD5)"
                                    else "All .bin parts present (no MD5 file)"
                            },
                            color = if (ok) HydraColors.TealBright else HydraColors.Error,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                        )
                    }
                    if (lowSpace) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Default.Warning, null, tint = HydraColors.Warning, modifier = Modifier.size(14.dp))
                            Text(
                                s.lowSpaceWarning(formatBytes(current.folderSizeBytes * 2L)),
                                color = HydraColors.Warning,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                            )
                        }
                    }
                    Text(
                        "${s.installTargetFolderPrefix} $installRoot",
                        color = HydraColors.Body,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (directInstallerSupported) s.repackTipDirect(installRoot) else s.repackTipDesktop(installRoot),
                        color = HydraColors.Subtle,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                    )
                }

                val setupPath = current.installerPath
                if (!setupPath.isNullOrBlank()) {
                    val isSilent = installMode == "silent"
                    MenuActionRow(
                        Icons.Default.Build,
                        if (s.lang == AppLang.ES) {
                            "Modo: " + if (isSilent) "Silencioso automático (cambiar a Guiado)" else "Guiado con mando (cambiar a Silencioso)"
                        } else {
                            "Mode: " + if (isSilent) "Unattended Silent (switch to Guided)" else "Guided w/ Controller (switch to Silent)"
                        },
                        if (isSilent) HydraColors.Warning else HydraColors.TealBright,
                    ) {
                        installMode = if (isSilent) "guided" else "silent"
                    }
                    MenuActionRow(
                        Icons.Default.SportsEsports,
                        if (directInstallerSupported) {
                            if (isSilent) {
                                if (s.lang == AppLang.ES) "Instalar en silencio (1 toque)" else "Install Silently (1-tap)"
                            } else {
                                s.runSetupOneTap
                            }
                        } else {
                            s.openDroidDeckForSetup
                        },
                        HydraColors.TealBright,
                        primaryFocus,
                    ) {
                        repo.launchOneTapInstaller(ctx, shop, objectId, title, setupPath, current.installerKind, installMode)
                    }
                }

                if (current.hasMd5 || current.binCount > 0) {
                    MenuActionRow(
                        Icons.Default.Search,
                        when {
                            verifying -> if (s.lang == AppLang.ES) "Verificando archivos .bin (MD5)..." else "Verifying .bin files (MD5)..."
                            s.lang == AppLang.ES -> "Verificar archivos .bin (MD5)"
                            else -> "Verify .bin files (MD5)"
                        },
                        HydraColors.Muted,
                    ) {
                        if (verifying) return@MenuActionRow
                        verifying = true
                        scope.launch {
                            try {
                                repo.verifyRepack(shop, objectId, verifyMd5 = current.hasMd5)
                                    .onSuccess { verifyResult = it }
                                    .onFailure { repo.showToast(it.message ?: "Verify failed") }
                            } finally {
                                verifying = false
                            }
                        }
                    }
                }

                windowsRunners.forEachIndexed { idx, runner ->
                    MenuActionRow(
                        Icons.Default.Build,
                        s.openInRunner(runner.label),
                        HydraColors.Muted,
                        focusRequester = if (setupPath.isNullOrBlank() && idx == 0) primaryFocus else null,
                    ) {
                        val target = setupPath ?: current.downloadFolder.orEmpty()
                        if (setupPath != null) scope.launch { repo.markInstallerLaunched(shop, objectId, setupPath) }
                        if (!StorageHelper.openInExternalRunner(ctx, runner.packageName, target)) {
                            repo.showToast("${runner.label}: error")
                        }
                    }
                }

                if (!current.downloadFolder.isNullOrBlank()) {
                    MenuActionRow(
                        Icons.Default.FolderOpen,
                        s.openFolderZArchiver,
                        HydraColors.Muted,
                        focusRequester = if (setupPath.isNullOrBlank() && windowsRunners.isEmpty()) primaryFocus else null,
                    ) {
                        if (!StorageHelper.openFolderInFileManager(ctx, current.downloadFolder)) {
                            repo.showToast(s.toastCopied(current.downloadFolder))
                        }
                    }
                }

                MenuActionRow(
                    Icons.Default.Search,
                    if (scanning) s.scanningInstalledGame else s.installedScanExe,
                    HydraColors.TealBright,
                ) {
                    if (scanning) return@MenuActionRow
                    scanning = true
                    scope.launch {
                        try {
                            repo.scanInstalledExecutables(shop, objectId).onSuccess { res ->
                                when {
                                    res.autoBound != null -> {
                                        info = info?.copy(executablePath = res.autoBound, finishedStep = "play")
                                        onExecutableBound(res.autoBound)
                                        repo.showToast(s.toastFoundAndBound(File(res.autoBound).name))
                                    }
                                    res.candidates.isNotEmpty() -> {
                                        pickerCandidates = res.candidates
                                        showExePicker = true
                                    }
                                    else -> {
                                        repo.showToast(s.toastNoInstalledExeYet)
                                        pickerCandidates = emptyList()
                                        showExePicker = true
                                    }
                                }
                            }
                        } finally {
                            scanning = false
                        }
                    }
                }

                MenuActionRow(Icons.AutoMirrored.Filled.InsertDriveFile, s.selectInstalledFolderExe, HydraColors.Muted) {
                    pickerCandidates = current.playableExes
                    showExePicker = true
                }

                if (canCleanup) {
                    MenuActionRow(Icons.Default.DeleteForever, s.cleanUpRepackFiles(formatBytes(current.folderSizeBytes)), HydraColors.Error) {
                        confirmCleanup = true
                    }
                }
            }
        }
    }
}
