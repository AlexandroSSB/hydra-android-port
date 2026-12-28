package com.hydralauncher.android.ui.screens

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydralauncher.android.core.DownloadSource
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.HydraStrings
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerStepperRow
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyListFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

internal fun preferredDownloaderOptions(s: HydraStrings): List<Pair<Int?, String>> = listOf(
    null to s.autoDebridFirst,
    6 to "TorBox",
    0 to "Real-Debrid",
    13 to "AllDebrid",
    12 to "Premiumize",
    1 to "Torrent (P2P)",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourcesScreen(
    repo: HydraRepository,
    focusRequestToken: Int,
    dismissOverlaySignal: Int,
    dismissEditSignal: Pair<Int, Int>,
    onOverlayActiveChange: (Boolean) -> Unit,
    onEditingTextChange: (Boolean) -> Unit,
    onOpenHydraLibrary: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = S
    val providerOptions = remember(s.lang) { preferredDownloaderOptions(s) }
    val sources by repo.sources.collectAsState()
    val installingSource by repo.installingSource.collectAsState()
    val prefs by repo.prefs.collectAsState()
    val listState = rememberLazyListState()
    val addBtnFocus = remember { FocusRequester() }
    val hydraLibraryFocus = remember { FocusRequester() }
    val providerFocus = remember { FocusRequester() }
    val browseBtnFocus = remember { FocusRequester() }
    val fileBrowserFocus = remember { FocusRequester() }
    val cardOffset = if (!installingSource.isNullOrBlank()) 2 else 1
    val cardCoordinator = rememberLazyListFocusCoordinator(listState, itemIndexOffset = cardOffset)

    val preferredDownloader = prefs["preferredDownloader"]?.jsonPrimitive?.intOrNull
    val disabledIds = remember(prefs) {
        (prefs["disabledDownloadSources"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.toSet()
            ?: emptySet()
    }
    val pinnedIds = remember(prefs) {
        (prefs["pinnedDownloadSources"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.toSet()
            ?: emptySet()
    }
    val orderedSources = remember(sources, pinnedIds) {
        sources.sortedWith(compareByDescending<DownloadSource> { it.id in pinnedIds }.thenBy { it.name.lowercase() })
    }
    val enabledCount = remember(sources, disabledIds) { sources.count { it.id !in disabledIds } }
    val totalDownloads = remember(sources, disabledIds) { sources.filter { it.id !in disabledIds }.sumOf { it.downloadCount } }

    var showAddDialog by remember { mutableStateOf(false) }
    var showLocalBrowser by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<DownloadSource?>(null) }
    var showRemoveAllConfirm by remember { mutableStateOf(false) }
    var draftUrl by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }

    val overlayOpen = showAddDialog || showLocalBrowser || removeTarget != null || showRemoveAllConfirm
    BindRightStickScroll(listState, enabled = !overlayOpen)

    LaunchedEffect(overlayOpen) { onOverlayActiveChange(overlayOpen) }

    LaunchedEffect(focusRequestToken) {
        if (!overlayOpen) {
            listState.scrollToItem(0)
        }
    }

    RequestInitialFocus(addBtnFocus, focusRequestToken, overlayOpen, enabled = !overlayOpen)
    RequestInitialFocus(browseBtnFocus, showAddDialog, showLocalBrowser, enabled = showAddDialog && !showLocalBrowser)

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            when {
                showRemoveAllConfirm -> showRemoveAllConfirm = false
                removeTarget != null -> removeTarget = null
                showLocalBrowser -> showLocalBrowser = false
                showAddDialog -> showAddDialog = false
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 600.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .focusProperties { canFocus = !overlayOpen },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    s.downloadSourcesTitle,
                    color = HydraColors.Muted,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sources.size > 1) {
                        SmallActionBtn(
                            Icons.Default.Delete,
                            if (s.lang == AppLang.ES) "Borrar todas" else "Delete All",
                            HydraColors.Error,
                            downFocus = providerFocus,
                        ) {
                            showRemoveAllConfirm = true
                        }
                    }
                    SmallActionBtn(
                        Icons.Default.Public,
                        "Hydra Library",
                        HydraColors.TealBright,
                        focusRequester = hydraLibraryFocus,
                        downFocus = providerFocus,
                    ) {
                        onOpenHydraLibrary()
                    }
                    SmallActionBtn(
                        Icons.Default.Sync,
                        if (isCompact) s.sync else "${s.syncAll} (X)",
                        downFocus = providerFocus,
                    ) {
                        scope.launch { repo.syncSources() }
                    }
                    Row(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(7.dp),
                                cornerRadius = 7.dp,
                                scaleOnFocus = 1.035f,
                                focusRequester = addBtnFocus,
                                downFocus = providerFocus,
                                onClick = { showAddDialog = true },
                            )
                            .background(HydraColors.Teal, RoundedCornerShape(7.dp))
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.Add, null, tint = Color(0xFF071A16), modifier = Modifier.size(14.dp))
                        Text(s.addSource.removePrefix("+ "), color = Color(0xFF071A16), fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val pendingUrl = installingSource
                if (!pendingUrl.isNullOrBlank()) {
                    item(key = "installing_source_banner") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(HydraColors.TealSoft)
                                .border(1.dp, HydraColors.Teal.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                color = HydraColors.TealBright,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (s.lang == AppLang.ES) "Instalando y sincronizando fuente..." else "Installing & syncing source...",
                                    color = HydraColors.TealBright,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    pendingUrl,
                                    color = HydraColors.Body,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                item(key = "quick_provider") {
                    val prefIdx = providerOptions.indexOfFirst { it.first == preferredDownloader }.coerceAtLeast(0)
                    ControllerStepperRow(
                        label = s.defaultDownloadProvider,
                        subtitle = s.sourcesStatsFmt(enabledCount, sources.size, totalDownloads),
                        valueText = providerOptions[prefIdx].second,
                        focusRequester = providerFocus,
                        upFocus = hydraLibraryFocus,
                        onUpDown = { delta ->
                            if (delta > 0 && orderedSources.isNotEmpty()) {
                                cardCoordinator.moveTo(0, orderedSources.size)
                            } else {
                                false
                            }
                        },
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

                if (orderedSources.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(HydraColors.Surface)
                                .border(1.dp, HydraColors.Border, RoundedCornerShape(12.dp))
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(s.noSourcesTitle, color = HydraColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                s.noSourcesDesc,
                                color = HydraColors.Subtle,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                } else {
                    itemsIndexed(orderedSources, key = { _, it -> it.id }) { idx, src: DownloadSource ->
                        val isDisabled = src.id in disabledIds
                        val isPinned = src.id in pinnedIds
                        val cardFocus = cardCoordinator.requesterFor(idx)
                        val moveVertical: (Int) -> Boolean = { delta ->
                            if (delta < 0) {
                                if (idx > 0) {
                                    cardCoordinator.moveTo(idx - 1, orderedSources.size)
                                } else {
                                    scope.launch {
                                        runCatching { listState.scrollToItem(0) }
                                        withFrameNanos { }
                                        runCatching { providerFocus.requestFocus() }
                                    }
                                    true
                                }
                            } else {
                                if (idx + 1 < orderedSources.size) {
                                    cardCoordinator.moveTo(idx + 1, orderedSources.size)
                                } else {
                                    true
                                }
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDisabled) HydraColors.DarkBackground else HydraColors.Surface)
                                .border(
                                    1.dp,
                                    if (isPinned && !isDisabled) HydraColors.Teal.copy(alpha = 0.5f) else HydraColors.Border,
                                    RoundedCornerShape(10.dp),
                                )
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val dotColor = when {
                                    isDisabled -> HydraColors.Subtle
                                    src.status == "MATCHED" -> HydraColors.TealBright
                                    src.status == "PENDING_MATCHING" || src.status == "MATCHING" -> HydraColors.Warning
                                    else -> HydraColors.Error
                                }
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            src.name,
                                            color = if (isDisabled) HydraColors.Subtle else HydraColors.Muted,
                                            fontSize = 14.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (isPinned) {
                                            Text(s.pinned.uppercase(), color = HydraColors.TealBright, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                        if (isDisabled) {
                                            Text(s.hidden.uppercase(), color = HydraColors.Warning, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Text(src.url, color = HydraColors.Subtle, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${s.downloadsCountFmt(src.downloadCount)}  •  ${s.localizeSourceStatus(src.status)}", color = HydraColors.Body, fontSize = 11.sp, lineHeight = 14.sp)
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SmallActionBtn(
                                    if (isPinned) Icons.Default.Star else Icons.Default.StarBorder,
                                    if (isPinned) s.pinned else s.pin,
                                    if (isPinned) HydraColors.TealBright else HydraColors.Muted,
                                    focusRequester = cardFocus,
                                    onUpDown = moveVertical,
                                ) {
                                    scope.launch {
                                        val next = if (isPinned) pinnedIds - src.id else pinnedIds + src.id
                                        repo.setPinnedSources(next.toList())
                                        repo.showToast("${if (isPinned) s.pin else s.pinned}: ${src.name}")
                                    }
                                }
                                SmallActionBtn(
                                    if (isDisabled) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    if (isDisabled) s.enable else s.hide,
                                    if (isDisabled) HydraColors.Warning else HydraColors.Muted,
                                    onUpDown = moveVertical,
                                ) {
                                    scope.launch {
                                        val next = if (isDisabled) disabledIds - src.id else disabledIds + src.id
                                        repo.setDisabledSources(next.toList())
                                        repo.showToast("${if (isDisabled) s.enable else s.hidden}: ${src.name}")
                                    }
                                }
                                SmallActionBtn(Icons.Default.Sync, s.sync, onUpDown = moveVertical) {
                                    scope.launch { repo.syncSource(src.id, src.name) }
                                }
                                SmallActionBtn(Icons.Default.Delete, s.remove, HydraColors.Error, onUpDown = moveVertical) {
                                    removeTarget = src
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRemoveAllConfirm) {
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
                        if (isEs) "¿Eliminar todas las fuentes?" else "Delete All Download Sources?",
                        color = HydraColors.Error,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (isEs) "Se eliminarán las ${sources.size} fuentes de descarga configuradas." else "Removes all ${sources.size} configured download sources.",
                        color = HydraColors.Body,
                        fontSize = 12.sp,
                    )
                    MenuActionRow(Icons.Default.Delete, s.confirm, HydraColors.Error) {
                        scope.launch {
                            repo.removeAllSources()
                            showRemoveAllConfirm = false
                            withFrameNanos { }
                            runCatching { addBtnFocus.requestFocus() }
                        }
                    }
                    MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted, focusRequester = cancelFocus) {
                        showRemoveAllConfirm = false
                    }
                }
            }
        }

        val rTarget = removeTarget
        if (rTarget != null) {
            val cancelFocus = remember { FocusRequester() }
            RequestInitialFocus(cancelFocus, rTarget.id)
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
                    Text(s.removeSourceTitle, color = HydraColors.Error, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                    Text(s.removeSourceBody(rTarget.name), color = HydraColors.Subtle, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    MenuActionRow(Icons.Default.Delete, s.confirm, HydraColors.Error) {
                        scope.launch {
                            repo.removeSource(rTarget.id)
                            removeTarget = null
                            withFrameNanos { }
                            runCatching { addBtnFocus.requestFocus() }
                        }
                    }
                    MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted, focusRequester = cancelFocus) {
                        removeTarget = null
                    }
                }
            }
        }

        if (showAddDialog && !showLocalBrowser) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD2060608))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isCompact) 0.94f else 0.76f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(HydraColors.DarkBackground)
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(s.addSourceModalTitle, color = HydraColors.Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    ControllerTextField(
                        value = draftUrl,
                        onValueChange = { draftUrl = it },
                        placeholder = s.sourceUrlPlaceholder,
                        dismissEditingSignal = dismissEditSignal,
                        modifier = Modifier.fillMaxWidth(),
                        onEditingChanged = onEditingTextChange,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    enabled = !submitting,
                                    focusRequester = browseBtnFocus,
                                    onClick = { showLocalBrowser = true },
                                )
                                .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.FolderOpen, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                            Text(if (s.lang == AppLang.ES) "Explorar .json local" else "Browse Local .json", color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 14.sp)
                        }
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    enabled = !submitting,
                                    onClick = {
                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clip = cm?.primaryClip
                                        val pasted = if (clip != null && clip.itemCount > 0) {
                                            clip.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty().trim()
                                        } else {
                                            ""
                                        }
                                        if (pasted.isNotEmpty()) {
                                            draftUrl = pasted
                                            repo.showToast(s.toastPasted, log = false)
                                        } else {
                                            repo.showToast(s.toastClipboardEmpty, log = false)
                                        }
                                    },
                                )
                                .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.ContentPaste, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                            Text(s.paste, color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 14.sp)
                        }
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    cornerRadius = 8.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    enabled = !submitting,
                                    onClick = { showAddDialog = false },
                                )
                                .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) { Text(s.cancelB, color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 14.sp) }
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    cornerRadius = 8.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    enabled = !submitting,
                                    onClick = {
                                        if (draftUrl.isBlank()) {
                                            repo.showToast(s.sourceUrlPlaceholder)
                                            return@hydraFocusable
                                        }
                                        submitting = true
                                        scope.launch {
                                            try {
                                                repo.addSource(draftUrl).onSuccess {
                                                    draftUrl = ""
                                                    showAddDialog = false
                                                }
                                            } finally {
                                                submitting = false
                                            }
                                        }
                                    },
                                )
                                .background(if (submitting) HydraColors.SurfaceElevated else HydraColors.Teal, RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                if (submitting) s.adding else s.addAndSync,
                                color = if (submitting) HydraColors.Subtle else Color(0xFF071A16),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                }
            }
        }

        if (showLocalBrowser) {
            var scanning by remember { mutableStateOf(true) }
            var foundJson by remember { mutableStateOf<List<File>>(emptyList()) }
            val hasAccess = remember { StorageHelper.hasStorageAccess(ctx) }
            val browserScroll = rememberLazyListState()
            BindRightStickScroll(browserScroll)

            LaunchedEffect(Unit) {
                scanning = true
                foundJson = withContext(Dispatchers.IO) {
                    val roots = buildList {
                        add(StorageHelper.downloadsPublicDir())
                        add(StorageHelper.externalStorageRoot())
                        ctx.getExternalFilesDirs(null).forEachIndexed { idx, dir ->
                            if (idx > 0 && dir != null && dir.absolutePath.contains("/Android/data")) {
                                val root = dir.absolutePath.substringBefore("/Android/data")
                                add(File(root, "Download"))
                                add(File(root))
                            }
                        }
                    }.filter { it.exists() && it.isDirectory }
                    val collected = linkedMapOf<String, File>()
                    roots.forEach { root ->
                        scanJsonDepth(root, 0, 2, collected)
                    }
                    collected.values.sortedBy { it.name.lowercase() }
                }
                scanning = false
            }

            RequestInitialFocus(fileBrowserFocus, scanning, foundJson.isEmpty(), enabled = !scanning)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD8060608))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isCompact) 0.94f else 0.74f)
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
                        Text(if (s.lang == AppLang.ES) "Elegir fuente local (.json)" else "Pick Local Source (.json)", color = HydraColors.Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    cornerRadius = 7.dp,
                                    shape = RoundedCornerShape(7.dp),
                                    focusRequester = if (!scanning && foundJson.isEmpty()) fileBrowserFocus else null,
                                    onClick = { showLocalBrowser = false },
                                )
                                .background(HydraColors.Surface, RoundedCornerShape(7.dp))
                                .padding(6.dp),
                        ) {
                            Icon(Icons.Default.Close, null, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (!hasAccess) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(HydraColors.TealSoft)
                                .border(1.dp, HydraColors.Teal.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (s.lang == AppLang.ES) "Se necesita permiso de todos los archivos para explorar carpetas." else "All Files permission needed to browse folders.",
                                color = HydraColors.Body,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            SmallActionBtn(Icons.Default.FolderOpen, s.allow, HydraColors.TealBright) {
                                StorageHelper.openAllFilesAccessSettings(ctx)
                            }
                        }
                    }

                    when {
                        scanning -> {
                            Row(
                                modifier = Modifier.padding(vertical = 24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(if (s.lang == AppLang.ES) "Buscando archivos .json..." else "Scanning storage for .json files...", color = HydraColors.Subtle, fontSize = 12.sp)
                            }
                        }
                        foundJson.isEmpty() -> {
                            Text(
                                if (s.lang == AppLang.ES) "No se encontraron archivos .json en /sdcard/Download, /sdcard ni en la tarjeta SD." else "No .json files found in /sdcard/Download, /sdcard, or SD card.",
                                color = HydraColors.Subtle,
                                fontSize = 12.sp,
                            )
                        }
                        else -> {
                            LazyColumn(
                                state = browserScroll,
                                modifier = Modifier.height(220.dp),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(foundJson, key = { it.absolutePath }) { file ->
                                    val isFirst = file.absolutePath == foundJson.first().absolutePath
                                    var focused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .hydraFocusable(
                                                shape = RoundedCornerShape(8.dp),
                                                cornerRadius = 8.dp,
                                                enabled = !submitting,
                                                scaleOnFocus = 1.015f,
                                                focusRequester = if (isFirst) fileBrowserFocus else null,
                                                onFocusStateChanged = { focused = it },
                                                onClick = {
                                                    submitting = true
                                                    scope.launch {
                                                        try {
                                                            repo.addSource(file.absolutePath).onSuccess {
                                                                draftUrl = ""
                                                                showLocalBrowser = false
                                                                showAddDialog = false
                                                            }
                                                        } finally {
                                                            submitting = false
                                                        }
                                                    }
                                                },
                                            )
                                            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Default.Description, null, tint = HydraColors.TealBright, modifier = Modifier.size(18.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(file.name, color = HydraColors.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
                                            Text(file.absolutePath, color = HydraColors.Subtle, fontSize = 10.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(formatBytes(file.length()), color = HydraColors.Body, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun scanJsonDepth(dir: File, depth: Int, maxDepth: Int, out: MutableMap<String, File>) {
    if (depth > maxDepth || out.size >= 80) return
    val children = runCatching { dir.listFiles() }.getOrNull() ?: return
    for (entry in children) {
        if (entry.name.startsWith(".") || entry.name.equals("Android", ignoreCase = true)) continue
        if (entry.isFile && entry.name.lowercase().endsWith(".json")) {
            out[entry.absolutePath] = entry
        } else if (entry.isDirectory && depth < maxDepth) {
            scanJsonDepth(entry, depth + 1, maxDepth, out)
        }
    }
}
