package com.hydralauncher.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.GameSummary
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.LibraryGame
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyGridFocusCoordinator
import com.hydralauncher.android.ui.input.rememberLazyRowFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.launch
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

@Composable
fun LibraryScreen(
    repo: HydraRepository,
    isCompact: Boolean,
    focusRequestToken: Int,
    triggerStepSignal: Pair<Int, Int>,
    overlayTabStepSignal: Pair<Int, Int> = Pair(0, 0),
    menuSignal: Int,
    dismissOverlaySignal: Int,
    dismissEditSignal: Pair<Int, Int> = Pair(0, 0),
    coveredByDetails: Boolean = false,
    onOverlayActiveChange: (Boolean) -> Unit,
    onEditingTextChange: (Boolean) -> Unit = {},
    onHoverGame: (GameSummary?) -> Unit,
    onOpenGame: (GameSummary) -> Unit,
    onDownloadGame: (GameSummary) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = S
    val isEs = s.lang == AppLang.ES
    val games by repo.library.collectAsState()
    val collections by repo.collections.collectAsState()
    val prefs by repo.prefs.collectAsState()
    val showBadges = prefs["showLibraryBadges"]?.jsonPrimitive?.booleanOrNull != false
    val gridState = rememberLazyGridState()
    val filterRowState = rememberLazyListState()
    val searchFocus = remember { FocusRequester() }
    val addCustomFocus = remember { FocusRequester() }
    val scanFocus = remember { FocusRequester() }
    val collectionsFocus = remember { FocusRequester() }
    val droidDeckFocus = remember { FocusRequester() }
    val filterRowCoordinator = rememberLazyRowFocusCoordinator(filterRowState)
    val firstFilterFocus = filterRowCoordinator.requesterFor(0)
    var lastFocusedFilterIdx by remember { mutableIntStateOf(0) }
    var lastFocusedCardIdx by remember { mutableIntStateOf(0) }
    var wasCoveredByDetails by remember { mutableStateOf(false) }
    var lastFocusToken by remember { mutableIntStateOf(focusRequestToken) }

    val baseFilters = remember(s.langCode) {
        listOf(
            "all" to s.filterAll,
            "downloaded" to s.filterDownloaded,
            "favorites" to s.filterFavorites,
            "hidden" to s.dt("library.hidden_games", "Hidden", "Ocultos"),
        )
    }
    val sortLabels = remember(s.langCode) {
        listOf(
            s.dt("library.sort_title_asc", "A-Z", "A-Z"),
            s.dt("library.sort_title_desc", "Z-A", "Z-A"),
            if (isEs) "Recientes" else "Recent",
            if (isEs) "Tamaño" else "Size",
            s.dt("library.sort_installed_first", "Installed", "Instalados"),
        )
    }
    val viewModeLabels = remember(s.langCode) {
        listOf(
            s.dt("library.grid_view", "Grid", "Cuadrícula"),
            s.dt("library.compact_view", "Compact", "Compacta"),
            s.dt("library.large_view", "Large", "Grande"),
        )
    }

    var filter by remember { mutableStateOf("all") } // "all" | "downloaded" | "favorites" | "hidden" | "col:<id>"
    var searchQuery by remember { mutableStateOf("") }
    var sortIdx by remember { mutableIntStateOf(0) }
    var viewMode by remember { mutableIntStateOf(0) } // 0=Grid, 1=Compact, 2=Large
    var hoveredLibGame by remember { mutableStateOf<LibraryGame?>(null) }
    var menuGameId by remember { mutableStateOf<String?>(null) }
    var optionsGameId by remember { mutableStateOf<String?>(null) }
    var installerGameId by remember { mutableStateOf<String?>(null) }
    var exePickerGameId by remember { mutableStateOf<String?>(null) }
    var showCollectionsModal by remember { mutableStateOf(false) }
    var showAddCustomModal by remember { mutableStateOf(false) }
    var showScanModal by remember { mutableStateOf(false) }
    var confirmRemoveMode by remember { mutableStateOf<String?>(null) }
    var lastTrigger by remember { mutableIntStateOf(triggerStepSignal.first) }
    var lastMenuSignal by remember { mutableIntStateOf(menuSignal) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }

    val activeMenuGame = remember(games, menuGameId) { menuGameId?.let { id -> games.firstOrNull { it.id == id } } }
    val optionsGame = remember(games, optionsGameId) { optionsGameId?.let { id -> games.firstOrNull { it.id == id } } }
    val installerGame = remember(games, installerGameId) { installerGameId?.let { id -> games.firstOrNull { it.id == id } } }
    val exePickerGame = remember(games, exePickerGameId) { exePickerGameId?.let { id -> games.firstOrNull { it.id == id } } }

    LaunchedEffect(menuGameId, activeMenuGame) {
        if (menuGameId != null && activeMenuGame == null) {
            menuGameId = null
            confirmRemoveMode = null
        }
    }

    val overlayOpen = activeMenuGame != null || optionsGame != null || installerGame != null || exePickerGame != null || showCollectionsModal || showAddCustomModal || showScanModal
    LaunchedEffect(overlayOpen, coveredByDetails) {
        if (!coveredByDetails) onOverlayActiveChange(overlayOpen)
    }

    LaunchedEffect(menuSignal) {
        if (menuSignal > lastMenuSignal) {
            lastMenuSignal = menuSignal
            if (!coveredByDetails) {
                hoveredLibGame?.let { g ->
                    confirmRemoveMode = null
                    menuGameId = g.id
                }
            }
        }
    }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            if (!coveredByDetails) {
                when {
                    exePickerGameId != null || installerGameId != null -> Unit
                    optionsGameId != null -> optionsGameId = null
                    showCollectionsModal -> showCollectionsModal = false
                    showAddCustomModal -> showAddCustomModal = false
                    showScanModal -> showScanModal = false
                    menuGameId != null -> {
                        if (confirmRemoveMode != null) confirmRemoveMode = null else menuGameId = null
                    }
                }
            }
        }
    }

    BindRightStickScroll(gridState, enabled = !overlayOpen && !coveredByDetails)

    val filtered = remember(games, filter, searchQuery, sortIdx, collections) {
        val term = searchQuery.trim().lowercase(Locale.ROOT)
        val base = when {
            filter == "hidden" -> games.filter { it.isConcealed }
            filter == "downloaded" -> games.filter { !it.isConcealed && (it.downloadStatus == "complete" || it.downloadStatus == "seeding" || !it.executablePath.isNullOrBlank()) }
            filter == "favorites" -> games.filter { !it.isConcealed && it.favorite }
            filter.startsWith("col:") -> {
                val cid = filter.removePrefix("col:")
                val ids = collections.firstOrNull { it.id == cid }?.gameIds?.toSet() ?: emptySet()
                games.filter { !it.isConcealed && it.id in ids }
            }
            else -> games.filter { !it.isConcealed }
        }.filter { term.isEmpty() || it.title.lowercase(Locale.ROOT).contains(term) }

        when (sortIdx) {
            1 -> base.sortedByDescending { it.title.lowercase(Locale.ROOT) }
            2 -> base.sortedByDescending { it.lastTimePlayed ?: it.createdAt ?: "" }
            3 -> base.sortedByDescending { it.fileSize }
            4 -> base.sortedWith(
                compareByDescending<LibraryGame> { it.finishedStep == "play" || !it.executablePath.isNullOrBlank() }
                    .thenByDescending { it.downloadStatus == "complete" || it.downloadStatus == "seeding" }
                    .thenBy { it.title.lowercase(Locale.ROOT) },
            )
            else -> base.sortedBy { it.title.lowercase(Locale.ROOT) }
        }
    }

    val allFilterKeys = remember(baseFilters, collections) {
        baseFilters.map { it.first } + collections.map { "col:${it.id}" }
    }

    val columns = when (viewMode) {
        1 -> if (isCompact) 3 else 4
        2 -> if (isCompact) 1 else 2
        else -> if (isCompact) 2 else 3
    }
    val gridCoordinator = rememberLazyGridFocusCoordinator(gridState, columns)
    val firstCardFocus = gridCoordinator.requesterFor(0)

    LaunchedEffect(filter) {
        lastFocusedCardIdx = 0
        hoveredLibGame = null
        onHoverGame(null)
        gridState.scrollToItem(0)
    }

    LaunchedEffect(coveredByDetails) {
        if (coveredByDetails) {
            wasCoveredByDetails = true
        } else if (wasCoveredByDetails) {
            wasCoveredByDetails = false
            withFrameNanos { }
            if (filtered.isNotEmpty()) {
                val target = lastFocusedCardIdx.coerceIn(0, filtered.lastIndex)
                gridCoordinator.moveTo(target, filtered.size)
            } else {
                runCatching { firstFilterFocus.requestFocus() }
            }
        }
    }

    LaunchedEffect(focusRequestToken) {
        if (focusRequestToken != lastFocusToken) {
            lastFocusToken = focusRequestToken
            if (!coveredByDetails && !overlayOpen && filtered.isNotEmpty()) {
                val target = lastFocusedCardIdx.coerceIn(0, filtered.lastIndex)
                gridCoordinator.moveTo(target, filtered.size)
            }
        }
    }

    RequestInitialFocus(firstCardFocus, filtered.isNotEmpty(), overlayOpen, enabled = !coveredByDetails && !overlayOpen && filtered.isNotEmpty() && lastFocusedCardIdx == 0)
    RequestInitialFocus(firstFilterFocus, filtered.isEmpty(), focusRequestToken, overlayOpen, enabled = !coveredByDetails && !overlayOpen && filtered.isEmpty())

    LaunchedEffect(triggerStepSignal.first) {
        if (triggerStepSignal.first > lastTrigger) {
            lastTrigger = triggerStepSignal.first
            if (!overlayOpen && !coveredByDetails && allFilterKeys.isNotEmpty()) {
                val idx = allFilterKeys.indexOf(filter).coerceAtLeast(0)
                val next = (idx + triggerStepSignal.second + allFilterKeys.size) % allFilterKeys.size
                filter = allFilterKeys[next]
                lastFocusedFilterIdx = next
            }
        }
    }

    val filterBarItems = remember(baseFilters, collections, sortLabels, sortIdx, viewModeLabels, viewMode) {
        buildList<LibraryBarItem> {
            baseFilters.forEach { (k, label) ->
                add(LibraryBarItem.FilterChip(key = "bf:$k", filterKey = k, label = label))
            }
            collections.forEach { col ->
                val k = "col:${col.id}"
                add(LibraryBarItem.FilterChip(key = k, filterKey = k, label = "${col.name} (${col.gameIds.size})"))
            }
            add(LibraryBarItem.SortBtn(key = "sort_btn", label = sortLabels[sortIdx]))
            add(LibraryBarItem.ViewBtn(key = "view_btn", label = viewModeLabels[viewMode]))
        }
    }

    val moveDownToFilters: (Int) -> Boolean = { dir ->
        if (dir > 0) {
            val idx = lastFocusedFilterIdx.coerceIn(0, (filterBarItems.size - 1).coerceAtLeast(0))
            filterRowCoordinator.moveTo(idx, filterBarItems.size)
        } else {
            true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .focusProperties { canFocus = !overlayOpen },
        ) {
            // Header row: Title + Search + Quick tools (Add Custom, Scan, Collections, DroidDeck)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    s.libraryTitle(filtered.size),
                    color = HydraColors.Muted,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                ControllerTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = s.dt("sidebar.filter", "Filter library...", "Filtrar biblioteca..."),
                    leadingIcon = Icons.Default.Search,
                    imeAction = ImeAction.Search,
                    focusRequester = searchFocus,
                    rightFocus = addCustomFocus,
                    onUpDown = moveDownToFilters,
                    dismissEditingSignal = dismissEditSignal,
                    modifier = Modifier.weight(1f),
                    onFocused = { hoveredLibGame = null; onHoverGame(null) },
                    onEditingChanged = onEditingTextChange,
                    onExitDirection = { dir ->
                        if (dir > 0) {
                            val idx = lastFocusedFilterIdx.coerceIn(0, (filterBarItems.size - 1).coerceAtLeast(0))
                            filterRowCoordinator.moveTo(idx, filterBarItems.size)
                        } else {
                            runCatching { searchFocus.requestFocus() }
                        }
                    },
                )
                SmallActionBtn(
                    icon = Icons.Default.Add,
                    label = if (isCompact) "+" else (if (isEs) "Local" else "Custom"),
                    focusRequester = addCustomFocus,
                    leftFocus = searchFocus,
                    rightFocus = scanFocus,
                    onUpDown = moveDownToFilters,
                    onFocused = { hoveredLibGame = null; onHoverGame(null) },
                ) {
                    showAddCustomModal = true
                }
                SmallActionBtn(
                    icon = Icons.Default.FolderOpen,
                    label = if (isCompact) s.scanGames.take(4) else (if (isEs) "Escanear" else "Scan"),
                    focusRequester = scanFocus,
                    leftFocus = addCustomFocus,
                    rightFocus = collectionsFocus,
                    onUpDown = moveDownToFilters,
                    onFocused = { hoveredLibGame = null; onHoverGame(null) },
                ) {
                    showScanModal = true
                }
                SmallActionBtn(
                    icon = Icons.Default.CollectionsBookmark,
                    label = if (isCompact) "${collections.size}" else s.dt("library.collections", "Collections", "Colecciones"),
                    focusRequester = collectionsFocus,
                    leftFocus = scanFocus,
                    rightFocus = droidDeckFocus,
                    onUpDown = moveDownToFilters,
                    onFocused = { hoveredLibGame = null; onHoverGame(null) },
                ) {
                    showCollectionsModal = true
                }
                SmallActionBtn(
                    icon = Icons.Default.SportsEsports,
                    label = "DroidDeck",
                    tint = HydraColors.TealBright,
                    focusRequester = droidDeckFocus,
                    leftFocus = collectionsFocus,
                    onLeftRight = { d -> d > 0 },
                    onUpDown = moveDownToFilters,
                    onFocused = { hoveredLibGame = null; onHoverGame(null) },
                ) {
                    if (!StorageHelper.launchDroidDeck(ctx)) repo.showToast(s.toastDroidDeckNotInstalled)
                }
            }

            // Filter + Collections + Sort + View Mode bar (unified deterministic horizontal focus)
            LazyRow(
                state = filterRowState,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(filterBarItems.size, key = { filterBarItems[it].key }) { idx ->
                    val item = filterBarItems[idx]
                    val handleDown: (Int) -> Boolean = { delta ->
                        if (delta > 0 && filtered.isNotEmpty()) {
                            gridCoordinator.moveTo(0, filtered.size)
                        } else {
                            false
                        }
                    }
                    when (item) {
                        is LibraryBarItem.FilterChip -> {
                            LibraryFilterChip(
                                label = item.label,
                                selected = filter == item.filterKey,
                                focusRequester = filterRowCoordinator.requesterFor(idx),
                                upFocus = searchFocus,
                                onLeftRight = { d -> filterRowCoordinator.handleHorizontal(idx, d, filterBarItems.size) },
                                onUpDown = handleDown,
                                onFocused = {
                                    lastFocusedFilterIdx = idx
                                    hoveredLibGame = null
                                    onHoverGame(null)
                                },
                                onClick = { filter = item.filterKey },
                            )
                        }
                        is LibraryBarItem.SortBtn -> {
                            SmallActionBtn(
                                icon = Icons.AutoMirrored.Filled.Sort,
                                label = item.label,
                                focusRequester = filterRowCoordinator.requesterFor(idx),
                                upFocus = searchFocus,
                                onLeftRight = { d -> filterRowCoordinator.handleHorizontal(idx, d, filterBarItems.size) },
                                onUpDown = handleDown,
                                onFocused = {
                                    lastFocusedFilterIdx = idx
                                    hoveredLibGame = null
                                    onHoverGame(null)
                                },
                            ) {
                                sortIdx = (sortIdx + 1) % sortLabels.size
                            }
                        }
                        is LibraryBarItem.ViewBtn -> {
                            SmallActionBtn(
                                icon = Icons.Default.GridView,
                                label = item.label,
                                focusRequester = filterRowCoordinator.requesterFor(idx),
                                upFocus = searchFocus,
                                onLeftRight = { d -> filterRowCoordinator.handleHorizontal(idx, d, filterBarItems.size) },
                                onUpDown = handleDown,
                                onFocused = {
                                    lastFocusedFilterIdx = idx
                                    hoveredLibGame = null
                                    onHoverGame(null)
                                },
                            ) {
                                viewMode = (viewMode + 1) % viewModeLabels.size
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val emptyText = when {
                        searchQuery.isNotBlank() -> s.noGamesForQuery(searchQuery.trim())
                        filter == "downloaded" -> s.emptyDownloaded
                        filter == "favorites" -> s.emptyFavorites
                        filter == "hidden" -> if (isEs) "No tienes juegos ocultos." else "No hidden games."
                        else -> s.emptyLibrary
                    }
                    Text(emptyText, color = HydraColors.Subtle, fontSize = 14.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(filtered, key = { _, g -> g.id }) { idx, g: LibraryGame ->
                        var isFocused by remember { mutableStateOf(false) }
                        val summary = remember(g) {
                            GameSummary(
                                shop = g.shop,
                                objectId = g.objectId,
                                title = g.title,
                                coverImageUrl = g.coverImageUrl,
                                libraryImageUrl = g.coverImageUrl,
                                iconUrl = g.iconUrl,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(if (viewMode == 2) 16f / 8.2f else 16f / 9f)
                                .hydraFocusable(
                                    shape = RoundedCornerShape(10.dp),
                                    cornerRadius = 10.dp,
                                    scaleOnFocus = 1.035f,
                                    focusTint = Color(0x0AFFFFFF),
                                    focusRequester = gridCoordinator.requesterFor(idx),
                                    onUpDown = { delta ->
                                        gridCoordinator.handleVertical(idx, delta, filtered.size) {
                                            val targetChip = lastFocusedFilterIdx.coerceIn(0, (filterBarItems.size - 1).coerceAtLeast(0))
                                            filterRowCoordinator.moveTo(targetChip, filterBarItems.size)
                                        }
                                    },
                                    onLeftRight = { delta ->
                                        gridCoordinator.handleHorizontal(idx, delta, filtered.size)
                                    },
                                    onFocused = {
                                        lastFocusedCardIdx = idx
                                        hoveredLibGame = g
                                        onHoverGame(summary)
                                    },
                                    onFocusStateChanged = { isFocused = it },
                                    onClick = { onOpenGame(summary) },
                                )
                                .background(HydraColors.Surface),
                        ) {
                            var imgFailed by remember(g.id) { mutableStateOf(false) }
                            AsyncImage(
                                model = if (imgFailed) g.iconUrl else g.bestCardImage,
                                contentDescription = g.title,
                                contentScale = ContentScale.Crop,
                                onError = { if (!imgFailed && g.iconUrl != null) imgFailed = true },
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to Color.Transparent,
                                            0.45f to if (isFocused) Color(0x5506080B) else Color.Transparent,
                                            0.72f to if (isFocused) Color(0xC906080B) else Color(0x7006080B),
                                            1.0f to if (isFocused) Color(0xF506080B) else Color(0xDC080A0D),
                                        ),
                                    ),
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (g.favorite) {
                                    Icon(Icons.Default.Favorite, null, tint = HydraColors.TealBright, modifier = Modifier.size(15.dp))
                                }
                                if (showBadges && g.newDownloadOptionsCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(HydraColors.TealBright)
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    ) {
                                        Text("+${g.newDownloadOptionsCount}", color = Color(0xFF071A16), fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                            if (showBadges && (g.downloadStatus == "complete" || g.downloadStatus == "seeding" || !g.executablePath.isNullOrBlank())) {
                                val (badgeText, badgeBg) = when (g.finishedStep) {
                                    "play" -> s.badgeReady to (if (isFocused) HydraColors.TealBright else HydraColors.Teal)
                                    "install" -> s.badgeSetup to HydraColors.Warning
                                    "extract", "extract_rar" -> s.badgeExtract to HydraColors.Warning
                                    else -> if (!g.executablePath.isNullOrBlank()) {
                                        s.badgeReady to (if (isFocused) HydraColors.TealBright else HydraColors.Teal)
                                    } else {
                                        s.badgePickExe to HydraColors.SurfaceFocused
                                    }
                                }
                                val badgeFg = if (badgeBg == HydraColors.SurfaceFocused) HydraColors.Muted else Color(0xFF071A16)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(badgeBg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(badgeText, color = badgeFg, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    g.title,
                                    color = HydraColors.Muted,
                                    fontSize = if (viewMode == 2) 14.sp else 12.sp,
                                    lineHeight = if (viewMode == 2) 17.sp else 14.sp,
                                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (viewMode == 2 && (g.fileSize > 0.0 || g.playTimeMs > 0L)) {
                                    val meta = buildList {
                                        if (g.fileSize > 0.0) add(formatBytes(g.fileSize))
                                        if (g.playTimeMs >= 60_000L) {
                                            add(String.format(Locale.US, "%.1fh", g.playTimeMs / 3_600_000.0))
                                        }
                                    }.joinToString("  •  ")
                                    if (meta.isNotEmpty()) {
                                        Text(meta, color = HydraColors.Body, fontSize = 10.sp)
                                    }
                                }
                                if (isFocused) {
                                    Text(s.libraryCardHint, color = HydraColors.TealBright, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Controller Game Actions Overlay (Y button)
        if (activeMenuGame != null) {
            val firstActionFocus = remember { FocusRequester() }
            val menuScroll = rememberScrollState()
            val hasDownload = !activeMenuGame.downloadStatus.isNullOrEmpty() && activeMenuGame.downloadStatus != "removed"
            RequestInitialFocus(firstActionFocus, activeMenuGame.id, confirmRemoveMode)
            BindRightStickScroll(menuScroll)

            val summary = GameSummary(
                shop = activeMenuGame.shop,
                objectId = activeMenuGame.objectId,
                title = activeMenuGame.title,
                coverImageUrl = activeMenuGame.coverImageUrl,
                libraryImageUrl = activeMenuGame.coverImageUrl,
                iconUrl = activeMenuGame.iconUrl,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD2060608))
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isCompact) 0.92f else 0.56f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(HydraColors.DarkBackground)
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                        .verticalScroll(menuScroll)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            when (confirmRemoveMode) {
                                "files" -> s.deleteFilesConfirmTitle
                                "library" -> s.removeConfirmTitle
                                else -> activeMenuGame.title
                            },
                            color = when (confirmRemoveMode) {
                                "files" -> HydraColors.Error
                                "library" -> HydraColors.Warning
                                else -> HydraColors.Muted
                            },
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .hydraFocusable(cornerRadius = 7.dp, shape = RoundedCornerShape(7.dp), onClick = {
                                    if (confirmRemoveMode != null) confirmRemoveMode = null else menuGameId = null
                                })
                                .background(HydraColors.Surface, RoundedCornerShape(7.dp))
                                .padding(5.dp),
                        ) {
                            Icon(Icons.Default.Close, null, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                        }
                    }

                    when (confirmRemoveMode) {
                        "files" -> {
                            Text(s.deleteFilesConfirmBody(activeMenuGame.title), color = HydraColors.Body, fontSize = 12.sp, lineHeight = 17.sp)
                            MenuActionRow(Icons.Default.DeleteForever, s.confirmDeleteFiles, HydraColors.Error, firstActionFocus) {
                                scope.launch {
                                    repo.removeFromLibrary(activeMenuGame.shop, activeMenuGame.objectId, true)
                                    hoveredLibGame = null
                                    onHoverGame(null)
                                    confirmRemoveMode = null
                                    menuGameId = null
                                }
                            }
                            MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted) { confirmRemoveMode = null }
                        }
                        "library" -> {
                            Text(s.removeConfirmBody(activeMenuGame.title), color = HydraColors.Body, fontSize = 12.sp, lineHeight = 17.sp)
                            MenuActionRow(Icons.Default.Delete, s.confirmRemoveLibrary, HydraColors.Warning, firstActionFocus) {
                                scope.launch {
                                    repo.removeFromLibrary(activeMenuGame.shop, activeMenuGame.objectId, false)
                                    hoveredLibGame = null
                                    onHoverGame(null)
                                    confirmRemoveMode = null
                                    menuGameId = null
                                }
                            }
                            MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted) { confirmRemoveMode = null }
                        }
                        else -> {
                            MenuActionRow(Icons.AutoMirrored.Filled.OpenInNew, s.openGameDetails, HydraColors.TealBright, firstActionFocus) {
                                menuGameId = null
                                onOpenGame(summary)
                            }
                            if (activeMenuGame.downloadStatus == "complete" || activeMenuGame.downloadStatus == "seeding" || !activeMenuGame.executablePath.isNullOrBlank()) {
                                if (!activeMenuGame.executablePath.isNullOrBlank() || activeMenuGame.finishedStep == "play") {
                                    MenuActionRow(Icons.Default.SportsEsports, s.launchInDroidDeck, HydraColors.TealBright) {
                                        val exe = activeMenuGame.executablePath
                                        repo.recordGameLaunch(activeMenuGame.shop, activeMenuGame.objectId)
                                        menuGameId = null
                                        if (!StorageHelper.launchGameInDroidDeck(
                                                ctx, exe, activeMenuGame.objectId,
                                                shop = activeMenuGame.shop, objectId = activeMenuGame.objectId, title = activeMenuGame.title,
                                            )) {
                                            repo.showToast(s.toastDroidDeckNotInstalled)
                                        }
                                    }
                                } else {
                                    MenuActionRow(Icons.Default.SportsEsports, s.openDroidDeck, HydraColors.TealBright) {
                                        menuGameId = null
                                        if (!StorageHelper.launchDroidDeck(ctx)) repo.showToast(s.toastDroidDeckNotInstalled)
                                    }
                                }
                                if (activeMenuGame.finishedStep == "install" || !activeMenuGame.installerPath.isNullOrBlank()) {
                                    MenuActionRow(Icons.Default.Build, s.installRepackSetup, HydraColors.Warning) {
                                        val id = activeMenuGame.id
                                        menuGameId = null
                                        installerGameId = id
                                    }
                                }
                                MenuActionRow(Icons.Default.PushPin, if (s.lang == AppLang.ES) "Fijar en pantalla de inicio" else "Pin to Home Screen", HydraColors.Muted) {
                                    val g = activeMenuGame
                                    menuGameId = null
                                    scope.launch {
                                        val ok = com.hydralauncher.android.core.ShortcutHelper.pinGameShortcut(ctx, g.shop, g.objectId, g.title, g.bestCardImage)
                                        repo.showToast(
                                            if (ok) (if (s.lang == AppLang.ES) "Acceso directo añadido" else "Shortcut pinned")
                                            else (if (s.lang == AppLang.ES) "No soportado por el launcher" else "Not supported by launcher"),
                                        )
                                    }
                                }
                                MenuActionRow(Icons.AutoMirrored.Filled.InsertDriveFile, s.selectExecutableExe, HydraColors.Muted) {
                                    val id = activeMenuGame.id
                                    menuGameId = null
                                    exePickerGameId = id
                                }
                            }
                            MenuActionRow(Icons.Default.Settings, if (isEs) "Opciones (Nombre, Arte, Mover, Tiempo)" else "Game Options (Rename, Art, Move, Time)", HydraColors.TealBright) {
                                val id = activeMenuGame.id
                                menuGameId = null
                                optionsGameId = id
                            }
                            MenuActionRow(
                                if (activeMenuGame.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                if (activeMenuGame.favorite) s.removeFromFavorites else s.addToFavorites,
                                HydraColors.Muted,
                            ) {
                                scope.launch { repo.toggleFavorite(activeMenuGame.shop, activeMenuGame.objectId) }
                            }
                            MenuActionRow(
                                if (activeMenuGame.isConcealed) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                if (activeMenuGame.isConcealed) (if (isEs) "Mostrar en biblioteca" else "Unhide in Library") else (if (isEs) "Ocultar de la biblioteca" else "Hide from Library"),
                                HydraColors.Muted,
                            ) {
                                scope.launch {
                                    repo.toggleConceal(activeMenuGame.shop, activeMenuGame.objectId)
                                    menuGameId = null
                                }
                            }
                            if (activeMenuGame.shop != "custom") {
                                MenuActionRow(Icons.Default.Download, s.downloadOptions, HydraColors.Muted) {
                                    menuGameId = null
                                    onDownloadGame(summary)
                                }
                            }
                            if (activeMenuGame.downloadStatus == "complete" || activeMenuGame.downloadStatus == "seeding") {
                                MenuActionRow(Icons.Default.Unarchive, s.extractArchive, HydraColors.Muted) {
                                    scope.launch {
                                        repo.extractDownload(activeMenuGame.shop, activeMenuGame.objectId)
                                        menuGameId = null
                                    }
                                }
                            }
                            MenuActionRow(Icons.Default.Delete, if (hasDownload) "${s.removeFromLibrary}..." else s.removeFromLibrary, HydraColors.Warning) {
                                if (hasDownload) {
                                    confirmRemoveMode = "library"
                                } else {
                                    scope.launch {
                                        repo.removeFromLibrary(activeMenuGame.shop, activeMenuGame.objectId, false)
                                        hoveredLibGame = null
                                        onHoverGame(null)
                                        menuGameId = null
                                    }
                                }
                            }
                            if (!activeMenuGame.installedPath.isNullOrEmpty()) {
                                MenuActionRow(Icons.Default.DeleteForever, s.deleteGameFiles, HydraColors.Error) {
                                    confirmRemoveMode = "files"
                                }
                            }
                        }
                    }
                }
            }
        }

        if (optionsGame != null) {
            GameOptionsOverlay(
                repo = repo,
                game = optionsGame,
                isCompact = isCompact,
                dismissEditSignal = dismissEditSignal,
                tabStepSignal = overlayTabStepSignal,
                onEditingTextChange = onEditingTextChange,
                onDismiss = { optionsGameId = null },
            )
        }

        if (showCollectionsModal) {
            CollectionsManagerOverlay(
                repo = repo,
                isCompact = isCompact,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onDismiss = { showCollectionsModal = false },
            )
        }

        if (showAddCustomModal) {
            AddCustomGameOverlay(
                repo = repo,
                isCompact = isCompact,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onDismiss = { showAddCustomModal = false },
            )
        }

        if (showScanModal) {
            ScanInstalledGamesOverlay(
                repo = repo,
                isCompact = isCompact,
                onDismiss = { showScanModal = false },
            )
        }

        if (installerGame != null) {
            RepackInstallerOverlay(
                repo = repo,
                shop = installerGame.shop,
                objectId = installerGame.objectId,
                title = installerGame.title,
                isCompact = isCompact,
                dismissOverlaySignal = dismissOverlaySignal,
                onExecutableBound = { scope.launch { repo.refreshLibrary() } },
                onDismiss = { installerGameId = null },
            )
        }

        if (exePickerGame != null) {
            ExecutablePickerOverlay(
                repo = repo,
                shop = exePickerGame.shop,
                objectId = exePickerGame.objectId,
                title = exePickerGame.title,
                initialFolder = exePickerGame.installedPath,
                currentExecutable = exePickerGame.executablePath,
                isCompact = isCompact,
                dismissOverlaySignal = dismissOverlaySignal,
                onBound = { exePickerGameId = null },
                onDismiss = { exePickerGameId = null },
            )
        }
    }
}

private sealed class LibraryBarItem(val key: String) {
    class FilterChip(key: String, val filterKey: String, val label: String) : LibraryBarItem(key)
    class SortBtn(key: String, val label: String) : LibraryBarItem(key)
    class ViewBtn(key: String, val label: String) : LibraryBarItem(key)
}

@Composable
private fun LibraryFilterChip(
    label: String,
    selected: Boolean,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    onUpDown: ((Int) -> Boolean)? = null,
    onLeftRight: ((Int) -> Boolean)? = null,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(14.dp),
                cornerRadius = 14.dp,
                scaleOnFocus = 1.04f,
                focusRequester = focusRequester,
                upFocus = upFocus,
                onUpDown = onUpDown,
                onLeftRight = onLeftRight,
                onFocused = onFocused,
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(
                when {
                    selected -> HydraColors.TealFocused
                    focused -> HydraColors.SurfaceFocused
                    else -> HydraColors.Surface
                },
                RoundedCornerShape(14.dp),
            )
            .border(1.dp, if (selected) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(label, color = if (selected) HydraColors.TealBright else HydraColors.Body, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun MenuActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    focusRequester: FocusRequester? = null,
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
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = if (tint == HydraColors.Error || tint == HydraColors.Warning) tint else HydraColors.Muted, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    }
}
