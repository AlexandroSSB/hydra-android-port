package com.hydralauncher.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.ArtworkOption
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.LibraryGame
import com.hydralauncher.android.core.ScannedGameCandidate
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerStepperRow
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyGridFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GameOptionsOverlay(
    repo: HydraRepository,
    game: LibraryGame,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    tabStepSignal: Pair<Int, Int> = Pair(0, 0),
    onEditingTextChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val s = S
    val isEs = s.lang == AppLang.ES
    val scope = rememberCoroutineScope()
    val collections by repo.collections.collectAsState()
    val generalListState = rememberLazyListState()
    val compatListState = rememberLazyListState()
    val savesListState = rememberLazyListState()
    val closeFocus = remember { FocusRequester() }
    val tabIds = remember { listOf("general", "compat", "saves", "artwork", "transfer", "playtime") }
    val tabRequesters = remember { List(6) { FocusRequester() } }
    val contentEntryFocus = remember { FocusRequester() }

    var tab by remember { mutableStateOf("general") }
    var lastTabStep by remember { mutableIntStateOf(tabStepSignal.first) }
    val activeTabIdx = tabIds.indexOf(tab).coerceAtLeast(0)
    val activeTabFocus = tabRequesters[activeTabIdx]

    LaunchedEffect(tabStepSignal) {
        if (tabStepSignal.first > lastTabStep) {
            lastTabStep = tabStepSignal.first
            val delta = if (tabStepSignal.second >= 0) 1 else -1
            val nextIdx = (activeTabIdx + delta + tabIds.size) % tabIds.size
            tab = tabIds[nextIdx]
            runCatching { tabRequesters[nextIdx].requestFocus() }
        }
    }
    var draftTitle by remember(game.id) { mutableStateOf(game.title) }
    var assetType by remember { mutableStateOf("grid") }
    var artworkUrlDraft by remember { mutableStateOf("") }
    var artworkOptions by remember { mutableStateOf<List<ArtworkOption>>(emptyList()) }
    var artworkLoading by remember { mutableStateOf(false) }
    var transferring by remember { mutableStateOf(false) }
    val roots = remember { StorageHelper.storageRoots(ctx) }

    val totalMins = (game.playTimeMs / 60_000L).toInt().coerceAtLeast(0)
    var playHours by remember(game.id, game.playTimeMs) { mutableIntStateOf(totalMins / 60) }
    var playMinutes by remember(game.id, game.playTimeMs) { mutableIntStateOf(totalMins % 60) }

    BindRightStickScroll(
        when (tab) {
            "compat" -> compatListState
            "saves" -> savesListState
            else -> generalListState
        },
    )
    RequestInitialFocus(tabRequesters[0], game.id)

    LaunchedEffect(tab, assetType) {
        if (tab == "artwork" && game.shop != "custom") {
            artworkLoading = true
            repo.searchGameArtwork(game.shop, game.objectId, assetType)
                .onSuccess { artworkOptions = it }
                .onFailure { artworkOptions = emptyList() }
            artworkLoading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .padding(horizontal = if (isCompact) 12.dp else 26.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    Text(
                        if (isEs) "Opciones del juego" else "Game Options",
                        color = HydraColors.Muted,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(game.title, color = HydraColors.Subtle, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SmallActionBtn(
                    Icons.Default.Close,
                    "${s.close} (B)",
                    HydraColors.Muted,
                    focusRequester = closeFocus,
                    downFocus = activeTabFocus,
                ) {
                    onDismiss()
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(HydraColors.SurfaceElevated)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text("LB", color = HydraColors.Subtle, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val tabLabels = listOf(
                        "general" to (if (isEs) "General" else "General"),
                        "compat" to "DroidDeck & Compat",
                        "saves" to (if (isEs) "Guardados" else "Saves"),
                        "artwork" to (if (isEs) "Arte (SteamGridDB)" else "Artwork (SteamGridDB)"),
                        "transfer" to (if (isEs) "Mover juego" else "Transfer"),
                        "playtime" to (if (isEs) "Tiempo de juego" else "Playtime"),
                    )
                    tabLabels.forEachIndexed { idx, (id, label) ->
                        val sel = tab == id
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(14.dp),
                                    cornerRadius = 14.dp,
                                    focusRequester = tabRequesters[idx],
                                    upFocus = closeFocus,
                                    downFocus = contentEntryFocus,
                                    onLeftRight = { delta ->
                                        val next = (idx + delta).coerceIn(0, tabLabels.lastIndex)
                                        if (next != idx) {
                                            runCatching { tabRequesters[next].requestFocus() }
                                        }
                                        true
                                    },
                                    onClick = { tab = id },
                                )
                                .background(if (sel) HydraColors.TealFocused else HydraColors.Surface, RoundedCornerShape(14.dp))
                                .border(1.dp, if (sel) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(label, color = if (sel) HydraColors.TealBright else HydraColors.Body, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(HydraColors.SurfaceElevated)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text("RB", color = HydraColors.Subtle, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            when (tab) {
                "general" -> {
                    val renameFieldFocus = contentEntryFocus
                    val renameSaveFocus = remember { FocusRequester() }
                    val concealFocus = remember { FocusRequester() }
                    val pinFocus = remember { FocusRequester() }
                    LazyColumn(
                        state = generalListState,
                        modifier = Modifier.height(if (isCompact) 245.dp else 240.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "rename") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (isEs) "Cambiar nombre" else "Rename Game", color = HydraColors.Body, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ControllerTextField(
                                        value = draftTitle,
                                        onValueChange = { draftTitle = it },
                                        placeholder = game.title,
                                        dismissEditingSignal = dismissEditSignal,
                                        focusRequester = renameFieldFocus,
                                        upFocus = activeTabFocus,
                                        downFocus = concealFocus,
                                        rightFocus = renameSaveFocus,
                                        modifier = Modifier.weight(1f),
                                        onEditingChanged = onEditingTextChange,
                                    )
                                    SmallActionBtn(
                                        Icons.Default.Check,
                                        if (isEs) "Guardar" else "Save",
                                        HydraColors.TealBright,
                                        focusRequester = renameSaveFocus,
                                        upFocus = activeTabFocus,
                                        downFocus = concealFocus,
                                        leftFocus = renameFieldFocus,
                                    ) {
                                        if (draftTitle.isNotBlank()) {
                                            scope.launch { repo.renameGame(game.shop, game.objectId, draftTitle) }
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "conceal") {
                            SmallActionBtn(
                                if (game.isConcealed) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                if (game.isConcealed) {
                                    if (isEs) "Mostrar en biblioteca" else "Unhide in Library"
                                } else {
                                    if (isEs) "Ocultar de la biblioteca" else "Hide from Library"
                                },
                                if (game.isConcealed) HydraColors.TealBright else HydraColors.Warning,
                                focusRequester = concealFocus,
                                upFocus = renameFieldFocus,
                                downFocus = pinFocus,
                            ) {
                                scope.launch { repo.toggleConceal(game.shop, game.objectId) }
                            }
                        }
                        item(key = "pin_shortcut") {
                            SmallActionBtn(
                                Icons.Default.PushPin,
                                if (isEs) "Fijar acceso directo en inicio" else "Pin to Home Screen",
                                HydraColors.TealBright,
                                focusRequester = pinFocus,
                                upFocus = concealFocus,
                            ) {
                                scope.launch {
                                    val ok = com.hydralauncher.android.core.ShortcutHelper.pinGameShortcut(
                                        ctx, game.shop, game.objectId, game.title, game.bestCardImage,
                                    )
                                    repo.showToast(
                                        if (ok) (if (isEs) "Acceso directo añadido" else "Shortcut pinned")
                                        else (if (isEs) "No soportado por el launcher" else "Not supported by launcher"),
                                    )
                                }
                            }
                        }
                        item(key = "col_hdr") {
                            Text(
                                if (isEs) "Colecciones" else "Collections",
                                color = HydraColors.Body,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (collections.isEmpty()) {
                            item(key = "col_empty") {
                                Text(
                                    if (isEs) "Crea colecciones desde el botón Colecciones en Biblioteca." else "Create collections from the Collections button in Library.",
                                    color = HydraColors.Subtle,
                                    fontSize = 11.sp,
                                )
                            }
                        } else {
                            items(collections, key = { "c:${it.id}" }) { col ->
                                val member = game.id in col.gameIds
                                var focused by remember { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(8.dp),
                                            cornerRadius = 8.dp,
                                            onFocusStateChanged = { focused = it },
                                            onClick = { scope.launch { repo.toggleGameInCollection(col.id, game.id) } },
                                        )
                                        .background(if (member) HydraColors.TealSoft else if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(col.name, color = if (member) HydraColors.TealBright else HydraColors.Muted, fontSize = 12.sp)
                                    if (member) Icon(Icons.Default.Check, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                "compat" -> {
                    DroidDeckCompatTabContent(
                        repo = repo,
                        game = game,
                        listState = compatListState,
                        isCompact = isCompact,
                        isEs = isEs,
                        dismissEditSignal = dismissEditSignal,
                        onEditingTextChange = onEditingTextChange,
                        tabFocus = activeTabFocus,
                        firstItemFocus = contentEntryFocus,
                    )
                }
                "saves" -> {
                    SaveManagerTabContent(
                        repo = repo,
                        game = game,
                        listState = savesListState,
                        isCompact = isCompact,
                        isEs = isEs,
                        tabFocus = activeTabFocus,
                        firstItemFocus = contentEntryFocus,
                    )
                }
                "artwork" -> {
                    Column(modifier = Modifier.height(if (isCompact) 250.dp else 245.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "grid" to (if (isEs) "Portada" else "Cover"),
                                "hero" to "Hero",
                                "logo" to "Logo",
                                "icon" to (if (isEs) "Icono" else "Icon"),
                            ).forEachIndexed { idx, (k, label) ->
                                val sel = assetType == k
                                Box(
                                    modifier = Modifier
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(12.dp),
                                            cornerRadius = 12.dp,
                                            focusRequester = if (idx == 0) contentEntryFocus else null,
                                            upFocus = activeTabFocus,
                                            onClick = { assetType = k },
                                        )
                                        .background(if (sel) HydraColors.TealFocused else HydraColors.Surface, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                ) {
                                    Text(label, color = if (sel) HydraColors.TealBright else HydraColors.Body, fontSize = 11.sp)
                                }
                            }
                            SmallActionBtn(Icons.Default.Restore, if (isEs) "Restaurar" else "Restore Defaults", HydraColors.Warning) {
                                scope.launch { repo.setGameArtwork(game.shop, game.objectId, "all", null) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ControllerTextField(
                                value = artworkUrlDraft,
                                onValueChange = { artworkUrlDraft = it },
                                placeholder = if (isEs) "URL de imagen personalizada..." else "Custom image URL...",
                                dismissEditingSignal = dismissEditSignal,
                                modifier = Modifier.weight(1f),
                                onEditingChanged = onEditingTextChange,
                            )
                            SmallActionBtn(Icons.Default.Image, if (isEs) "Aplicar" else "Apply", HydraColors.TealBright) {
                                if (artworkUrlDraft.isNotBlank()) {
                                    scope.launch {
                                        repo.setGameArtwork(game.shop, game.objectId, assetType, artworkUrlDraft)
                                        artworkUrlDraft = ""
                                    }
                                }
                            }
                        }
                        if (artworkLoading) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            }
                        } else if (artworkOptions.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Text(
                                    if (isEs) "Sin resultados de SteamGridDB (usa una URL arriba)." else "No SteamGridDB results (use a custom URL above).",
                                    color = HydraColors.Subtle,
                                    fontSize = 11.sp,
                                )
                            }
                        } else {
                            val artCols = if (isCompact) 3 else 4
                            val artGridState = rememberLazyGridState()
                            val artGridCoord = rememberLazyGridFocusCoordinator(artGridState, artCols)
                            val artList = artworkOptions.take(24)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(artCols),
                                state = artGridState,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(artList, key = { _, it -> it.id }) { idx, opt ->
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(if (assetType == "grid") 0.67f else 16f / 9f)
                                            .hydraFocusable(
                                                shape = RoundedCornerShape(6.dp),
                                                cornerRadius = 6.dp,
                                                scaleOnFocus = 1.04f,
                                                focusRequester = artGridCoord.requesterFor(idx),
                                                onUpDown = { d ->
                                                    if (d < 0 && idx < artCols) false
                                                    else artGridCoord.handleVertical(idx, d, artList.size) { false }
                                                },
                                                onLeftRight = { d -> artGridCoord.handleHorizontal(idx, d, artList.size, allowLeftExit = false) },
                                                onClick = {
                                                    scope.launch { repo.setGameArtwork(game.shop, game.objectId, assetType, opt.url) }
                                                },
                                            )
                                            .background(HydraColors.Surface),
                                    ) {
                                        AsyncImage(
                                            model = opt.thumb,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                "transfer" -> {
                    Column(modifier = Modifier.height(if (isCompact) 245.dp else 240.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isEs) "Carpeta actual: ${game.installedPath ?: "No instalada"}" else "Current folder: ${game.installedPath ?: "Not installed"}",
                            color = HydraColors.TealBright,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (game.installedPath.isNullOrBlank()) {
                            Text(
                                if (isEs) "Este juego no tiene una carpeta instalada que mover." else "This game has no installed folder to transfer.",
                                color = HydraColors.Subtle,
                                fontSize = 12.sp,
                            )
                        } else if (transferring) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 16.dp)) {
                                CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(if (isEs) "Moviendo archivos y actualizando .exe..." else "Moving files & updating .exe binding...", color = HydraColors.Muted, fontSize = 12.sp)
                            }
                        } else {
                            Text(
                                if (isEs) "Elige carpeta destino (verifica espacio libre y actualiza .exe):" else "Pick destination folder (checks free space & rebinds .exe):",
                                color = HydraColors.Body,
                                fontSize = 11.sp,
                            )
                            roots.forEachIndexed { idx, r ->
                                var focused by remember { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(8.dp),
                                            cornerRadius = 8.dp,
                                            focusRequester = if (idx == 0) contentEntryFocus else null,
                                            upFocus = if (idx == 0) activeTabFocus else null,
                                            onFocusStateChanged = { focused = it },
                                            onClick = {
                                                transferring = true
                                                scope.launch {
                                                    try {
                                                        repo.transferGame(game.shop, game.objectId, r.path)
                                                    } finally {
                                                        transferring = false
                                                    }
                                                }
                                            },
                                        )
                                        .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
                                        Column {
                                            Text(r.label, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Text(r.path, color = HydraColors.Subtle, fontSize = 10.sp)
                                        }
                                    }
                                    Text("${formatBytes(r.freeBytes)} ${s.free}", color = HydraColors.Body, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                "playtime" -> {
                    val minsFocus = remember { FocusRequester() }
                    val savePtFocus = remember { FocusRequester() }
                    Column(modifier = Modifier.height(if (isCompact) 245.dp else 240.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ControllerStepperRow(
                            label = if (isEs) "Horas jugadas" else "Hours Played",
                            valueText = "${playHours}h",
                            subtitle = s.dpadOrAHint,
                            focusRequester = contentEntryFocus,
                            upFocus = activeTabFocus,
                            downFocus = minsFocus,
                            onStep = { delta -> playHours = (playHours + delta).coerceIn(0, 9999) },
                        )
                        ControllerStepperRow(
                            label = if (isEs) "Minutos" else "Minutes",
                            valueText = "${playMinutes}m",
                            subtitle = s.dpadOrAHint,
                            focusRequester = minsFocus,
                            upFocus = contentEntryFocus,
                            downFocus = savePtFocus,
                            onStep = { delta -> playMinutes = (playMinutes + delta * 5 + 60) % 60 },
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SmallActionBtn(
                                Icons.Default.Schedule,
                                if (isEs) "Guardar tiempo" else "Save Playtime",
                                HydraColors.TealBright,
                                focusRequester = savePtFocus,
                                upFocus = minsFocus,
                            ) {
                                val ms = (playHours * 60L + playMinutes) * 60_000L
                                scope.launch { repo.setGamePlaytime(game.shop, game.objectId, ms) }
                            }
                            SmallActionBtn(Icons.Default.Restore, if (isEs) "Reiniciar a 0" else "Reset to 0", HydraColors.Warning) {
                                playHours = 0
                                playMinutes = 0
                                scope.launch { repo.setGamePlaytime(game.shop, game.objectId, 0L) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CollectionsManagerOverlay(
    repo: HydraRepository,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val scope = rememberCoroutineScope()
    val collections by repo.collections.collectAsState()
    var newName by remember { mutableStateOf("") }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    val closeFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    BindRightStickScroll(listState)
    RequestInitialFocus(closeFocus, Unit)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.94f else 0.62f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isEs) "Colecciones" else "Collections", color = HydraColors.Muted, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                SmallActionBtn(Icons.Default.Close, "${s.close} (B)", HydraColors.Muted, focusRequester = closeFocus) { onDismiss() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ControllerTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = if (isEs) "Nombre de nueva colección..." else "New collection name...",
                    dismissEditingSignal = dismissEditSignal,
                    modifier = Modifier.weight(1f),
                    onEditingChanged = onEditingTextChange,
                )
                SmallActionBtn(Icons.Default.Add, if (isEs) "Crear" else "Create", HydraColors.TealBright) {
                    if (newName.isNotBlank()) {
                        val n = newName.trim()
                        newName = ""
                        scope.launch { repo.createCollection(n) }
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.height(210.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (collections.isEmpty()) {
                    item {
                        Text(
                            if (isEs) "Aún no hay colecciones. Crea una arriba." else "No collections yet. Create one above.",
                            color = HydraColors.Subtle,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                } else {
                    items(collections, key = { it.id }) { col ->
                        val isRenaming = renamingId == col.id
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(HydraColors.Surface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(col.name, color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (isEs) "${col.gameIds.size} juego(s)" else "${col.gameIds.size} game(s)",
                                        color = HydraColors.Subtle,
                                        fontSize = 10.sp,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SmallActionBtn(Icons.Default.Edit, if (isEs) "Renombrar" else "Rename", HydraColors.TealBright) {
                                        if (isRenaming) {
                                            renamingId = null
                                        } else {
                                            renamingId = col.id
                                            renameDraft = col.name
                                        }
                                    }
                                    SmallActionBtn(Icons.Default.Delete, s.delete, HydraColors.Error) {
                                        scope.launch { repo.deleteCollection(col.id) }
                                    }
                                }
                            }
                            if (isRenaming) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ControllerTextField(
                                        value = renameDraft,
                                        onValueChange = { renameDraft = it },
                                        placeholder = col.name,
                                        dismissEditingSignal = dismissEditSignal,
                                        modifier = Modifier.weight(1f),
                                        onEditingChanged = onEditingTextChange,
                                    )
                                    SmallActionBtn(Icons.Default.Check, if (isEs) "Guardar" else "Save", HydraColors.TealBright) {
                                        val clean = renameDraft.trim()
                                        if (clean.isNotEmpty()) {
                                            renamingId = null
                                            scope.launch { repo.renameCollection(col.id, clean) }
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
}

@Composable
internal fun AddCustomGameOverlay(
    repo: HydraRepository,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val scope = rememberCoroutineScope()
    val prefs by repo.prefs.collectAsState()
    val defaultDir = remember(prefs) {
        val p = prefs["installPath"]?.toString()?.trim('"')?.takeIf { it.isNotBlank() && File(it).isDirectory }
            ?: StorageHelper.defaultDownloadDir()
        File(p).takeIf { it.exists() && it.isDirectory } ?: StorageHelper.externalStorageRoot()
    }
    var currentDir by remember { mutableStateOf(defaultDir) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var pickedExe by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    val closeFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    BindRightStickScroll(listState)
    RequestInitialFocus(closeFocus, Unit)

    LaunchedEffect(currentDir.absolutePath) {
        entries = withContext(Dispatchers.IO) {
            val raw = runCatching { currentDir.listFiles()?.toList() }.getOrNull().orEmpty()
            val dirs = raw.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }
            val exes = raw.filter { it.isFile && it.name.lowercase().endsWith(".exe") }.sortedBy { it.name.lowercase() }
            dirs + exes
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.94f else 0.72f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isEs) "Añadir juego local (.exe)" else "Add Local Custom Game (.exe)", color = HydraColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                SmallActionBtn(Icons.Default.Close, "${s.close} (B)", HydraColors.Muted, focusRequester = closeFocus) { onDismiss() }
            }
            ControllerTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = if (isEs) "Título del juego..." else "Game title...",
                dismissEditingSignal = dismissEditSignal,
                modifier = Modifier.fillMaxWidth(),
                onEditingChanged = onEditingTextChange,
            )
            Text(
                pickedExe ?: currentDir.absolutePath,
                color = if (pickedExe != null) HydraColors.TealBright else HydraColors.Subtle,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.height(185.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val parent = currentDir.parentFile
                if (parent != null && !StorageHelper.isExternalStorageRoot(currentDir) && parent.canRead()) {
                    item(key = "..") {
                        BrowseFileRow(Icons.Default.Folder, s.parentFolder, HydraColors.Muted) { currentDir = parent }
                    }
                }
                items(entries, key = { it.absolutePath }) { f ->
                    if (f.isDirectory) {
                        BrowseFileRow(Icons.Default.Folder, f.name, HydraColors.Muted) { currentDir = f }
                    } else {
                        val selected = pickedExe == f.absolutePath
                        BrowseFileRow(
                            Icons.AutoMirrored.Filled.InsertDriveFile,
                            "${f.name} (${formatBytes(f.length())})",
                            if (selected) HydraColors.TealBright else HydraColors.Body,
                        ) {
                            pickedExe = f.absolutePath
                            if (title.isBlank()) title = f.parentFile?.name ?: f.nameWithoutExtension
                        }
                    }
                }
            }
            val canAdd = !pickedExe.isNullOrBlank() && title.isNotBlank()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 8.dp,
                            shape = RoundedCornerShape(8.dp),
                            enabled = canAdd,
                            onClick = {
                                val exe = pickedExe ?: return@hydraFocusable
                                scope.launch {
                                    repo.addCustomGame(title, exe).onSuccess { onDismiss() }
                                }
                            },
                        )
                        .background(if (canAdd) HydraColors.Teal else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (isEs) "Añadir a biblioteca" else "Add to Library",
                        color = if (canAdd) Color(0xFF071A16) else HydraColors.Subtle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseFileRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hydraFocusable(shape = RoundedCornerShape(7.dp), cornerRadius = 7.dp, onFocusStateChanged = { focused = it }, onClick = onClick)
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(7.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Text(label, color = tint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ScanInstalledGamesOverlay(
    repo: HydraRepository,
    isCompact: Boolean,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(true) }
    var importing by remember { mutableStateOf(false) }
    var candidates by remember { mutableStateOf<List<ScannedGameCandidate>>(emptyList()) }
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    val firstFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    BindRightStickScroll(listState)
    RequestInitialFocus(firstFocus, scanning)

    LaunchedEffect(Unit) {
        scanning = true
        repo.scanInstalledGames().onSuccess { list ->
            candidates = list
            list.forEach { selected[it.folderPath] = true }
        }
        scanning = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.94f else 0.72f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (isEs) "Escanear juegos instalados" else "Scan Installed Games", color = HydraColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                SmallActionBtn(Icons.Default.Close, "${s.close} (B)", HydraColors.Muted, focusRequester = if (scanning || candidates.isEmpty()) firstFocus else null) { onDismiss() }
            }
            when {
                scanning -> {
                    Row(modifier = Modifier.padding(vertical = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(if (isEs) "Buscando juegos nuevos en tus carpetas..." else "Scanning folders for unlinked games...", color = HydraColors.Subtle, fontSize = 12.sp)
                    }
                }
                candidates.isEmpty() -> {
                    Text(
                        if (isEs) "No se encontraron juegos nuevos sin añadir en tus carpetas de juegos." else "No new unlinked installed games found in your game folders.",
                        color = HydraColors.Subtle,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.height(215.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(candidates, key = { _, c -> c.folderPath }) { idx, cand ->
                            val chk = selected[cand.folderPath] ?: true
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        focusRequester = if (idx == 0) firstFocus else null,
                                        onFocusStateChanged = { focused = it },
                                        onClick = { selected[cand.folderPath] = !chk },
                                    )
                                    .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(
                                    checked = chk,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(checkedColor = HydraColors.Teal),
                                    modifier = Modifier.focusProperties { canFocus = false },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cand.matchedTitle, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${File(cand.executablePath).name}  •  ${formatBytes(cand.sizeBytes)}", color = HydraColors.Subtle, fontSize = 10.sp, maxLines = 1)
                                }
                                if (cand.matchedShop == "steam") {
                                    MiniBadge("STEAM", HydraColors.TealSoft, HydraColors.TealBright)
                                } else {
                                    MiniBadge(if (isEs) "LOCAL" else "CUSTOM", HydraColors.SurfaceElevated, HydraColors.Body)
                                }
                            }
                        }
                    }
                    val chosen = candidates.filter { selected[it.folderPath] ?: true }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    cornerRadius = 8.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    enabled = chosen.isNotEmpty() && !importing,
                                    onClick = {
                                        importing = true
                                        scope.launch {
                                            try {
                                                repo.importScannedGames(chosen).onSuccess { onDismiss() }
                                            } finally {
                                                importing = false
                                            }
                                        }
                                    },
                                )
                                .background(if (chosen.isNotEmpty() && !importing) HydraColors.Teal else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                if (importing) "..." else (if (isEs) "Importar (${chosen.size})" else "Import (${chosen.size})"),
                                color = if (chosen.isNotEmpty() && !importing) Color(0xFF071A16) else HydraColors.Subtle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
