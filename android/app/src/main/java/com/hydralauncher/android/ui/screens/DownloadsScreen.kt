package com.hydralauncher.android.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.DownloadRecord
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.core.formatEta
import com.hydralauncher.android.core.formatSpeed
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadsScreen(
    repo: HydraRepository,
    focusRequestToken: Int,
    primaryActionSignal: Int,
    menuSignal: Int = 0,
    dismissOverlaySignal: Int,
    onOverlayActiveChange: (Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = S
    val state by repo.downloads.collectAsState()
    val speedHistory by repo.speedHistory.collectAsState()
    val prefs by repo.prefs.collectAsState()
    val archivePrompt by repo.archiveDeletionPrompt.collectAsState()
    val listState = rememberLazyListState()
    val primaryFocus = remember { FocusRequester() }
    val emptyFallbackFocus = remember { FocusRequester() }
    var removeTarget by remember { mutableStateOf<DownloadRecord?>(null) }
    var cancelTarget by remember { mutableStateOf<DownloadRecord?>(null) }
    var optionsTarget by remember { mutableStateOf<DownloadRecord?>(null) }
    var installerTarget by remember { mutableStateOf<DownloadRecord?>(null) }
    var exePickerTarget by remember { mutableStateOf<DownloadRecord?>(null) }
    var showClearCompletedConfirm by remember { mutableStateOf(false) }
    var hoveredCompleted by remember { mutableStateOf<DownloadRecord?>(null) }
    var lastAction by remember { mutableIntStateOf(primaryActionSignal) }
    var lastMenu by remember { mutableIntStateOf(menuSignal) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }
    val busyKeys = remember { mutableStateMapOf<String, Boolean>() }

    val quickSpeeds = remember(s.lang) {
        listOf(
            0L to s.unlimited,
            10L * 1024 * 1024 to "10 MB/s",
            25L * 1024 * 1024 to "25 MB/s",
            50L * 1024 * 1024 to "50 MB/s",
        )
    }
    val currentSpeedLimit = prefs["maxDownloadSpeedBytesPerSecond"]?.jsonPrimitive?.longOrNull ?: 0L

    fun runOnce(key: String, block: suspend () -> Unit) {
        if (busyKeys[key] == true) return
        busyKeys[key] = true
        scope.launch {
            try {
                block()
            } finally {
                busyKeys.remove(key)
            }
        }
    }

    LaunchedEffect(state.active, state.queue, state.paused, state.completed) {
        val allKeys = buildSet {
            state.active?.let { add(it.key) }
            state.queue.forEach { add(it.key) }
            state.paused.forEach { add(it.key) }
            state.completed.forEach { add(it.key) }
        }
        if (removeTarget != null && removeTarget!!.key !in allKeys) removeTarget = null
        if (cancelTarget != null && cancelTarget!!.key !in allKeys) cancelTarget = null
        if (optionsTarget != null && optionsTarget!!.key !in allKeys) optionsTarget = null
        if (installerTarget != null && installerTarget!!.key !in allKeys) installerTarget = null
        if (exePickerTarget != null && exePickerTarget!!.key !in allKeys) exePickerTarget = null
    }

    val overlayOpen = removeTarget != null || cancelTarget != null || optionsTarget != null || installerTarget != null || exePickerTarget != null || showClearCompletedConfirm || archivePrompt.isNotEmpty()
    LaunchedEffect(overlayOpen) { onOverlayActiveChange(overlayOpen) }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            when {
                exePickerTarget != null || installerTarget != null -> Unit
                archivePrompt.isNotEmpty() -> repo.dismissArchiveDeletionPrompt()
                showClearCompletedConfirm -> showClearCompletedConfirm = false
                optionsTarget != null -> optionsTarget = null
                cancelTarget != null -> cancelTarget = null
                removeTarget != null -> removeTarget = null
            }
        }
    }

    BindRightStickScroll(listState, enabled = !overlayOpen)

    val primarySection = when {
        state.active != null -> "active"
        state.queue.isNotEmpty() -> "queue"
        state.paused.isNotEmpty() -> "paused"
        state.seeding.isNotEmpty() -> "seeding"
        state.completed.isNotEmpty() -> "completed"
        else -> "empty"
    }
    val hasFocusTarget = primarySection != "empty"

    LaunchedEffect(focusRequestToken) {
        if (!overlayOpen) {
            listState.scrollToItem(0)
        }
    }
    RequestInitialFocus(
        if (hasFocusTarget) primaryFocus else emptyFallbackFocus,
        primarySection,
        focusRequestToken,
        overlayOpen,
        enabled = !overlayOpen,
    )

    LaunchedEffect(primaryActionSignal) {
        if (primaryActionSignal > lastAction) {
            lastAction = primaryActionSignal
            if (!overlayOpen) {
                val active = state.active
                if (active != null) {
                    runOnce(active.key) { repo.pauseDownload(active.shop, active.objectId) }
                } else {
                    state.paused.firstOrNull()?.let { p ->
                        runOnce(p.key) { repo.resumeDownload(p.shop, p.objectId) }
                    }
                }
            }
        }
    }

    LaunchedEffect(menuSignal) {
        if (menuSignal > lastMenu) {
            lastMenu = menuSignal
            if (!overlayOpen) {
                val target = hoveredCompleted ?: state.completed.firstOrNull()
                if (target != null) {
                    optionsTarget = target
                } else if (!StorageHelper.launchDroidDeck(ctx)) {
                    repo.showToast(s.toastDroidDeckNotInstalled)
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 600.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .focusProperties { canFocus = !overlayOpen },
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(s.downloadsTitle, color = HydraColors.Muted, fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
                        val disk = state.diskSpace
                        if (disk != null) {
                            Text(
                                "${formatBytes(disk.freeBytes)} ${s.free}  •  ${state.downloadsPath}",
                                color = HydraColors.Subtle,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val isEs = s.lang == AppLang.ES
                        val speedIdx = quickSpeeds.indexOfFirst { it.first == currentSpeedLimit }
                        val speedLabel = if (speedIdx >= 0) quickSpeeds[speedIdx].second else formatBytes(currentSpeedLimit) + "/s"
                        SmallActionBtn(Icons.Default.Speed, if (isCompact) speedLabel else "${s.limitPrefix} $speedLabel") {
                            val next = quickSpeeds[(speedIdx + 1) % quickSpeeds.size]
                            scope.launch {
                                repo.setSpeedLimit(if (next.first == 0L) null else next.first)
                                repo.showToast(s.toastSpeedLimitSet(next.second))
                            }
                        }
                        if (state.active != null) {
                            SmallActionBtn(Icons.Default.Pause, if (isEs) "Pausar todo (X)" else "Pause All (X)", enabled = busyKeys["batch"] != true) {
                                runOnce("batch") { repo.pauseAllDownloads() }
                            }
                        } else if (state.paused.isNotEmpty()) {
                            SmallActionBtn(Icons.Default.PlayArrow, if (isEs) "Reanudar todo (X)" else "Resume All (X)", HydraColors.TealBright, enabled = busyKeys["batch"] != true) {
                                runOnce("batch") { repo.resumeAllDownloads() }
                            }
                        }
                        if (state.completed.isNotEmpty()) {
                            SmallActionBtn(Icons.Default.Delete, if (isEs) "Limpiar completadas" else "Clear Completed", HydraColors.Subtle) {
                                showClearCompletedConfirm = true
                            }
                        }
                        SmallActionBtn(
                            icon = Icons.Default.SportsEsports,
                            label = "DroidDeck",
                            tint = HydraColors.TealBright,
                            focusRequester = if (!hasFocusTarget) emptyFallbackFocus else null,
                        ) {
                            if (!StorageHelper.launchDroidDeck(ctx)) repo.showToast(s.toastDroidDeckNotInstalled)
                        }
                    }
                }
            }

            val active = state.active
            if (active != null) {
                val live = state.liveProgress?.takeIf { it.gameId.isEmpty() || it.gameId == active.key }
                item(key = "active:${active.key}") {
                    val pct = ((live?.progress ?: active.progress).coerceIn(0.0, 1.0)).toFloat()
                    val speed = live?.downloadSpeed ?: 0.0
                    val eta = live?.timeRemainingMs ?: -1.0
                    val bytes = live?.bytesDownloaded ?: active.bytesDownloaded
                    val total = live?.fileSize ?: active.fileSize
                    val busy = busyKeys[active.key] == true
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(HydraColors.Surface)
                            .border(1.dp, HydraColors.Teal.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(
                                model = active.bestCardImage,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 88.dp, height = 50.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(HydraColors.DarkBackground),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(s.activeDownloading.uppercase(), color = HydraColors.TealBright, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    if (active.downloaderName.isNotBlank()) {
                                        MiniBadge(active.downloaderName, HydraColors.TealSoft, HydraColors.TealBright)
                                    }
                                    if (active.sourceName.isNotBlank()) {
                                        MiniBadge(active.sourceName, HydraColors.SurfaceElevated, HydraColors.Body)
                                    }
                                }
                                Text(active.title, color = HydraColors.Muted, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = when {
                                    active.extracting -> "${s.extractingStatus} ${(active.extractionProgress * 100).toInt()}%"
                                    live?.isDownloadingMetadata == true -> s.metadataStatus
                                    live?.isCheckingFiles == true -> s.checkingFilesStatus
                                    live?.isReconnecting == true -> s.reconnectingStatus
                                    else -> "${(pct * 100).toInt()}%  •  ${formatBytes(bytes)} / ${formatBytes(total)}  •  ${formatSpeed(speed)}  •  ETA ${formatEta(eta)}"
                                }
                                Text(sub, color = HydraColors.Body, fontSize = 11.sp, lineHeight = 14.sp)
                                if ((live?.numPeers ?: 0L) > 0L || (live?.numSeeds ?: 0L) > 0L) {
                                    Text(s.peersSeedsFmt(live?.numPeers ?: 0L, live?.numSeeds ?: 0L), color = HydraColors.Subtle, fontSize = 10.sp, lineHeight = 13.sp)
                                }
                            }
                        }

                        if (speedHistory.size >= 2 && !active.extracting) {
                            SpeedSparkline(samples = speedHistory, modifier = Modifier.fillMaxWidth().height(42.dp))
                        }

                        LinearProgressIndicator(
                            progress = { if (active.extracting) active.extractionProgress.toFloat().coerceIn(0f, 1f) else pct },
                            color = HydraColors.Teal,
                            trackColor = HydraColors.DarkBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SmallActionBtn(
                                icon = Icons.Default.Pause,
                                label = s.pause,
                                enabled = !busy,
                                focusRequester = if (primarySection == "active") primaryFocus else null,
                                onClick = { runOnce(active.key) { repo.pauseDownload(active.shop, active.objectId) } },
                            )
                            SmallActionBtn(
                                icon = Icons.Default.Cancel,
                                label = s.cancel,
                                tint = HydraColors.Error,
                                enabled = !busy,
                                onClick = { cancelTarget = active },
                            )
                        }
                    }
                }
            }

            if (state.queue.isNotEmpty()) {
                item(key = "hdr_queue") { SectionLabel(s.queueTitle(state.queue.size)) }
                itemsIndexed(state.queue, key = { _, it -> "q:${it.key}" }) { idx, dl ->
                    val busy = busyKeys[dl.key] == true
                    val req = if (primarySection == "queue" && idx == 0) primaryFocus else null
                    DownloadListRow(
                        dl = dl,
                        actions = {
                            SmallActionBtn(Icons.Default.PlayArrow, s.resume, enabled = !busy, focusRequester = req) {
                                runOnce(dl.key) { repo.resumeDownload(dl.shop, dl.objectId) }
                            }
                            if (idx > 0) {
                                SmallActionBtn(Icons.Default.ArrowUpward, s.moveUp, enabled = !busy) {
                                    runOnce("move:${dl.key}") { repo.moveQueueItem(dl.shop, dl.objectId, up = true) }
                                }
                            }
                            if (idx < state.queue.lastIndex) {
                                SmallActionBtn(Icons.Default.ArrowDownward, s.moveDown, enabled = !busy) {
                                    runOnce("move:${dl.key}") { repo.moveQueueItem(dl.shop, dl.objectId, up = false) }
                                }
                            }
                            SmallActionBtn(Icons.Default.Cancel, s.cancel, HydraColors.Error, enabled = !busy) {
                                cancelTarget = dl
                            }
                        },
                    )
                }
            }

            if (state.paused.isNotEmpty()) {
                item(key = "hdr_paused") { SectionLabel(s.pausedTitle(state.paused.size)) }
                itemsIndexed(state.paused, key = { _, it -> "p:${it.key}" }) { idx, dl ->
                    val busy = busyKeys[dl.key] == true
                    val req = if (primarySection == "paused" && idx == 0) primaryFocus else null
                    DownloadListRow(
                        dl = dl,
                        actions = {
                            SmallActionBtn(Icons.Default.PlayArrow, s.resume, enabled = !busy, focusRequester = req) {
                                runOnce(dl.key) { repo.resumeDownload(dl.shop, dl.objectId) }
                            }
                            SmallActionBtn(Icons.Default.Cancel, s.cancel, HydraColors.Error, enabled = !busy) {
                                cancelTarget = dl
                            }
                        },
                    )
                }
            }

            if (state.seeding.isNotEmpty()) {
                item(key = "hdr_seeding") { SectionLabel(s.seedingTitle(state.seeding.size)) }
                itemsIndexed(state.seeding, key = { _, seed -> "s:${seed.gameId}" }) { idx, seed ->
                    val parts = seed.gameId.split(":", limit = 2)
                    val shop = parts.getOrElse(0) { "steam" }
                    val oid = parts.getOrElse(1) { "" }
                    val req = if (primarySection == "seeding" && idx == 0) primaryFocus else null
                    val busy = busyKeys["seed:${seed.gameId}"] == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(HydraColors.Surface)
                            .border(1.dp, HydraColors.Teal.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(seed.folderName.ifEmpty { seed.gameId }, color = HydraColors.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "↑ ${formatSpeed(seed.uploadSpeed)}  •  ${s.peersSeedsFmt(seed.numPeers, seed.numSeeds)}  •  ${formatBytes(seed.fileSize)}",
                                color = HydraColors.TealBright,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            )
                        }
                        if (oid.isNotEmpty()) {
                            SmallActionBtn(Icons.Default.Pause, s.stopSeeding, enabled = !busy, focusRequester = req) {
                                runOnce("seed:${seed.gameId}") { repo.pauseSeed(shop, oid) }
                            }
                        }
                    }
                }
            }

            if (state.completed.isNotEmpty()) {
                item(key = "hdr_completed") { SectionLabel(s.completedTitle(state.completed.size)) }
                itemsIndexed(state.completed, key = { _, it -> "c:${it.key}" }) { idx, dl ->
                    val busy = busyKeys[dl.key] == true
                    val req = if (primarySection == "completed" && idx == 0) primaryFocus else null
                    val step = dl.finishedStep ?: if (!dl.executablePath.isNullOrBlank()) "play" else "select_executable"
                    DownloadListRow(
                        dl = dl,
                        actions = {
                            when (step) {
                                "play" -> SmallActionBtn(
                                    Icons.Default.PlayArrow,
                                    s.dt("game_details.play", "Play", "Jugar"),
                                    HydraColors.TealBright,
                                    focusRequester = req,
                                    onFocused = { hoveredCompleted = dl },
                                ) {
                                    repo.recordGameLaunch(dl.shop, dl.objectId)
                                    if (!StorageHelper.launchGameInDroidDeck(
                                            ctx, dl.executablePath, dl.objectId,
                                            shop = dl.shop, objectId = dl.objectId, title = dl.title,
                                        )) {
                                        repo.showToast(s.toastDroidDeckNotInstalled)
                                    }
                                }
                                "install" -> {
                                    val directReady = remember { StorageHelper.supportsDroidDeckDirectInstaller(ctx) }
                                    SmallActionBtn(
                                        Icons.Default.Build,
                                        s.installSetupBtn,
                                        HydraColors.Warning,
                                        focusRequester = req,
                                        onFocused = { hoveredCompleted = dl },
                                    ) {
                                        val setupExe = dl.installerPath
                                        if (directReady && !setupExe.isNullOrBlank()) {
                                            repo.launchOneTapInstaller(ctx, dl.shop, dl.objectId, dl.title, setupExe)
                                        } else {
                                            installerTarget = dl
                                        }
                                    }
                                }
                                "extract" -> SmallActionBtn(
                                    Icons.Default.Unarchive,
                                    if (dl.extracting) "${s.extractingStatus} ${(dl.extractionProgress * 100).toInt()}%" else s.extractBtn,
                                    HydraColors.TealBright,
                                    enabled = !dl.extracting && !busy,
                                    focusRequester = req,
                                    onFocused = { hoveredCompleted = dl },
                                ) {
                                    runOnce(dl.key) { repo.extractDownload(dl.shop, dl.objectId) }
                                }
                                "extract_rar" -> SmallActionBtn(
                                    Icons.Default.FolderOpen,
                                    s.openZArchiverBtn,
                                    HydraColors.Warning,
                                    focusRequester = req,
                                    onFocused = { hoveredCompleted = dl },
                                ) {
                                    if (!StorageHelper.openFolderInFileManager(ctx, dl.fullPath)) {
                                        repo.showToast(s.toastCopied(dl.fullPath))
                                    }
                                }
                                else -> SmallActionBtn(
                                    Icons.AutoMirrored.Filled.InsertDriveFile,
                                    s.selectExeBtn,
                                    HydraColors.TealBright,
                                    focusRequester = req,
                                    onFocused = { hoveredCompleted = dl },
                                ) {
                                    exePickerTarget = dl
                                }
                            }
                            SmallActionBtn(
                                Icons.Default.MoreHoriz,
                                s.options,
                                onFocused = { hoveredCompleted = dl },
                            ) {
                                optionsTarget = dl
                            }
                            SmallActionBtn(
                                Icons.Default.Delete,
                                s.remove,
                                HydraColors.Subtle,
                                enabled = !busy,
                                onFocused = { hoveredCompleted = dl },
                            ) {
                                removeTarget = dl
                            }
                        },
                    )
                }
            }

            if (!hasFocusTarget) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 56.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(s.noDownloadsTitle, color = HydraColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(s.noDownloadsDesc, color = HydraColors.Subtle, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Completed item options overlay
        val oTarget = optionsTarget
        if (oTarget != null) {
            val firstOptFocus = remember { FocusRequester() }
            val optScroll = rememberScrollState()
            RequestInitialFocus(firstOptFocus, oTarget.key)
            BindRightStickScroll(optScroll)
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
                        .verticalScroll(optScroll)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(oTarget.title, color = HydraColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    MenuActionRow(Icons.Default.SportsEsports, s.launchInDroidDeck, HydraColors.TealBright, firstOptFocus) {
                        optionsTarget = null
                        if (!StorageHelper.launchGameInDroidDeck(
                                ctx, oTarget.executablePath, oTarget.objectId,
                                shop = oTarget.shop, objectId = oTarget.objectId, title = oTarget.title,
                            )) {
                            repo.showToast(s.toastDroidDeckNotInstalled)
                        }
                    }
                    if (oTarget.finishedStep == "install" || !oTarget.installerPath.isNullOrBlank()) {
                        MenuActionRow(Icons.Default.Build, s.installRepackSetup, HydraColors.Warning) {
                            optionsTarget = null
                            installerTarget = oTarget
                        }
                    }
                    MenuActionRow(Icons.AutoMirrored.Filled.InsertDriveFile, s.selectExecutableExe, HydraColors.Muted) {
                        optionsTarget = null
                        exePickerTarget = oTarget
                    }
                    MenuActionRow(Icons.Default.FolderOpen, s.openFolderZArchiver, HydraColors.Muted) {
                        optionsTarget = null
                        if (!StorageHelper.openFolderInFileManager(ctx, oTarget.fullPath)) {
                            repo.showToast(s.toastCopied(oTarget.fullPath))
                        }
                    }
                    MenuActionRow(Icons.Default.Unarchive, s.extractArchive, HydraColors.Muted) {
                        optionsTarget = null
                        runOnce(oTarget.key) { repo.extractDownload(oTarget.shop, oTarget.objectId) }
                    }
                    val alreadySeeding = state.seeding.any { it.gameId == oTarget.key }
                    if (oTarget.downloaderId == 1 && !alreadySeeding) {
                        val isEs = s.lang == AppLang.ES
                        MenuActionRow(Icons.Default.PlayArrow, if (isEs) "Compartir torrent (Seeding)" else "Resume Seeding", HydraColors.TealBright) {
                            optionsTarget = null
                            runOnce("seed:${oTarget.key}") { repo.resumeSeed(oTarget.shop, oTarget.objectId) }
                        }
                    }
                    MenuActionRow(Icons.Default.Delete, "${s.remove}...", HydraColors.Error) {
                        optionsTarget = null
                        removeTarget = oTarget
                    }
                    MenuActionRow(Icons.Default.Close, "${s.close} (B)", HydraColors.Subtle) {
                        optionsTarget = null
                    }
                }
            }
        }

        val iTarget = installerTarget
        if (iTarget != null) {
            RepackInstallerOverlay(
                repo = repo,
                shop = iTarget.shop,
                objectId = iTarget.objectId,
                title = iTarget.title,
                isCompact = isCompact,
                dismissOverlaySignal = dismissOverlaySignal,
                onExecutableBound = { scope.launch { repo.refreshDownloads() } },
                onDismiss = { installerTarget = null },
            )
        }

        val eTarget = exePickerTarget
        if (eTarget != null) {
            ExecutablePickerOverlay(
                repo = repo,
                shop = eTarget.shop,
                objectId = eTarget.objectId,
                title = eTarget.title,
                initialFolder = eTarget.fullPath,
                currentExecutable = eTarget.executablePath,
                isCompact = isCompact,
                dismissOverlaySignal = dismissOverlaySignal,
                onBound = { exePickerTarget = null },
                onDismiss = { exePickerTarget = null },
            )
        }

        val cTarget = cancelTarget
        if (cTarget != null) {
            val keepFocus = remember { FocusRequester() }
            RequestInitialFocus(keepFocus, cTarget.key)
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
                    Text(s.cancelDownloadTitle, color = HydraColors.Error, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                    Text(s.cancelDownloadBody(cTarget.title), color = HydraColors.Body, fontSize = 12.sp, lineHeight = 16.sp)
                    MenuActionRow(Icons.Default.Cancel, s.confirmCancelDownload, HydraColors.Error) {
                        runOnce(cTarget.key) {
                            repo.cancelDownload(cTarget.shop, cTarget.objectId)
                            cancelTarget = null
                        }
                    }
                    MenuActionRow(Icons.Default.Close, "${s.keepDownloading} (B)", HydraColors.Muted, focusRequester = keepFocus) {
                        cancelTarget = null
                    }
                }
            }
        }

        val target = removeTarget
        if (target != null) {
            val cancelFocus = remember { FocusRequester() }
            RequestInitialFocus(cancelFocus, target.key)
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
                    Text(s.removeDownloadTitle, color = HydraColors.Muted, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                    Text(s.removeDownloadBody(target.title), color = HydraColors.Subtle, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    MenuActionRow(Icons.Default.Delete, s.removeKeepFiles, HydraColors.Warning) {
                        runOnce(target.key) {
                            repo.removeDownload(target.shop, target.objectId)
                            removeTarget = null
                        }
                    }
                    MenuActionRow(Icons.Default.DeleteForever, s.removeDeleteFiles, HydraColors.Error) {
                        runOnce(target.key) {
                            repo.removeFromLibrary(target.shop, target.objectId, true)
                            removeTarget = null
                        }
                    }
                    MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted, focusRequester = cancelFocus) {
                        removeTarget = null
                    }
                }
            }
        }

        if (showClearCompletedConfirm) {
            val isEs = s.lang == AppLang.ES
            val cancelFocus = remember { FocusRequester() }
            RequestInitialFocus(cancelFocus, Unit)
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
                    Text(
                        if (isEs) "¿Limpiar descargas completadas?" else "Clear Completed Downloads?",
                        color = HydraColors.Warning,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (isEs) "Quita los registros completados de esta lista. Tus archivos y juegos en disco se conservan." else "Clears completed records from this list. Your downloaded game files on disk are kept.",
                        color = HydraColors.Body,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                    MenuActionRow(Icons.Default.Delete, if (isEs) "Confirmar limpieza" else "Confirm Clear", HydraColors.Warning) {
                        showClearCompletedConfirm = false
                        runOnce("clear_completed") { repo.clearCompletedDownloads() }
                    }
                    MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted, focusRequester = cancelFocus) {
                        showClearCompletedConfirm = false
                    }
                }
            }
        }

        if (archivePrompt.isNotEmpty()) {
            val isEs = s.lang == AppLang.ES
            val keepFocus = remember { FocusRequester() }
            RequestInitialFocus(keepFocus, archivePrompt.size)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD2060608))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isCompact) 0.92f else 0.60f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(HydraColors.DarkBackground)
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        if (isEs) "¿Borrar archivos comprimidos extraídos?" else "Delete Extracted Archive Files?",
                        color = HydraColors.TealBright,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        archivePrompt.take(4).joinToString("\n") { java.io.File(it).name } +
                            if (archivePrompt.size > 4) "\n+${archivePrompt.size - 4}..." else "",
                        color = HydraColors.Body,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                    MenuActionRow(Icons.Default.DeleteForever, if (isEs) "Borrar archivos comprimidos" else "Delete Archives", HydraColors.Warning) {
                        val targets = archivePrompt
                        scope.launch { repo.deleteArchivePaths(targets) }
                    }
                    MenuActionRow(Icons.Default.Close, if (isEs) "Conservar archivos (B)" else "Keep Files (B)", HydraColors.Muted, focusRequester = keepFocus) {
                        repo.dismissArchiveDeletionPrompt()
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedSparkline(samples: List<Double>, modifier: Modifier = Modifier) {
    val maxVal = (samples.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (S.lang == AppLang.ES) "VELOCIDAD" else "SPEED GRAPH", color = HydraColors.Subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text(
                if (S.lang == AppLang.ES) "Máx. ${formatSpeed(maxVal)}" else "Peak ${formatSpeed(maxVal)}",
                color = HydraColors.TealBright,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(4.dp))
                .background(HydraColors.DarkBackground),
        ) {
            val w = size.width
            val h = size.height
            if (samples.size < 2 || w <= 0f || h <= 0f) return@Canvas
            val step = w / (samples.size - 1).coerceAtLeast(1)
            val strokePath = Path()
            val fillPath = Path()
            samples.forEachIndexed { idx, v ->
                val x = idx * step
                val y = h - ((v / maxVal).toFloat().coerceIn(0f, 1f) * (h - 4f)) - 2f
                if (idx == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, h)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(HydraColors.Teal.copy(alpha = 0.35f), Color.Transparent)),
            )
            drawPath(
                path = strokePath,
                color = HydraColors.TealBright,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val lastY = h - ((samples.last() / maxVal).toFloat().coerceIn(0f, 1f) * (h - 4f)) - 2f
            drawCircle(color = HydraColors.TealBright, radius = 3.dp.toPx(), center = Offset(w, lastY))
        }
    }
}

