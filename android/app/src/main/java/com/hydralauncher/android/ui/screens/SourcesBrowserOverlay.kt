package com.hydralauncher.android.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydralauncher.android.core.HydraEndpoints
import com.hydralauncher.android.core.HydraLibrarySource
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerHint
import com.hydralauncher.android.ui.input.ControllerHintBar
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyListFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.launch

/**
 * Native, 100% controller-navigable Hydra Library catalog (backed by HydraEndpoints.HYDRA_LIBRARY_API_URL).
 * Replaces the WebView so scrolling, D-pad/stick navigation, filtering, and 1-tap source installation
 * are smooth, instant, and completely ad-free on handhelds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourcesBrowserOverlay(
    repo: HydraRepository,
    initialUrl: String = HydraEndpoints.HYDRA_LIBRARY_WEB_URL,
    focusRequestToken: Int = 0,
    triggerStepSignal: Pair<Int, Int> = Pair(0, 0),
    dismissEditSignal: Pair<Int, Int> = Pair(0, 0),
    onEditingTextChange: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = S
    val isEs = s.lang == AppLang.ES

    val installedSources by repo.sources.collectAsState()
    val catalog by repo.hydraLibrarySources.collectAsState()
    var loading by remember { mutableStateOf(catalog.isEmpty()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var lastTrigger by remember { mutableIntStateOf(triggerStepSignal.first) }

    val installingUrls = remember { mutableStateMapOf<String, Boolean>() }
    val errorByUrl = remember { mutableStateMapOf<String, String>() }
    var hoveredSourceTitle by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val cardCoordinator = rememberLazyListFocusCoordinator(listState)
    val refreshFocus = remember { FocusRequester() }
    val browserBtnFocus = remember { FocusRequester() }
    val closeBtnFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }

    val filters = remember(isEs) {
        listOf(
            "ALL" to (if (isEs) "Todas" else "All"),
            "Trusted" to (if (isEs) "Confiables" else "Trusted"),
            "Safe For Use" to (if (isEs) "Seguras" else "Safe For Use"),
            "Classics" to (if (isEs) "Clásicos" else "Classics"),
            "Use At Your Own Risk" to (if (isEs) "Bajo tu riesgo" else "At Your Risk"),
        )
    }
    val filterRequesters = remember(filters.size) { List(filters.size) { FocusRequester() } }
    val activeFilterIdx = filters.indexOfFirst { it.first == statusFilter }.coerceAtLeast(0)

    val installedUrls = remember(installedSources) {
        installedSources.map { it.url.trimEnd('/').lowercase() }.toSet()
    }

    val filteredCatalog = remember(catalog, query, statusFilter) {
        val q = query.trim().lowercase()
        catalog.filter { src ->
            val matchStatus = statusFilter == "ALL" || src.statuses.any { it.equals(statusFilter, ignoreCase = true) }
            val matchQuery = q.isEmpty() ||
                src.title.lowercase().contains(q) ||
                src.description.lowercase().contains(q) ||
                src.topHosters.any { it.lowercase().contains(q) }
            matchStatus && matchQuery
        }
    }

    LaunchedEffect(Unit) {
        if (catalog.isEmpty()) {
            loading = true
            loadError = null
            repo.fetchHydraLibrarySources()
                .onFailure { loadError = it.message }
            loading = false
        }
    }

    LaunchedEffect(triggerStepSignal.first) {
        if (triggerStepSignal.first != lastTrigger) {
            lastTrigger = triggerStepSignal.first
            val idx = filters.indexOfFirst { it.first == statusFilter }.coerceAtLeast(0)
            statusFilter = filters[(idx + triggerStepSignal.second).mod(filters.size)].first
            listState.scrollToItem(0)
        }
    }

    BindRightStickScroll(listState, enabled = true)
    RequestInitialFocus(filterRequesters[activeFilterIdx], focusRequestToken)

    val openInExternalBrowser = {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(initialUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        Unit
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HydraColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.Border)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Public, null, tint = HydraColors.TealBright, modifier = Modifier.size(18.dp))
                Column {
                    Text(
                        text = "Hydra Library",
                        color = HydraColors.Muted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                    )
                    Text(
                        text = if (isEs) "${filteredCatalog.size} de ${catalog.size} fuentes  •  LT/RT filtrar  •  R-Stick desplazar"
                        else "${filteredCatalog.size} of ${catalog.size} sources  •  LT/RT filter  •  R-Stick scroll",
                        color = HydraColors.Subtle,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 6.dp,
                            shape = RoundedCornerShape(6.dp),
                            focusRequester = refreshFocus,
                            downFocus = searchFocus,
                            rightFocus = browserBtnFocus,
                            onLeftRight = { d -> d < 0 },
                            onClick = {
                                scope.launch {
                                    loading = true
                                    loadError = null
                                    repo.fetchHydraLibrarySources(forceRefresh = true)
                                        .onFailure { loadError = it.message }
                                    loading = false
                                }
                            },
                        )
                        .background(HydraColors.Surface, RoundedCornerShape(6.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.Refresh, null, tint = HydraColors.Muted, modifier = Modifier.size(15.dp))
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 6.dp,
                            shape = RoundedCornerShape(6.dp),
                            focusRequester = browserBtnFocus,
                            leftFocus = refreshFocus,
                            rightFocus = closeBtnFocus,
                            downFocus = searchFocus,
                            onClick = openInExternalBrowser,
                        )
                        .background(HydraColors.Surface, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = HydraColors.Body, modifier = Modifier.size(13.dp))
                        Text(s.openInBrowser, color = HydraColors.Body, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 6.dp,
                            shape = RoundedCornerShape(6.dp),
                            focusRequester = closeBtnFocus,
                            leftFocus = browserBtnFocus,
                            downFocus = searchFocus,
                            onLeftRight = { d -> d > 0 },
                            onClick = onDismiss,
                        )
                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(6.dp))
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(6.dp))
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Close, null, tint = HydraColors.Muted, modifier = Modifier.size(13.dp))
                        Text("${s.close} (B)", color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Search + Filter row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ControllerTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = if (isEs) "Buscar fuentes (FitGirl, SteamRip, Gofile, Torrent)..." else "Search sources (FitGirl, SteamRip, Gofile, Torrent)...",
                leadingIcon = Icons.Default.Search,
                focusRequester = searchFocus,
                upFocus = refreshFocus,
                downFocus = filterRequesters[activeFilterIdx],
                modifier = Modifier.fillMaxWidth(),
                dismissEditingSignal = dismissEditSignal,
                onEditingChanged = onEditingTextChange,
                onExitDirection = { dir ->
                    if (dir < 0) runCatching { refreshFocus.requestFocus() }
                    else runCatching { filterRequesters[activeFilterIdx].requestFocus() }
                },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                filters.forEachIndexed { idx, (key, label) ->
                    val selected = statusFilter == key
                    Box(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(18.dp),
                                cornerRadius = 18.dp,
                                focusRequester = filterRequesters[idx],
                                upFocus = searchFocus,
                                leftFocus = if (idx > 0) filterRequesters[idx - 1] else null,
                                rightFocus = if (idx + 1 < filters.size) filterRequesters[idx + 1] else null,
                                onLeftRight = { d ->
                                    (d < 0 && idx == 0) || (d > 0 && idx == filters.lastIndex)
                                },
                                onUpDown = { delta ->
                                    if (delta > 0 && filteredCatalog.isNotEmpty()) {
                                        cardCoordinator.moveTo(0, filteredCatalog.size)
                                    } else {
                                        false
                                    }
                                },
                                onClick = {
                                    statusFilter = key
                                    scope.launch { listState.scrollToItem(0) }
                                },
                            )
                            .background(
                                if (selected) HydraColors.TealSoft else HydraColors.Surface,
                                RoundedCornerShape(18.dp),
                            )
                            .border(
                                1.dp,
                                if (selected) HydraColors.Teal else HydraColors.Border,
                                RoundedCornerShape(18.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            label,
                            color = if (selected) HydraColors.TealBright else HydraColors.Body,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        // Sources list
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading && catalog.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = HydraColors.Teal)
                        Text(
                            if (isEs) "Cargando catálogo de Hydra Library..." else "Loading Hydra Library catalog...",
                            color = HydraColors.Subtle,
                            fontSize = 12.sp,
                        )
                    }
                }
                loadError != null && catalog.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(loadError.orEmpty(), color = HydraColors.Error, fontSize = 13.sp)
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    onClick = {
                                        scope.launch {
                                            loading = true
                                            loadError = null
                                            repo.fetchHydraLibrarySources(forceRefresh = true)
                                                .onFailure { loadError = it.message }
                                            loading = false
                                        }
                                    },
                                )
                                .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(if (isEs) "Reintentar" else "Retry", color = Color(0xFF071A16), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filteredCatalog.size, key = { i -> "${filteredCatalog[i].id}_${filteredCatalog[i].url}" }) { idx ->
                            val src = filteredCatalog[idx]
                            val normUrl = src.url.trimEnd('/').lowercase()
                            val isInstalled = normUrl in installedUrls
                            val isBusy = installingUrls[src.url] == true
                            val errMsg = errorByUrl[src.url]
                            HydraLibrarySourceCard(
                                src = src,
                                isEs = isEs,
                                isInstalled = isInstalled,
                                isInstalling = isBusy,
                                errorMessage = errMsg,
                                focusRequester = cardCoordinator.requesterFor(idx),
                                onUpDown = { delta ->
                                    if (delta < 0) {
                                        if (idx > 0) {
                                            cardCoordinator.moveTo(idx - 1, filteredCatalog.size)
                                        } else {
                                            runCatching { filterRequesters[activeFilterIdx].requestFocus() }.isSuccess
                                        }
                                    } else {
                                        if (idx + 1 < filteredCatalog.size) {
                                            cardCoordinator.moveTo(idx + 1, filteredCatalog.size)
                                        } else {
                                            true
                                        }
                                    }
                                },
                                onFocusStateChanged = { focused ->
                                    if (focused) hoveredSourceTitle = src.title
                                    else if (hoveredSourceTitle == src.title) hoveredSourceTitle = null
                                },
                                onInstall = {
                                    if (isBusy || isInstalled) return@HydraLibrarySourceCard
                                    installingUrls[src.url] = true
                                    errorByUrl.remove(src.url)
                                    scope.launch {
                                        val res = repo.addSource(src.url)
                                        installingUrls.remove(src.url)
                                        if (res.isFailure) {
                                            val raw = res.exceptionOrNull()?.message.orEmpty()
                                            if (!raw.contains("source_already_added")) {
                                                errorByUrl[src.url] = repo.formatSourceError(raw)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        ControllerHintBar(
            focusedLabel = hoveredSourceTitle ?: "Hydra Library",
            hints = listOf(
                ControllerHint("A", if (isEs) "Instalar" else "Install"),
                ControllerHint("LT/RT", if (isEs) "Filtrar" else "Filter"),
                ControllerHint("R-Stick", s.scroll),
                ControllerHint("B", s.close),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HydraLibrarySourceCard(
    src: HydraLibrarySource,
    isEs: Boolean,
    isInstalled: Boolean,
    isInstalling: Boolean,
    errorMessage: String?,
    focusRequester: FocusRequester,
    onUpDown: (Int) -> Boolean,
    onFocusStateChanged: (Boolean) -> Unit,
    onInstall: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hydraFocusable(
                shape = RoundedCornerShape(10.dp),
                cornerRadius = 10.dp,
                scaleOnFocus = 1.015f,
                focusRequester = focusRequester,
                onFocusStateChanged = {
                    focused = it
                    onFocusStateChanged(it)
                },
                onUpDown = onUpDown,
                onLeftRight = { true },
                onClick = onInstall,
            )
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(10.dp))
            .border(
                1.dp,
                when {
                    isInstalled -> HydraColors.Teal.copy(alpha = 0.5f)
                    errorMessage != null -> HydraColors.Error.copy(alpha = 0.45f)
                    else -> HydraColors.Border
                },
                RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    src.title,
                    color = HydraColors.Muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (src.statuses.any { it.equals("Trusted", ignoreCase = true) }) {
                    Icon(Icons.Default.Verified, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                }
            }
            if (src.description.isNotBlank()) {
                Text(
                    src.description,
                    color = HydraColors.Body,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                src.statuses.forEach { st ->
                    val (bg, fg) = when (st.lowercase()) {
                        "trusted" -> HydraColors.TealSoft to HydraColors.TealBright
                        "safe for use" -> Color(0xFF172B1E) to Color(0xFF4ADE80)
                        "use at your own risk" -> Color(0xFF2D2212) to HydraColors.Warning
                        else -> HydraColors.SurfaceElevated to HydraColors.Body
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(bg)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(st, color = fg, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(
                    if (isEs) "${src.gamesCount} juegos" else "${src.gamesCount} games",
                    color = HydraColors.Subtle,
                    fontSize = 10.sp,
                )
                if (src.topHosters.isNotEmpty()) {
                    Text(
                        "• ${src.topHosters.joinToString(", ")}",
                        color = HydraColors.Subtle,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (errorMessage != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.ErrorOutline, null, tint = HydraColors.Error, modifier = Modifier.size(12.dp))
                    Text(
                        errorMessage,
                        color = HydraColors.Error,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Visual status pill (entire card row is the controller focus target)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    when {
                        isInstalled -> HydraColors.TealSoft
                        isInstalling -> HydraColors.SurfaceElevated
                        errorMessage != null -> Color(0xFF2B1418)
                        else -> HydraColors.Teal
                    },
                    RoundedCornerShape(8.dp),
                )
                .border(
                    1.dp,
                    when {
                        isInstalled -> HydraColors.Teal
                        errorMessage != null -> HydraColors.Error.copy(alpha = 0.6f)
                        else -> Color.Transparent
                    },
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 13.dp, vertical = 8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    isInstalling -> {
                        CircularProgressIndicator(
                            color = HydraColors.TealBright,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            if (isEs) "Instalando..." else "Installing...",
                            color = HydraColors.Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    isInstalled -> {
                        Icon(Icons.Default.Check, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                        Text(
                            if (isEs) "Instalada" else "Installed",
                            color = HydraColors.TealBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    errorMessage != null -> {
                        Icon(Icons.Default.Refresh, null, tint = HydraColors.Error, modifier = Modifier.size(14.dp))
                        Text(
                            if (isEs) "Reintentar" else "Retry",
                            color = HydraColors.Error,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    else -> {
                        Icon(Icons.Default.Download, null, tint = Color(0xFF071A16), modifier = Modifier.size(14.dp))
                        Text(
                            if (isEs) "Instalar" else "Install",
                            color = Color(0xFF071A16),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
