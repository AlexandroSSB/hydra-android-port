package com.hydralauncher.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.ExecutableCandidate
import com.hydralauncher.android.core.GameDetails
import com.hydralauncher.android.core.GameExtras
import com.hydralauncher.android.core.GameReview
import com.hydralauncher.android.core.GameSummary
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.MovieItem
import com.hydralauncher.android.core.RepackOption
import com.hydralauncher.android.core.ScreenshotItem
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.TorrentFilesResponse
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyListFocusCoordinator
import com.hydralauncher.android.ui.input.rememberLazyRowFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URI

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameDetailsScreen(
    repo: HydraRepository,
    shop: String,
    objectId: String,
    fallbackTitle: String,
    fromRandomizer: Boolean = false,
    isCompact: Boolean,
    focusRequestToken: Int,
    openDownloadImmediately: Boolean,
    openDownloadSignal: Int,
    dismissOverlaySignal: Int,
    onOverlayActiveChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenGame: (GameSummary) -> Unit = {},
    onOpenRandomGame: (GameSummary) -> Unit = {},
    onTitleResolved: (String) -> Unit = {},
    onNavigateToDownloads: () -> Unit,
    dismissEditSignal: Pair<Int, Int> = Pair(0, 0),
    overlayTabStepSignal: Pair<Int, Int> = Pair(0, 0),
    onEditingTextChange: (Boolean) -> Unit = {},
) {
    val s = S
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val library by repo.library.collectAsState()
    val prefs by repo.prefs.collectAsState()
    val auth by repo.auth.collectAsState()
    val showNsfw = prefs["showNsfwContent"]?.jsonPrimitive?.booleanOrNull == true
    val downloadBtnFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val nsfwBackFocus = remember { FocusRequester() }

    var details by remember { mutableStateOf<GameDetails?>(null) }
    var extras by remember { mutableStateOf<GameExtras?>(null) }
    var reviews by remember { mutableStateOf<List<GameReview>>(emptyList()) }
    var reviewsTotal by remember { mutableStateOf(0L) }
    var reviewsLoading by remember { mutableStateOf(false) }
    var reviewsSort by remember { mutableStateOf("newest") }
    var hasReviewed by remember { mutableStateOf(false) }
    var reviewsTick by remember { mutableIntStateOf(0) }
    var showWriteReview by remember { mutableStateOf(false) }
    var activeTrailer by remember { mutableStateOf<MovieItem?>(null) }
    var randomLoading by remember { mutableStateOf(false) }
    var nsfwAccepted by remember(shop, objectId) { mutableStateOf(false) }
    var repacks by remember { mutableStateOf<List<RepackOption>>(emptyList()) }
    var repacksLoading by remember { mutableStateOf(true) }
    var executables by remember { mutableStateOf<List<ExecutableCandidate>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showDownloadModal by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var showInstallerOverlay by remember { mutableStateOf(false) }
    var showExePicker by remember { mutableStateOf(false) }
    var showGameOptions by remember { mutableStateOf(false) }
    var showAchievements by remember { mutableStateOf(false) }
    var galleryIndex by remember { mutableStateOf<Int?>(null) }
    var aboutExpanded by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var lastOpenDlSignal by remember { mutableIntStateOf(openDownloadSignal) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }

    val libEntry = remember(library, shop, objectId) {
        library.firstOrNull { it.shop == shop && it.objectId == objectId }
    }
    val inLibrary = libEntry != null || (details?.inLibrary == true && library.isEmpty())
    val isFav = libEntry?.favorite == true
    val effectiveDownloadStatus = libEntry?.downloadStatus ?: details?.downloadStatus
    val effectiveInstalledPath = libEntry?.installedPath ?: details?.installedPath
    val effectiveExePath = libEntry?.executablePath ?: details?.executablePath
    val effectiveFinishedStep = libEntry?.finishedStep ?: details?.finishedStep

    val nsfwGateActive = details?.isNsfw == true && !showNsfw && !nsfwAccepted
    val overlayOpen = showDownloadModal || galleryIndex != null || activeTrailer != null || showWriteReview || showGameOptions || showAchievements || showRemoveConfirm || showInstallerOverlay || showExePicker
    LaunchedEffect(overlayOpen) { onOverlayActiveChange(overlayOpen) }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            when {
                showExePicker || showInstallerOverlay -> Unit
                showAchievements -> showAchievements = false
                showGameOptions -> {
                    showGameOptions = false
                    reloadTick++
                }
                activeTrailer != null -> activeTrailer = null
                showWriteReview -> showWriteReview = false
                galleryIndex != null -> galleryIndex = null
                showRemoveConfirm -> showRemoveConfirm = false
            }
        }
    }

    BindRightStickScroll(listState, enabled = !overlayOpen)

    LaunchedEffect(shop, objectId, reloadTick) {
        loading = true
        repacksLoading = true
        loadError = null
        if (reloadTick == 0) {
            details = null
            extras = null
            reviews = emptyList()
            reviewsTotal = 0L
            hasReviewed = false
            repacks = emptyList()
            executables = emptyList()
            showDownloadModal = false
            showRemoveConfirm = false
            showInstallerOverlay = false
            showExePicker = false
            showWriteReview = false
            activeTrailer = null
            galleryIndex = null
            aboutExpanded = false
        }
        try {
            val dDef = async { repo.fetchGameDetails(shop, objectId) }
            val rDef = async { repo.fetchGameRepacks(shop, objectId) }
            val eDef = async { repo.fetchGameExtras(shop, objectId) }
            val dRes = dDef.await()
            dRes.onSuccess { d ->
                details = d
                if (d.title.isNotBlank() && d.title != fallbackTitle) {
                    onTitleResolved(d.title)
                }
                d.installedPath?.let { path ->
                    repo.scanExecutables(path).onSuccess { executables = it }
                }
            }.onFailure {
                val errPrefix = if (s.lang == AppLang.ES) "Error al cargar los detalles" else "Failed to load details"
                loadError = it.message ?: errPrefix
                repo.showToast("$errPrefix: ${it.message}")
            }
            loading = false
            rDef.await().onSuccess { repacks = it }
            repacksLoading = false
            if (openDownloadImmediately && details != null && !(details?.isNsfw == true && !showNsfw && !nsfwAccepted)) {
                showDownloadModal = true
            }
            eDef.await().onSuccess { extras = it }
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            loading = false
            repacksLoading = false
        }
    }

    LaunchedEffect(shop, objectId, reviewsSort, reviewsTick) {
        reviewsLoading = true
        repo.fetchGameReviews(shop, objectId, sortBy = reviewsSort)
            .onSuccess { page ->
                reviews = page.reviews
                reviewsTotal = page.totalCount
                hasReviewed = page.hasReviewed
            }
        reviewsLoading = false
    }

    LaunchedEffect(focusRequestToken) {
        if (!overlayOpen && details != null) {
            listState.scrollToItem(0)
        }
    }

    RequestInitialFocus(nsfwBackFocus, details?.key, nsfwGateActive, focusRequestToken, enabled = !loading && nsfwGateActive)
    RequestInitialFocus(downloadBtnFocus, details?.key, nsfwGateActive, focusRequestToken, overlayOpen, enabled = !loading && details != null && !overlayOpen && !nsfwGateActive)
    RequestInitialFocus(retryFocus, loading, details == null, focusRequestToken, enabled = !loading && details == null)

    LaunchedEffect(openDownloadSignal) {
        if (openDownloadSignal > lastOpenDlSignal) {
            lastOpenDlSignal = openDownloadSignal
            if (details != null && !nsfwGateActive) showDownloadModal = true
        }
    }

    if (loading && details == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = HydraColors.Teal, strokeWidth = 3.dp)
        }
        return
    }

    val g = details ?: run {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (s.lang == AppLang.ES) "No se pudo cargar $fallbackTitle" else "Could not load $fallbackTitle",
                    color = HydraColors.Muted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!loadError.isNullOrBlank()) {
                    Text(loadError ?: "", color = HydraColors.Subtle, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .hydraFocusable(cornerRadius = 8.dp, shape = RoundedCornerShape(8.dp), focusRequester = retryFocus, onClick = { reloadTick++ })
                            .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.Refresh, null, tint = Color(0xFF071A16), modifier = Modifier.size(16.dp))
                        Text(s.retry, color = Color(0xFF071A16), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Box(
                        modifier = Modifier
                            .hydraFocusable(cornerRadius = 8.dp, shape = RoundedCornerShape(8.dp), onClick = onBack)
                            .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) { Text(s.back, color = HydraColors.Muted, fontSize = 12.sp) }
                }
            }
        }
        return
    }

    if (nsfwGateActive) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(if (isCompact) 0.94f else 0.56f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(HydraColors.DarkBackground)
                    .border(1.dp, HydraColors.Warning.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Warning, null, tint = HydraColors.Warning, modifier = Modifier.size(20.dp))
                    Text(s.nsfwWarningTitle, color = HydraColors.Warning, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Text(s.nsfwWarningBody(g.title), color = HydraColors.Body, fontSize = 13.sp, lineHeight = 18.sp)
                MenuActionRow(Icons.AutoMirrored.Filled.ArrowBack, "${s.goBack} (B)", HydraColors.TealBright, focusRequester = nsfwBackFocus) {
                    onBack()
                }
                MenuActionRow(Icons.Default.Warning, s.showAnyway, HydraColors.Warning) {
                    nsfwAccepted = true
                    if (openDownloadImmediately) showDownloadModal = true
                }
            }
        }
        return
    }

    val cleanAbout = remember(g.description) {
        if (g.description.isBlank()) {
            ""
        } else {
            HtmlCompat.fromHtml(g.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val compactOverlay = maxWidth < 600.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .focusProperties { canFocus = !overlayOpen },
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCompact) 180.dp else 218.dp)
                        .background(HydraColors.DarkBackground),
                ) {
                    AsyncImage(
                        model = g.libraryHeroImageUrl ?: g.libraryImageUrl ?: g.coverImageUrl,
                        contentDescription = g.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0x660D0D0D),
                                    0.55f to Color(0x88121212),
                                    1.0f to HydraColors.Background,
                                ),
                            ),
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                            .hydraFocusable(cornerRadius = 8.dp, shape = RoundedCornerShape(8.dp), onClick = onBack)
                            .background(Color(0xC80D0D0D), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                        Text(s.backB, color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 14.sp)
                    }

                    if (fromRandomizer) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(14.dp)
                                .hydraFocusable(
                                    cornerRadius = 8.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    enabled = !randomLoading,
                                    onClick = {
                                        randomLoading = true
                                        scope.launch {
                                            try {
                                                repo.fetchRandomGame()
                                                    .onSuccess { onOpenRandomGame(it) }
                                                    .onFailure { repo.showToast(it.message ?: s.failedLoadCatalogue) }
                                            } finally {
                                                randomLoading = false
                                            }
                                        }
                                    },
                                )
                                .background(Color(0xD6121A18), RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(15.dp))
                            Text(
                                if (randomLoading) "..." else (if (s.lang == AppLang.ES) "Siguiente sugerencia" else "Next Suggestion"),
                                color = Color(0xFFFBBF24),
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        var logoOk by remember(g.logoImageUrl) { mutableStateOf(!g.logoImageUrl.isNullOrBlank()) }
                        if (logoOk && !g.logoImageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = g.logoImageUrl,
                                contentDescription = g.title,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomStart,
                                onError = { logoOk = false },
                                modifier = Modifier
                                    .height(if (isCompact) 48.dp else 64.dp)
                                    .fillMaxWidth(0.55f),
                            )
                        }
                        if (!logoOk) {
                            Text(g.title, color = HydraColors.Muted, fontSize = if (isCompact) 20.sp else 26.sp, lineHeight = if (isCompact) 24.sp else 30.sp, fontWeight = FontWeight.Bold)
                        }
                        val meta = buildList {
                            if (logoOk) add(g.title)
                            g.releaseDate?.takeIf { it.isNotBlank() }?.let { add(it) }
                            g.developers.firstOrNull()?.let { add(it) }
                            if (!repacksLoading && repacks.isNotEmpty()) {
                                add(
                                    if (s.lang == AppLang.ES) "${repacks.size} opción(es) de descarga"
                                    else "${repacks.size} download option(s)",
                                )
                            }
                        }.joinToString("  •  ")
                        if (meta.isNotEmpty()) {
                            Text(meta, color = HydraColors.Body, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            item(key = "actions") {
                val isPlayable = !effectiveExePath.isNullOrBlank() || effectiveFinishedStep == "play"
                val isCompletedDownload = effectiveDownloadStatus == "complete" || effectiveDownloadStatus == "seeding"
                val downloadLabel = when {
                    repacksLoading -> "${s.download}..."
                    repacks.isNotEmpty() -> "${s.download} (${repacks.size})"
                    else -> s.downloadOptions
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Desktop Hydra parity: primary hero button is Play when executable is bound,
                    // else the finished download step (Install / Extract / Select .exe),
                    // else Download / Open download options.
                    when {
                        isPlayable -> {
                            Row(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        focusRequester = downloadBtnFocus,
                                        onClick = {
                                            repo.recordGameLaunch(g.shop, g.objectId)
                                            if (!StorageHelper.launchGameInDroidDeck(
                                                    ctx, effectiveExePath, g.objectId,
                                                    shop = g.shop, objectId = g.objectId, title = g.title,
                                                )) {
                                                repo.showToast(s.toastDroidDeckNotInstalled)
                                            }
                                        },
                                    )
                                    .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF071A16), modifier = Modifier.size(19.dp))
                                Text(
                                    text = s.dt("game_details.play", "Play", "Jugar"),
                                    color = Color(0xFF071A16),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                            if (g.shop != "custom") {
                                ActionPillButton(Icons.Default.Download, downloadLabel, HydraColors.Muted) {
                                    showDownloadModal = true
                                }
                            }
                        }
                        isCompletedDownload && effectiveFinishedStep == "install" -> {
                            val directReady = remember { StorageHelper.supportsDroidDeckDirectInstaller(ctx) }
                            val setupExe = libEntry?.installerPath ?: details?.installerPath
                            Row(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        focusRequester = downloadBtnFocus,
                                        onClick = {
                                            if (directReady && !setupExe.isNullOrBlank()) {
                                                repo.launchOneTapInstaller(ctx, g.shop, g.objectId, g.title, setupExe)
                                            } else {
                                                showInstallerOverlay = true
                                            }
                                        },
                                    )
                                    .background(HydraColors.Warning, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.Build, null, tint = Color(0xFF141108), modifier = Modifier.size(18.dp))
                                Text(s.installSetupBtn, color = Color(0xFF141108), fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 15.sp)
                            }
                            ActionPillButton(Icons.AutoMirrored.Filled.InsertDriveFile, s.selectExeBtn, HydraColors.Muted) {
                                showExePicker = true
                            }
                            if (g.shop != "custom") {
                                ActionPillButton(Icons.Default.Download, downloadLabel, HydraColors.Muted) {
                                    showDownloadModal = true
                                }
                            }
                        }
                        isCompletedDownload && effectiveFinishedStep == "extract" -> {
                            Row(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        focusRequester = downloadBtnFocus,
                                        onClick = { scope.launch { repo.extractDownload(g.shop, g.objectId) } },
                                    )
                                    .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.Unarchive, null, tint = Color(0xFF071A16), modifier = Modifier.size(18.dp))
                                Text(s.extractArchive, color = Color(0xFF071A16), fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 15.sp)
                            }
                            if (g.shop != "custom") {
                                ActionPillButton(Icons.Default.Download, downloadLabel, HydraColors.Muted) {
                                    showDownloadModal = true
                                }
                            }
                        }
                        isCompletedDownload && effectiveFinishedStep == "extract_rar" -> {
                            Row(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        focusRequester = downloadBtnFocus,
                                        onClick = {
                                            if (!StorageHelper.openFolderInFileManager(ctx, effectiveInstalledPath.orEmpty())) {
                                                repo.showToast(
                                                    if (s.lang == AppLang.ES) "Instala ZArchiver para extraer archivos RAR"
                                                    else "Install ZArchiver to extract RAR archives",
                                                )
                                            }
                                        },
                                    )
                                    .background(HydraColors.Warning, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.FolderOpen, null, tint = Color(0xFF141108), modifier = Modifier.size(18.dp))
                                Text(s.openZArchiverBtn, color = Color(0xFF141108), fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 15.sp)
                            }
                            if (g.shop != "custom") {
                                ActionPillButton(Icons.Default.Download, downloadLabel, HydraColors.Muted) {
                                    showDownloadModal = true
                                }
                            }
                        }
                        isCompletedDownload -> {
                            Row(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        focusRequester = downloadBtnFocus,
                                        onClick = { showExePicker = true },
                                    )
                                    .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = Color(0xFF071A16), modifier = Modifier.size(18.dp))
                                Text(s.selectExeBtn, color = Color(0xFF071A16), fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 15.sp)
                            }
                            if (g.shop != "custom") {
                                ActionPillButton(Icons.Default.Download, downloadLabel, HydraColors.Muted) {
                                    showDownloadModal = true
                                }
                            }
                        }
                        else -> {
                            Row(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        focusRequester = downloadBtnFocus,
                                        onClick = { showDownloadModal = true },
                                    )
                                    .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.Download, null, tint = Color(0xFF071A16), modifier = Modifier.size(18.dp))
                                Text(
                                    text = downloadLabel,
                                    color = Color(0xFF071A16),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    lineHeight = 15.sp,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(8.dp),
                                cornerRadius = 8.dp,
                                onClick = {
                                    scope.launch {
                                        if (inLibrary) {
                                            val hasDl = !effectiveDownloadStatus.isNullOrEmpty() && effectiveDownloadStatus != "removed"
                                            if (hasDl) {
                                                showRemoveConfirm = true
                                            } else {
                                                repo.removeFromLibrary(g.shop, g.objectId, false)
                                                details = g.copy(inLibrary = false, installedPath = null, downloadStatus = null, executablePath = null)
                                            }
                                        } else {
                                            repo.addToLibrary(g).onSuccess { details = g.copy(inLibrary = true) }
                                        }
                                    }
                                },
                            )
                            .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            if (inLibrary) Icons.Default.BookmarkAdded else Icons.Default.BookmarkAdd,
                            null,
                            tint = if (inLibrary) HydraColors.TealBright else HydraColors.Muted,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(if (inLibrary) s.inLibrary else s.addToLibrary, color = HydraColors.Muted, fontSize = 13.sp, lineHeight = 15.sp)
                    }

                    if (inLibrary) {
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    onClick = { scope.launch { repo.toggleFavorite(g.shop, g.objectId) } },
                                )
                                .background(if (isFav) HydraColors.TealFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                null,
                                tint = if (isFav) HydraColors.TealBright else HydraColors.Muted,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                if (isFav) (if (s.lang == AppLang.ES) "Favorito" else "Favorited") else (if (s.lang == AppLang.ES) "Favorito" else "Favorite"),
                                color = if (isFav) HydraColors.TealBright else HydraColors.Muted,
                                fontSize = 13.sp,
                                lineHeight = 15.sp,
                            )
                        }
                        if (libEntry != null) {
                            ActionPillButton(Icons.Default.Settings, s.options, HydraColors.Muted) {
                                showGameOptions = true
                            }
                        }
                    }

                    if (g.shop != "custom") {
                        ActionPillButton(
                            Icons.Default.EmojiEvents,
                            s.dt("achievement.all_achievements", "Achievements", "Logros"),
                            Color(0xFFFBBF24),
                        ) {
                            showAchievements = true
                        }
                    }
                }
            }

            val droidDeckFolderPath = effectiveInstalledPath?.takeIf { it.isNotBlank() }
                ?: effectiveExePath?.takeIf { it.isNotBlank() }?.let { File(it).parent }
            if (!droidDeckFolderPath.isNullOrEmpty() && (effectiveDownloadStatus == "complete" || effectiveDownloadStatus == "seeding" || !effectiveExePath.isNullOrBlank())) {
                item(key = "droiddeck_folder") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(HydraColors.Surface)
                            .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.FolderOpen, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
                            Text(s.droidDeckFolderTitle, color = HydraColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (!effectiveExePath.isNullOrBlank()) {
                                MiniBadge("${s.boundPrefix} ${File(effectiveExePath).name}", HydraColors.TealSoft, HydraColors.TealBright)
                            }
                        }
                        Text(droidDeckFolderPath, color = HydraColors.Body, fontSize = 11.sp, lineHeight = 15.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallActionBtn(Icons.Default.PlayArrow, s.dt("game_details.play", "Play", "Jugar"), HydraColors.TealBright) {
                                repo.recordGameLaunch(g.shop, g.objectId)
                                if (!StorageHelper.launchGameInDroidDeck(
                                        ctx, effectiveExePath, g.objectId,
                                        shop = g.shop, objectId = g.objectId, title = g.title,
                                    )) {
                                    repo.showToast(s.toastDroidDeckNotInstalled)
                                }
                            }
                            if (effectiveFinishedStep == "install") {
                                SmallActionBtn(Icons.Default.Build, s.installRepackTitle, HydraColors.Warning) {
                                    showInstallerOverlay = true
                                }
                            }
                            SmallActionBtn(Icons.AutoMirrored.Filled.InsertDriveFile, s.changeExe) {
                                showExePicker = true
                            }
                            SmallActionBtn(Icons.Default.ContentCopy, if (s.lang == AppLang.ES) "Copiar ruta" else "Copy Path") {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Hydra Game Path", droidDeckFolderPath))
                                repo.showToast(s.toastCopied(droidDeckFolderPath), log = false)
                            }
                            SmallActionBtn(Icons.Default.Refresh, if (s.lang == AppLang.ES) "Buscar .exe" else "Rescan .exe") {
                                scope.launch {
                                    repo.scanExecutables(droidDeckFolderPath).onSuccess {
                                        executables = it
                                        repo.showToast(s.exesFoundFmt(it.size), log = false)
                                    }
                                }
                            }
                        }
                        if (executables.isNotEmpty()) {
                            Text(s.detectedExesHint, color = HydraColors.Subtle, fontSize = 11.sp)
                            executables.take(6).forEach { exe ->
                                var exeFocused by remember { mutableStateOf(false) }
                                val isBound = exe.absolutePath == effectiveExePath
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(6.dp),
                                            cornerRadius = 6.dp,
                                            scaleOnFocus = 1.015f,
                                            onFocusStateChanged = { exeFocused = it },
                                            onClick = {
                                                scope.launch {
                                                    repo.setGameExecutable(g.shop, g.objectId, exe.absolutePath, g.title)
                                                }
                                            },
                                        )
                                        .background(
                                            when {
                                                isBound -> HydraColors.TealSoft
                                                exeFocused -> HydraColors.SurfaceFocused
                                                else -> HydraColors.SurfaceElevated
                                            },
                                            RoundedCornerShape(6.dp),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = (if (isBound) "✓ " else if (exe.recommended) "★ " else "• ") + "${exe.relativePath} (${formatBytes(exe.sizeBytes)})",
                                        color = if (isBound || exe.recommended) HydraColors.TealBright else HydraColors.Body,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (exeFocused) {
                                        Text(
                                            if (isBound) (if (s.lang == AppLang.ES) "Vinculado" else "Bound") else s.aBind,
                                            color = HydraColors.TealBright,
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (g.genres.isNotEmpty()) {
                item(key = "genres") {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        g.genres.distinct().forEach { genre ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(HydraColors.Surface)
                                    .border(1.dp, HydraColors.Border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(s.localizeGenre(genre), color = HydraColors.Body, fontSize = 11.sp, lineHeight = 13.sp)
                            }
                        }
                    }
                }
            }

            if (!effectiveExePath.isNullOrBlank()) {
                item(key = "dd_ready_strip") {
                    val isEs = s.lang == AppLang.ES
                    val ddInfo by produceState<com.hydralauncher.android.core.DroidDeckGameInfo?>(null, effectiveExePath) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.hydralauncher.android.core.DroidDeckBridge.getGameInfo(
                                ctx,
                                folder = File(effectiveExePath).parent,
                                shop = g.shop,
                                objectId = g.objectId,
                            )
                        }
                    }
                    val playMins = ((libEntry?.playTimeMs ?: 0L) / 60_000L)
                    val playText = when {
                        playMins <= 0L -> if (isEs) "Sin jugar" else "Not played"
                        playMins < 60L -> "${playMins}m"
                        else -> "${playMins / 60L}h ${playMins % 60L}m"
                    }
                    val parts = buildList {
                        add(File(effectiveExePath).name)
                        ddInfo?.protonId?.takeIf { it.isNotBlank() }?.let { add(it) }
                        extras?.protonDb?.tier?.takeIf { it.isNotBlank() }?.let { add("ProtonDB: ${it.replaceFirstChar(Char::uppercase)}") }
                        if (g.controllerSupport == "full") add(if (isEs) "Mando total" else "Full Controller")
                        add(playText)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(HydraColors.TealSoft)
                            .border(1.dp, HydraColors.Teal.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.SportsEsports, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (isEs) "Listo para DroidDeck" else "DroidDeck Ready",
                                color = HydraColors.TealBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                parts.joinToString("  •  "),
                                color = HydraColors.Body,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item(key = "stats_compat") {
                GameStatsAndCompatCard(game = g, protonDb = extras?.protonDb)
            }

            if (extras?.hltb?.isNotEmpty() == true) {
                item(key = "hltb") {
                    HowLongToBeatCard(entries = extras?.hltb.orEmpty())
                }
            }

            if (cleanAbout.isNotBlank()) {
                item(key = "about") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                            .hydraFocusable(
                                shape = RoundedCornerShape(10.dp),
                                cornerRadius = 10.dp,
                                scaleOnFocus = 1.01f,
                                onClick = { aboutExpanded = !aboutExpanded },
                            )
                            .background(HydraColors.Surface, RoundedCornerShape(10.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.aboutGame, color = HydraColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            if (cleanAbout.length > 180) {
                                Text(
                                    if (aboutExpanded) {
                                        if (s.lang == AppLang.ES) "Menos (A)" else "Less (A)"
                                    } else {
                                        if (s.lang == AppLang.ES) "Más (A)" else "More (A)"
                                    },
                                    color = HydraColors.TealBright,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                        Text(
                            text = cleanAbout,
                            color = HydraColors.Body,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            maxLines = if (aboutExpanded) 40 else 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            item(key = "specs_langs") {
                SpecsAndLanguagesCard(game = g)
            }

            if (g.movies.isNotEmpty() || g.screenshots.isNotEmpty()) {
                item(key = "screenshots") {
                    Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (g.movies.isNotEmpty()) {
                                if (s.lang == AppLang.ES) "Tráilers y capturas (A pantalla completa)" else "Trailers & Screenshots (A fullscreen)"
                            } else {
                                if (s.lang == AppLang.ES) "${s.screenshots} (A pantalla completa)" else "${s.screenshots} (A to view fullscreen)"
                            },
                            color = HydraColors.Muted,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 18.dp),
                        )
                        val mediaRowState = rememberLazyListState()
                        val mediaRowCoord = rememberLazyRowFocusCoordinator(mediaRowState)
                        val totalMedia = g.movies.size + g.screenshots.size
                        LazyRow(
                            state = mediaRowState,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(g.movies, key = { idx, m -> "mov:${m.id}:$idx" }) { mIdx, movie ->
                                Box(
                                    modifier = Modifier
                                        .width(if (isCompact) 210.dp else 250.dp)
                                        .aspectRatio(16f / 9f)
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(8.dp),
                                            cornerRadius = 8.dp,
                                            scaleOnFocus = 1.035f,
                                            focusRequester = mediaRowCoord.requesterFor(mIdx),
                                            onLeftRight = { d -> mediaRowCoord.handleHorizontal(mIdx, d, totalMedia) },
                                            onClick = { activeTrailer = movie },
                                        )
                                        .background(HydraColors.Surface),
                                ) {
                                    AsyncImage(
                                        model = movie.thumbnail,
                                        contentDescription = movie.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0x55000000)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xCC0D0D12))
                                                .border(1.5.dp, HydraColors.TealBright, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Default.PlayArrow, null, tint = HydraColors.TealBright, modifier = Modifier.size(24.dp))
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xCC0A0A0D))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            movie.name.ifBlank { if (s.lang == AppLang.ES) "TRÁILER" else "TRAILER" },
                                            color = HydraColors.Muted,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            itemsIndexed(g.screenshots, key = { idx, sc -> "sc:${sc.thumbnail}:$idx" }) { idx, sc ->
                                val mediaIdx = g.movies.size + idx
                                Box(
                                    modifier = Modifier
                                        .width(if (isCompact) 210.dp else 250.dp)
                                        .aspectRatio(16f / 9f)
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(8.dp),
                                            cornerRadius = 8.dp,
                                            scaleOnFocus = 1.035f,
                                            focusRequester = mediaRowCoord.requesterFor(mediaIdx),
                                            onLeftRight = { d -> mediaRowCoord.handleHorizontal(mediaIdx, d, totalMedia) },
                                            onClick = { galleryIndex = idx },
                                        )
                                        .background(HydraColors.Surface),
                                ) {
                                    AsyncImage(
                                        model = sc.thumbnail,
                                        contentDescription = "Screenshot ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (extras?.similar?.isNotEmpty() == true) {
                item(key = "similar") {
                    SimilarGamesRow(
                        games = extras?.similar.orEmpty(),
                        isCompact = isCompact,
                        onOpenGame = onOpenGame,
                    )
                }
            }

            item(key = "reviews") {
                ReviewsSection(
                    repo = repo,
                    shop = g.shop,
                    objectId = g.objectId,
                    reviews = reviews,
                    totalCount = reviewsTotal,
                    loading = reviewsLoading,
                    sortBy = reviewsSort,
                    loggedIn = auth.loggedIn,
                    hasReviewed = hasReviewed,
                    currentUsername = auth.displayName ?: auth.username,
                    onChangeSort = { reviewsSort = it },
                    onOpenWriteReview = { showWriteReview = true },
                    onRefresh = { reviewsTick++ },
                )
            }
        }

        if (showRemoveConfirm) {
            val keepFocus = remember { FocusRequester() }
            RequestInitialFocus(keepFocus, g.key)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xD2060608))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (compactOverlay) 0.92f else 0.56f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(HydraColors.DarkBackground)
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(s.removeFromLibraryConfirm(g.title), color = HydraColors.Warning, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                    Text(s.removeConfirmBody(g.title), color = HydraColors.Body, fontSize = 12.sp, lineHeight = 16.sp)
                    MenuActionRow(Icons.Default.Delete, s.confirmRemoveLibrary, HydraColors.Warning) {
                        scope.launch {
                            repo.removeFromLibrary(g.shop, g.objectId, false)
                            details = g.copy(inLibrary = false, installedPath = null, downloadStatus = null, executablePath = null)
                            executables = emptyList()
                            showRemoveConfirm = false
                        }
                    }
                    MenuActionRow(Icons.Default.Close, s.cancelB, HydraColors.Muted, focusRequester = keepFocus) {
                        showRemoveConfirm = false
                    }
                }
            }
        }

        if (showInstallerOverlay) {
            RepackInstallerOverlay(
                repo = repo,
                shop = g.shop,
                objectId = g.objectId,
                title = g.title,
                isCompact = compactOverlay,
                dismissOverlaySignal = dismissOverlaySignal,
                onExecutableBound = { path ->
                    details = details?.copy(executablePath = path, finishedStep = if (path != null) "play" else "install")
                },
                onDismiss = { showInstallerOverlay = false },
            )
        }

        if (showExePicker) {
            ExecutablePickerOverlay(
                repo = repo,
                shop = g.shop,
                objectId = g.objectId,
                title = g.title,
                initialFolder = effectiveInstalledPath,
                currentExecutable = effectiveExePath,
                initialCandidates = executables,
                isCompact = compactOverlay,
                dismissOverlaySignal = dismissOverlaySignal,
                onBound = { path ->
                    showExePicker = false
                    details = details?.copy(executablePath = path, finishedStep = if (path != null) "play" else "select_executable")
                },
                onDismiss = { showExePicker = false },
            )
        }

        if (showDownloadModal) {
            DownloadOptionsOverlay(
                repo = repo,
                game = g,
                repacks = repacks,
                repacksLoading = repacksLoading,
                isCompact = compactOverlay,
                dismissOverlaySignal = dismissOverlaySignal,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onDismiss = { showDownloadModal = false },
                onStarted = {
                    showDownloadModal = false
                    onNavigateToDownloads()
                },
            )
        }

        val gIdx = galleryIndex
        if (gIdx != null && g.screenshots.isNotEmpty()) {
            ScreenshotViewerOverlay(
                screenshots = g.screenshots,
                initialIndex = gIdx,
                onDismiss = { galleryIndex = null },
            )
        }

        val trailer = activeTrailer
        if (trailer != null) {
            TrailerPlayerOverlay(
                movie = trailer,
                onDismiss = { activeTrailer = null },
            )
        }

        if (showWriteReview) {
            WriteReviewOverlay(
                repo = repo,
                shop = g.shop,
                objectId = g.objectId,
                gameTitle = g.title,
                isCompact = compactOverlay,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onSubmitted = {
                    showWriteReview = false
                    reviewsTick++
                },
                onDismiss = { showWriteReview = false },
            )
        }

        if (showGameOptions && libEntry != null) {
            GameOptionsOverlay(
                repo = repo,
                game = libEntry,
                isCompact = compactOverlay,
                dismissEditSignal = dismissEditSignal,
                tabStepSignal = overlayTabStepSignal,
                onEditingTextChange = onEditingTextChange,
                onDismiss = {
                    showGameOptions = false
                    reloadTick++
                },
            )
        }

        if (showAchievements) {
            AchievementsOverlay(
                repo = repo,
                shop = g.shop,
                objectId = g.objectId,
                gameTitle = g.title,
                isCompact = compactOverlay,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onDismiss = { showAchievements = false },
            )
        }
    }
}

@Composable
private fun ActionPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(8.dp),
                cornerRadius = 8.dp,
                onClick = onClick,
            )
            .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = if (tint == HydraColors.Warning) HydraColors.Warning else HydraColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun ScreenshotViewerOverlay(
    screenshots: List<ScreenshotItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    var index by remember { mutableIntStateOf(initialIndex.coerceIn(0, screenshots.lastIndex)) }
    var imgLoading by remember { mutableStateOf(true) }
    var imgError by remember { mutableStateOf(false) }
    val closeFocus = remember { FocusRequester() }
    RequestInitialFocus(closeFocus, Unit)

    LaunchedEffect(index) {
        imgLoading = true
        imgError = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF208080A))
            .onPreviewKeyEvent { event ->
                val kc = event.nativeKeyEvent.keyCode
                if (event.type == KeyEventType.KeyDown) {
                    when (kc) {
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_BUTTON_L1 -> {
                            if (screenshots.size > 1 && event.nativeKeyEvent.repeatCount == 0) {
                                index = (index - 1 + screenshots.size) % screenshots.size
                            }
                            screenshots.size > 1
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_R1 -> {
                            if (screenshots.size > 1 && event.nativeKeyEvent.repeatCount == 0) {
                                index = (index + 1) % screenshots.size
                            }
                            screenshots.size > 1
                        }
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                            if (event.nativeKeyEvent.repeatCount == 0) onDismiss()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .padding(18.dp),
    ) {
        AsyncImage(
            model = screenshots[index].full,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onLoading = {
                imgLoading = true
                imgError = false
            },
            onSuccess = {
                imgLoading = false
                imgError = false
            },
            onError = {
                imgLoading = false
                imgError = true
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 38.dp),
        )
        if (imgLoading) {
            CircularProgressIndicator(
                color = HydraColors.Teal,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (imgError) {
            Text(
                if (S.lang == AppLang.ES) "No se pudo cargar la captura" else "Could not load screenshot",
                color = HydraColors.Subtle,
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (screenshots.size > 1) {
                    "${S.screenshots} ${index + 1} / ${screenshots.size}  •  D-pad / LB-RB"
                } else {
                    "${S.screenshots} 1 / 1"
                },
                color = HydraColors.Body,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .hydraFocusable(cornerRadius = 8.dp, shape = RoundedCornerShape(8.dp), focusRequester = closeFocus, onClick = onDismiss)
                    .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Default.Close, null, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                Text("${S.close} (B)", color = HydraColors.Muted, fontSize = 11.sp, lineHeight = 13.sp)
            }
        }
        if (screenshots.size > 1) {
            Row(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SmallActionBtn(Icons.Default.ChevronLeft, if (S.lang == AppLang.ES) "Ant." else "Prev") {
                    index = (index - 1 + screenshots.size) % screenshots.size
                }
                SmallActionBtn(Icons.Default.ChevronRight, if (S.lang == AppLang.ES) "Sig." else "Next") {
                    index = (index + 1) % screenshots.size
                }
            }
        }
    }
}

/**
 * Desktop-parity 3-stage Download Modal:
 * 1. Choose Release / Repack (search, sort, source/provider filter, availability orbs, quick default provider bar)
 * 2. Download Settings (provider radio list w/ status dots + Set Default, Select Files for Torrent/TorBox/RD, destination folder + space check, auto-extract/delete checkboxes, Start vs Add to Queue)
 * 3. Select Files (file checkboxes + Select All / None / Skip Optional)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadOptionsOverlay(
    repo: HydraRepository,
    game: GameDetails,
    repacks: List<RepackOption>,
    repacksLoading: Boolean,
    isCompact: Boolean,
    dismissOverlaySignal: Int,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onStarted: () -> Unit,
) {
    val s = S
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by repo.prefs.collectAsState()
    val downloadsState by repo.downloads.collectAsState()
    val providerOptions = remember(s.lang) { preferredDownloaderOptions(s) }
    val repacksListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val filesListState = rememberLazyListState()
    val repacksCoord = rememberLazyListFocusCoordinator(repacksListState)
    val filesCoord = rememberLazyListFocusCoordinator(filesListState)

    val firstRepackFocus = repacksCoord.requesterFor(0)
    val allFilterFocus = remember { FocusRequester() }
    val settingsFirstFocus = remember { FocusRequester() }
    val pickFilesFocus = filesCoord.requesterFor(0)
    val closeFocus = remember { FocusRequester() }

    val preferredDownloader = prefs["preferredDownloader"]?.jsonPrimitive?.intOrNull
    val defaultPath = prefs["downloadsPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: StorageHelper.defaultDownloadDir()
    val defaultExtract = prefs["extractFilesByDefault"]?.jsonPrimitive?.booleanOrNull ?: true
    val defaultDelete = prefs["deleteArchiveFilesAfterExtractionByDefault"]?.jsonPrimitive?.booleanOrNull ?: true
    val hasActiveDownload = downloadsState.active != null
    val roots = remember { StorageHelper.storageRoots(ctx) }
    val savedDirs = remember(prefs, roots) { repo.savedDownloadPaths(roots) }

    LaunchedEffect(game.key) {
        repo.clearNewDownloadOptions(game.shop, game.objectId)
    }

    var filterText by remember { mutableStateOf("") }
    var dlFilter by remember { mutableStateOf("all") }
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableIntStateOf(0) }
    val sortLabels = remember(s.lang) {
        if (s.lang == AppLang.ES) listOf(s.sortDateNewest, s.sortSizeSmall, s.sortSizeLarge, "Orden: Fuente")
        else listOf(s.sortDateNewest, s.sortSizeSmall, s.sortSizeLarge, "Sort: Source")
    }

    var hosterResults by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var selectedRepack by remember { mutableStateOf<RepackOption?>(null) }
    var selectedDownloaderId by remember { mutableStateOf<Int?>(null) }
    var chosenPath by remember { mutableStateOf(defaultPath) }
    var autoExtract by remember { mutableStateOf(defaultExtract) }
    var deleteArchives by remember { mutableStateOf(defaultDelete) }
    var freeBytes by remember { mutableStateOf(StorageHelper.statPath(defaultPath)?.first ?: 0L) }

    var torrentFiles by remember { mutableStateOf<TorrentFilesResponse?>(null) }
    var inspecting by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }
    val selectedIndices = remember { mutableStateMapOf<Long, Boolean>() }

    // Fetch live VikingFile/hoster availability async once repacks load.
    LaunchedEffect(repacks) {
        val urls = repacks.flatMap { it.uris }
            .filter { uriHostMatches(it, "vikingfile.com", "vik1ngfile.site") }
            .distinct()
            .take(50)
        if (urls.isNotEmpty()) {
            repo.checkHosterAvailability(urls).onSuccess { res ->
                if (res.isNotEmpty()) hosterResults = res
            }
        }
    }

    LaunchedEffect(chosenPath) {
        freeBytes = StorageHelper.statPath(chosenPath)?.first ?: 0L
    }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            when {
                torrentFiles != null -> torrentFiles = null
                selectedRepack != null -> selectedRepack = null
                else -> onDismiss()
            }
        }
    }

    fun openSettingsFor(repack: RepackOption) {
        selectedRepack = repack
        val avail = repack.downloaders.filter { it.available && !it.notConfigured }
        val picked = avail.firstOrNull { it.id == preferredDownloader }
            ?: avail.firstOrNull { it.linked }
            ?: avail.firstOrNull()
        selectedDownloaderId = picked?.id
        chosenPath = defaultPath
        autoExtract = defaultExtract
        deleteArchives = defaultDelete
        torrentFiles = null
    }

    fun effectiveAvailability(r: RepackOption): String {
        if (hosterResults.isEmpty()) return r.availability
        val relevant = r.uris.filter { it in hosterResults }
        if (relevant.isEmpty()) return r.availability
        val online = relevant.count { hosterResults[it] == true }
        return when {
            online == 0 -> "offline"
            online == relevant.size -> r.availability
            else -> "partial"
        }
    }

    val distinctSources = remember(repacks) {
        repacks.map { it.sourceId.ifEmpty { it.sourceName } to it.sourceName.ifEmpty { "Source" } }
            .distinctBy { it.first }
    }

    val filteredRepacks = remember(repacks, dlFilter, sourceFilter, filterText, sortMode) {
        val term = filterText.trim().lowercase()
        val list = repacks.filter { r ->
            val matchText = term.isEmpty() || r.title.lowercase().contains(term) || r.sourceName.lowercase().contains(term)
            val matchSrc = sourceFilter == null || (r.sourceId.ifEmpty { r.sourceName } == sourceFilter)
            val matchDl = when (dlFilter) {
                "debrid" -> r.downloaders.any { it.linked }
                "torrent" -> r.downloaders.any { it.id == 1 }
                "hosters" -> r.downloaders.any { it.id in listOf(2, 3, 4, 5, 9, 10, 11, 14, 16) }
                else -> true
            }
            matchText && matchSrc && matchDl
        }
        when (sortMode) {
            1 -> list.sortedBy { if (it.fileSizeBytes > 0L) it.fileSizeBytes else Long.MAX_VALUE }
            2 -> list.sortedByDescending { it.fileSizeBytes }
            3 -> list.sortedBy { it.sourceName.lowercase() }
            else -> list.sortedByDescending { it.uploadDate }
        }
    }

    val activeScroll = when {
        torrentFiles != null -> filesListState
        selectedRepack != null -> settingsListState
        else -> repacksListState
    }
    BindRightStickScroll(activeScroll)

    RequestInitialFocus(firstRepackFocus, selectedRepack == null, torrentFiles == null, filteredRepacks.isNotEmpty(), enabled = selectedRepack == null && torrentFiles == null && filteredRepacks.isNotEmpty())
    RequestInitialFocus(allFilterFocus, selectedRepack == null, filteredRepacks.isEmpty(), repacks.isNotEmpty(), enabled = selectedRepack == null && filteredRepacks.isEmpty() && repacks.isNotEmpty() && torrentFiles == null)
    RequestInitialFocus(closeFocus, repacks.isEmpty(), repacksLoading, enabled = selectedRepack == null && repacks.isEmpty() && !repacksLoading && torrentFiles == null)
    RequestInitialFocus(settingsFirstFocus, selectedRepack?.id, torrentFiles == null, enabled = selectedRepack != null && torrentFiles == null)
    RequestInitialFocus(pickFilesFocus, torrentFiles != null, enabled = torrentFiles != null)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .padding(horizontal = if (isCompact) 12.dp else 24.dp, vertical = 12.dp),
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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        when {
                            torrentFiles != null -> s.selectFilesTitle
                            selectedRepack != null -> s.downloadSettingsTitle
                            else -> s.downloadOptionsTitle
                        },
                        color = HydraColors.Muted,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(game.title, color = HydraColors.Subtle, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(cornerRadius = 8.dp, shape = RoundedCornerShape(8.dp), focusRequester = closeFocus, onClick = onDismiss)
                        .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                        .padding(6.dp),
                ) {
                    Icon(Icons.Default.Close, s.close, tint = HydraColors.Muted, modifier = Modifier.size(18.dp))
                }
            }

            val tf = torrentFiles
            val sRepack = selectedRepack

            if (tf != null && sRepack != null) {
                // ---- STEP 3: File Selection (Torrent, TorBox, Real-Debrid) ----
                val chosenCount = tf.files.count { selectedIndices[it.index] ?: true }
                val chosenBytes = tf.files.filter { selectedIndices[it.index] ?: true }.sumOf { it.size }
                val optionalRegex = remember { Regex("(fg-optional|selective-|bonus|soundtrack|ost|language|spanish|french|german|italian|polish|portuguese|russian|japanese|chinese|korean)", RegexOption.IGNORE_CASE) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (freeBytes > 0L) {
                            s.filesSelectedSummary(chosenCount, tf.files.size, formatBytes(chosenBytes), formatBytes(freeBytes))
                        } else {
                            "$chosenCount/${tf.files.size}  •  ${formatBytes(chosenBytes)}"
                        },
                        color = if (freeBytes > 0L && chosenBytes > freeBytes) HydraColors.Error else HydraColors.Body,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SmallChipBtn(s.all, HydraColors.TealBright) { tf.files.forEach { selectedIndices[it.index] = true } }
                        SmallChipBtn(s.skipOptional, HydraColors.Warning) {
                            tf.files.forEach { f ->
                                selectedIndices[f.index] = !optionalRegex.containsMatchIn(f.path)
                            }
                        }
                        SmallChipBtn(s.none, HydraColors.Subtle) { tf.files.forEach { selectedIndices[it.index] = false } }
                    }
                }
                LazyColumn(
                    state = filesListState,
                    modifier = Modifier.weight(1f, fill = false).height(205.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(tf.files, key = { _, f -> f.index }) { idx, f ->
                        val checked = selectedIndices[f.index] ?: true
                        var rowFocused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hydraFocusable(
                                    shape = RoundedCornerShape(6.dp),
                                    cornerRadius = 6.dp,
                                    scaleOnFocus = 1.015f,
                                    focusRequester = filesCoord.requesterFor(idx),
                                    onUpDown = { d ->
                                        when {
                                            d < 0 && idx > 0 -> filesCoord.moveTo(idx - 1, tf.files.size)
                                            d > 0 && idx + 1 < tf.files.size -> filesCoord.moveTo(idx + 1, tf.files.size)
                                            else -> false
                                        }
                                    },
                                    onFocusStateChanged = { rowFocused = it },
                                    onClick = { selectedIndices[f.index] = !checked },
                                )
                                .background(if (rowFocused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(checkedColor = HydraColors.Teal),
                                modifier = Modifier.focusProperties { canFocus = false },
                            )
                            Text(f.path, color = HydraColors.Muted, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.weight(1f).padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatBytes(f.size), color = HydraColors.Subtle, fontSize = 11.sp, lineHeight = 13.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallActionBtn(Icons.AutoMirrored.Filled.ArrowBack, s.backB) { torrentFiles = null }
                    val canStart = chosenCount > 0 && !starting && sRepack.uris.isNotEmpty()
                    val dlId = selectedDownloaderId ?: 1
                    val startLabel = if (hasActiveDownload) s.queueSelected else s.startSelected
                    Box(
                        modifier = Modifier
                            .hydraFocusable(
                                cornerRadius = 8.dp,
                                shape = RoundedCornerShape(8.dp),
                                enabled = canStart,
                                focusRequester = if (tf.files.isEmpty()) pickFilesFocus else null,
                                onClick = {
                                    val chosen = tf.files.filter { selectedIndices[it.index] ?: true }
                                    val magnet = sRepack.uris.firstOrNull { it.startsWith("magnet:") } ?: sRepack.uris.firstOrNull()
                                    if (chosen.isEmpty() || magnet.isNullOrEmpty()) return@hydraFocusable
                                    starting = true
                                    scope.launch {
                                        try {
                                            repo.startDownload(
                                                shop = game.shop,
                                                objectId = game.objectId,
                                                title = game.title,
                                                uri = magnet,
                                                downloaderId = dlId,
                                                downloadPath = chosenPath,
                                                fileSize = sRepack.fileSize,
                                                coverImageUrl = game.libraryImageUrl ?: game.coverImageUrl,
                                                iconUrl = game.iconUrl,
                                                heroUrl = game.libraryHeroImageUrl,
                                                fileIndices = chosen.map { it.index },
                                                selectedFilesSize = chosen.sumOf { it.size },
                                                autoExtract = autoExtract,
                                                deleteArchive = deleteArchives,
                                                queueOnly = hasActiveDownload,
                                                downloadSourceName = sRepack.sourceName,
                                            ).onSuccess { onStarted() }
                                        } finally {
                                            starting = false
                                        }
                                    }
                                },
                            )
                            .background(if (canStart) HydraColors.Teal else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Check, null, tint = if (canStart) Color(0xFF071A16) else HydraColors.Subtle, modifier = Modifier.size(16.dp))
                            Text(if (chosenCount == 0) s.selectFilesFirst else startLabel, color = if (canStart) Color(0xFF071A16) else HydraColors.Subtle, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            } else if (sRepack != null) {
                // ---- STEP 2: Desktop Download Settings ----
                val selectedDl = sRepack.downloaders.firstOrNull { it.id == selectedDownloaderId }
                val magnet = sRepack.uris.firstOrNull { it.startsWith("magnet:") }
                val insufficientSpace = freeBytes > 0L && sRepack.fileSizeBytes > 0L && freeBytes < (sRepack.fileSizeBytes + 512L * 1024 * 1024)

                LazyColumn(
                    state = settingsListState,
                    modifier = Modifier.weight(1f, fill = false).height(if (isCompact) 280.dp else 258.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "chosen_hdr") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(HydraColors.Surface)
                                .border(1.dp, HydraColors.Border, RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(sRepack.title, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(sRepack.sourceName, sRepack.fileSize, sRepack.uploadDate.take(10)).filter { it.isNotBlank() }.joinToString("  •  "),
                                color = HydraColors.Subtle,
                                fontSize = 11.sp,
                            )
                        }
                    }

                    item(key = "dl_list_hdr") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(s.providerDownloaderLabel, color = HydraColors.Body, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            if (selectedDl != null && selectedDl.available && !selectedDl.notConfigured && selectedDl.id != preferredDownloader) {
                                SmallActionBtn(Icons.Default.Star, s.setDefault, HydraColors.TealBright) {
                                    scope.launch {
                                        repo.setPreferredDownloader(selectedDl.id)
                                        repo.showToast(s.toastDefaultProviderSet(selectedDl.name))
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(sRepack.downloaders, key = { _, d -> "dl:${d.id}" }) { idx, dl ->
                        val isSelected = dl.id == selectedDownloaderId
                        val isDefault = dl.id == preferredDownloader
                        var rowFocused by remember { mutableStateOf(false) }
                        val dotColor = when {
                            dl.available && !dl.notConfigured -> Color(0xFF22C55E)
                            dl.notConfigured -> HydraColors.Warning
                            else -> HydraColors.Error
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    scaleOnFocus = 1.015f,
                                    focusRequester = if (idx == 0) settingsFirstFocus else null,
                                    onFocusStateChanged = { rowFocused = it },
                                    onClick = {
                                        if (dl.notConfigured) {
                                            repo.showToast(s.toastNotConfigured(dl.name))
                                        } else if (dl.available) {
                                            selectedDownloaderId = dl.id
                                        }
                                    },
                                )
                                .background(
                                    when {
                                        isSelected -> HydraColors.TealSoft
                                        rowFocused -> HydraColors.SurfaceFocused
                                        else -> HydraColors.Surface
                                    },
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                            Text(
                                text = if (dl.parts.size > 1) "${dl.name}  ${s.partsSuffix(dl.parts.size)}" else dl.name,
                                color = if (dl.notConfigured) HydraColors.Subtle else HydraColors.Muted,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (isDefault) MiniBadge(s.badgeDefault, HydraColors.TealSoft, HydraColors.TealBright)
                            if (dl.notConfigured) MiniBadge(s.badgeNotLinked, Color(0x33FFC107), HydraColors.Warning)
                            if (isSelected) Icon(Icons.Default.CheckCircle, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
                        }
                    }

                    val inspectMagnet = magnet
                    val inspectDl = selectedDl
                    if (inspectMagnet != null && inspectDl != null && inspectDl.available && !inspectDl.notConfigured && inspectDl.id in setOf(0, 1, 6)) {
                        item(key = "pick_files_row") {
                            SmallActionBtn(
                                Icons.Default.Search,
                                if (inspecting) s.loadingFilesOn(inspectDl.name) else s.selectFilesOn(inspectDl.name),
                                HydraColors.TealBright,
                                enabled = !inspecting && !starting,
                            ) {
                                inspecting = true
                                scope.launch {
                                    try {
                                        repo.inspectDownloadFiles(inspectMagnet, inspectDl.id).onSuccess { res ->
                                            if (res.archiveOnly) {
                                                repo.showToast(s.toastSingleArchiveOnly(inspectDl.name))
                                            } else {
                                                selectedIndices.clear()
                                                res.files.forEach { selectedIndices[it.index] = true }
                                                torrentFiles = res
                                            }
                                        }.onFailure {
                                            repo.showToast("${it.message}")
                                        }
                                    } finally {
                                        inspecting = false
                                    }
                                }
                            }
                        }
                    }

                    item(key = "dest_folder") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(s.destinationFolder, color = HydraColors.Body, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(chosenPath, color = HydraColors.TealBright, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${formatBytes(freeBytes)} ${s.free}" + if (sRepack.fileSizeBytes > 0L) "  •  ${s.needsApproxFmt(formatBytes(sRepack.fileSizeBytes))}" else "",
                                        color = if (insufficientSpace) HydraColors.Error else HydraColors.Subtle,
                                        fontSize = 10.sp,
                                    )
                                }
                                if (savedDirs.size > 1) {
                                    SmallActionBtn(Icons.Default.FolderOpen, s.switchFolder) {
                                        val idx = savedDirs.indexOfFirst { it == chosenPath }
                                        chosenPath = savedDirs[(idx + 1) % savedDirs.size]
                                    }
                                }
                            }
                            if (savedDirs.size > 1) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    savedDirs.forEach { dir ->
                                        val activeDir = dir == chosenPath
                                        val shortName = File(dir).name.ifBlank { dir }
                                        SmallChipBtn(shortName, if (activeDir) HydraColors.TealBright else HydraColors.Subtle) {
                                            chosenPath = dir
                                        }
                                    }
                                }
                            }
                            if (insufficientSpace) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.Warning, null, tint = HydraColors.Error, modifier = Modifier.size(14.dp))
                                    Text(s.notEnoughDiskSpaceShort, color = HydraColors.Error, fontSize = 10.sp)
                                }
                            }
                        }
                    }

                    item(key = "chk_extract") {
                        InlineCheckRow(s.autoExtractCheck, autoExtract) { autoExtract = it }
                    }
                    item(key = "chk_delete") {
                        InlineCheckRow(s.deleteArchivesCheck, deleteArchives) { deleteArchives = it }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (insufficientSpace) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Warning, null, tint = HydraColors.Error, modifier = Modifier.size(14.dp))
                            Text(
                                s.notEnoughSpaceFooter(formatBytes(sRepack.fileSizeBytes), formatBytes(freeBytes)),
                                color = HydraColors.Error,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallActionBtn(Icons.AutoMirrored.Filled.ArrowBack, s.backB) { selectedRepack = null }
                        val uri = selectedDl?.uri?.ifEmpty { pickUriForDownloader(sRepack.uris, selectedDl.id).orEmpty() }.orEmpty()
                        val canStart = selectedDl != null && selectedDl.available && !selectedDl.notConfigured && uri.isNotEmpty() && !starting && !insufficientSpace

                        fun launchDownload(queueOnly: Boolean) {
                            val dl = selectedDl ?: return
                            if (!canStart) return
                            starting = true
                            scope.launch {
                                try {
                                    repo.startDownload(
                                        shop = game.shop,
                                        objectId = game.objectId,
                                        title = game.title,
                                        uri = uri,
                                        downloaderId = dl.id,
                                        downloadPath = chosenPath,
                                        fileSize = sRepack.fileSize,
                                        coverImageUrl = game.libraryImageUrl ?: game.coverImageUrl,
                                        iconUrl = game.iconUrl,
                                        heroUrl = game.libraryHeroImageUrl,
                                        parts = dl.parts.takeIf { it.isNotEmpty() },
                                        autoExtract = autoExtract,
                                        deleteArchive = deleteArchives,
                                        queueOnly = queueOnly,
                                        downloadSourceName = sRepack.sourceName,
                                    ).onSuccess { onStarted() }
                                } finally {
                                    starting = false
                                }
                            }
                        }

                        if (hasActiveDownload) {
                            Box(
                                modifier = Modifier
                                    .hydraFocusable(cornerRadius = 8.dp, shape = RoundedCornerShape(8.dp), enabled = canStart, onClick = { launchDownload(queueOnly = true) })
                                    .background(if (canStart) HydraColors.Teal else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                Text(s.addToQueue, color = if (canStart) Color(0xFF071A16) else HydraColors.Subtle, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            SmallActionBtn(Icons.Default.Download, s.downloadNow, HydraColors.Muted, enabled = canStart) {
                                launchDownload(queueOnly = false)
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .hydraFocusable(cornerRadius = 8.dp, shape = RoundedCornerShape(8.dp), enabled = canStart, onClick = { launchDownload(queueOnly = false) })
                                    .background(if (canStart) HydraColors.Teal else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            ) {
                                Text(if (starting) s.starting else s.startDownload, color = if (canStart) Color(0xFF071A16) else HydraColors.Subtle, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            } else {
                // ---- STEP 1: Release / Repack Picker with Quick Provider & Source Access ----
                val prefIdx = providerOptions.indexOfFirst { it.first == preferredDownloader }.coerceAtLeast(0)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SmallActionBtn(Icons.Default.Star, "${s.defaultPrefix} ${providerOptions[prefIdx].second}", HydraColors.TealBright) {
                        val next = (prefIdx + 1) % providerOptions.size
                        val (id, label) = providerOptions[next]
                        scope.launch {
                            repo.setPreferredDownloader(id)
                            repo.showToast(s.toastDefaultProviderSet(label))
                        }
                    }
                    SmallActionBtn(Icons.Default.Refresh, sortLabels[sortMode]) {
                        sortMode = (sortMode + 1) % sortLabels.size
                    }
                    if (distinctSources.size > 1) {
                        SmallChipBtn(
                            label = if (sourceFilter == null) {
                                "${s.all} (${distinctSources.size})"
                            } else {
                                distinctSources.firstOrNull { it.first == sourceFilter }?.second ?: sourceFilter.orEmpty()
                            },
                            color = if (sourceFilter != null) HydraColors.TealBright else HydraColors.Body,
                        ) {
                            val ids = listOf(null) + distinctSources.map { it.first }
                            val cur = ids.indexOf(sourceFilter).coerceAtLeast(0)
                            sourceFilter = ids[(cur + 1) % ids.size]
                        }
                    }
                }

                if (repacks.size > 2) {
                    ControllerTextField(
                        value = filterText,
                        onValueChange = { filterText = it },
                        placeholder = s.filterSourcesPlaceholder,
                        leadingIcon = Icons.Default.Search,
                        imeAction = ImeAction.Search,
                        dismissEditingSignal = dismissEditSignal,
                        modifier = Modifier.fillMaxWidth(),
                        onEditingChanged = onEditingTextChange,
                    )
                }

                if (repacks.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("all" to "${s.all} (${repacks.size})", "debrid" to s.filterLinkedDebrid, "torrent" to "Torrent", "hosters" to s.filterHosters).forEach { (k, label) ->
                            val sel = dlFilter == k
                            Box(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(14.dp),
                                        cornerRadius = 14.dp,
                                        focusRequester = if (k == "all") allFilterFocus else null,
                                        onClick = { dlFilter = k },
                                    )
                                    .background(if (sel) HydraColors.TealFocused else HydraColors.Surface, RoundedCornerShape(14.dp))
                                    .border(1.dp, if (sel) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(label, color = if (sel) HydraColors.TealBright else HydraColors.Body, fontSize = 11.sp, lineHeight = 13.sp)
                            }
                        }
                    }
                }

                when {
                    repacksLoading -> {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("${s.downloadOptions}...", color = HydraColors.Subtle, fontSize = 12.sp)
                            }
                        }
                    }
                    filteredRepacks.isEmpty() -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(s.noRepacksTitle, color = HydraColors.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(s.noRepacksDesc, color = HydraColors.Subtle, fontSize = 12.sp)
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = repacksListState,
                            modifier = Modifier.weight(1f, fill = false).height(if (isCompact) 245.dp else 235.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(filteredRepacks) { rIdx, repack ->
                                val avail = effectiveAvailability(repack)
                                val orbColor = when (avail) {
                                    "online" -> Color(0xFF22C55E)
                                    "partial" -> HydraColors.Warning
                                    else -> HydraColors.Error
                                }
                                var focused by remember { mutableStateOf(false) }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(10.dp),
                                            cornerRadius = 10.dp,
                                            scaleOnFocus = 1.015f,
                                            focusRequester = repacksCoord.requesterFor(rIdx),
                                            onUpDown = { d ->
                                                when {
                                                    d < 0 && rIdx > 0 -> repacksCoord.moveTo(rIdx - 1, filteredRepacks.size)
                                                    d > 0 && rIdx + 1 < filteredRepacks.size -> repacksCoord.moveTo(rIdx + 1, filteredRepacks.size)
                                                    else -> false
                                                }
                                            },
                                            onFocusStateChanged = { focused = it },
                                            onClick = { openSettingsFor(repack) },
                                        )
                                        .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(10.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            repack.title,
                                            color = HydraColors.Muted,
                                            fontSize = 13.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(orbColor))
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (repack.isNew) MiniBadge(s.badgeNew, Color(0x3322C55E), Color(0xFFBBF7D0))
                                        if (repack.isLastDownloaded) MiniBadge(s.badgeLast, HydraColors.TealSoft, HydraColors.TealBright)
                                        if (repack.repackKind == "repack") MiniBadge(s.badgeSetupRepack, Color(0x33FFC107), HydraColors.Warning)
                                        if (repack.repackKind == "portable") MiniBadge(s.badgePortable, Color(0x3322C55E), Color(0xFF86EFAC))
                                        Text(
                                            listOf(repack.sourceName, repack.fileSize, repack.uploadDate.take(10)).filter { it.isNotBlank() }.joinToString("  •  "),
                                            color = HydraColors.Subtle,
                                            fontSize = 11.sp,
                                        )
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        repack.downloaders.filter { !it.notConfigured }.take(6).forEach { dl ->
                                            MiniBadge(
                                                if (dl.parts.size > 1) "${dl.name} (${dl.parts.size}p)" else dl.name,
                                                if (dl.linked) HydraColors.TealSoft else HydraColors.SurfaceElevated,
                                                if (dl.linked) HydraColors.TealBright else HydraColors.Body,
                                            )
                                        }
                                        if (focused) {
                                            MiniBadge(s.aChoose, HydraColors.Teal, Color(0xFF071A16))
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
private fun InlineCheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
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
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = HydraColors.Body, fontSize = 12.sp)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF071A16), checkedTrackColor = HydraColors.Teal),
            modifier = Modifier.focusProperties { canFocus = false },
        )
    }
}

@Composable
private fun SmallChipBtn(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .hydraFocusable(cornerRadius = 6.dp, shape = RoundedCornerShape(6.dp), onClick = onClick)
            .background(HydraColors.Surface, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(label, color = color, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun uriHostMatches(rawUri: String, vararg domains: String): Boolean {
    val host = runCatching { URI(rawUri).host?.lowercase() }.getOrNull() ?: return false
    return domains.any { d -> host == d || host.endsWith(".$d") }
}

private fun pickUriForDownloader(uris: List<String>, downloaderId: Int): String? {
    return when (downloaderId) {
        0, 1, 6, 7, 12, 13 -> uris.firstOrNull { it.startsWith("magnet:") } ?: uris.firstOrNull()
        2 -> uris.firstOrNull { uriHostMatches(it, "gofile.io") }
        3 -> uris.firstOrNull { uriHostMatches(it, "pixeldrain.com") }
        4 -> uris.firstOrNull { uriHostMatches(it, "datanodes.to") }
        5 -> uris.firstOrNull { uriHostMatches(it, "mediafire.com") }
        9 -> uris.firstOrNull { uriHostMatches(it, "fuckingfast.co", "fuckingfast.org") }
        10 -> uris.firstOrNull { uriHostMatches(it, "vikingfile.com", "vik1ngfile.site") }
        11 -> uris.firstOrNull { uriHostMatches(it, "rootz.so") }
        14 -> uris.firstOrNull { uriHostMatches(it, "archive.org") }
        16 -> uris.firstOrNull { uriHostMatches(it, "filekeeper.net") }
        else -> uris.firstOrNull()
    }
}