@Composable
internal fun MiniBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text, color = fg, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = HydraColors.Subtle, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadListRow(dl: DownloadRecord, actions: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(HydraColors.Surface)
            .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AsyncImage(
                model = dl.bestCardImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 72.dp, height = 40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(HydraColors.DarkBackground),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(dl.title, color = HydraColors.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (dl.downloaderName.isNotBlank()) {
                        MiniBadge(dl.downloaderName, HydraColors.TealSoft, HydraColors.TealBright)
                    }
                    if (dl.finishedStep == "install") {
                        MiniBadge(S.badgeSetup, Color(0x33FFC107), HydraColors.Warning)
                    }
                }
                Text(
                    if (dl.extracting) {
                        "${S.extractingStatus} ${(dl.extractionProgress * 100).toInt()}%"
                    } else {
                        "${(dl.progress * 100).toInt()}%  •  ${formatBytes(dl.bytesDownloaded)} / ${formatBytes(dl.fileSize)}  •  ${dl.fullPath}"
                    },
                    color = HydraColors.Subtle,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            actions()
        }
    }
}

@Composable
fun SmallActionBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = HydraColors.Muted,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    leftFocus: FocusRequester? = null,
    rightFocus: FocusRequester? = null,
    onUpDown: ((Int) -> Boolean)? = null,
    onLeftRight: ((Int) -> Boolean)? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val effTint = if (enabled) tint else HydraColors.Subtle
    Row(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(7.dp),
                cornerRadius = 7.dp,
                enabled = enabled,
                scaleOnFocus = 1.035f,
                focusRequester = focusRequester,
                upFocus = upFocus,
                downFocus = downFocus,
                leftFocus = leftFocus,
                rightFocus = rightFocus,
                onUpDown = onUpDown,
                onLeftRight = onLeftRight,
                onFocused = onFocused,
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(if (focused && enabled) HydraColors.SurfaceFocused else HydraColors.SurfaceElevated, RoundedCornerShape(7.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, tint = effTint, modifier = Modifier.size(14.dp))
        Text(label, color = effTint, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}
