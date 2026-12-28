package com.hydralauncher.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.GameSummary
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.LazyRowFocusCoordinator
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyRowFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

@Composable
fun HomeScreen(
    repo: HydraRepository,
    isCompact: Boolean,
    needsStoragePermission: Boolean,
    focusRequestToken: Int,
    triggerStepSignal: Pair<Int, Int>,
    dismissOverlaySignal: Int = 0,
    coveredByDetails: Boolean = false,
    onOverlayActiveChange: (Boolean) -> Unit = {},
    onGrantStorage: () -> Unit,
    onHoverGame: (GameSummary?) -> Unit,
    onOpenGame: (GameSummary) -> Unit,
    onOpenRandomGame: (GameSummary) -> Unit,
    onOpenCatalogue: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val s = S
    val prefs by repo.prefs.collectAsState()
    val library by repo.library.collectAsState()
    val notifications by repo.notifications.collectAsState()
    val showNsfw = prefs["showNsfwContent"]?.jsonPrimitive?.booleanOrNull == true
    val listState = rememberLazyListState()
    val pillsRowState = rememberLazyListState()
    val pillsCoordinator = rememberLazyRowFocusCoordinator(pillsRowState)
    val heroFocus = remember { FocusRequester() }
    val firstPillFocus = pillsCoordinator.requesterFor(0)
    val retryFocus = remember { FocusRequester() }
    val libraryRowState = rememberLazyListState()
    val libraryRowCoord = rememberLazyRowFocusCoordinator(libraryRowState)
    val hotRowState = rememberLazyListState()
    val hotRowCoord = rememberLazyRowFocusCoordinator(hotRowState)
    val weeklyRowState = rememberLazyListState()
    val weeklyRowCoord = rememberLazyRowFocusCoordinator(weeklyRowState)
    val achRowState = rememberLazyListState()
    val achRowCoord = rememberLazyRowFocusCoordinator(achRowState)

    var featured by remember { mutableStateOf<List<GameSummary>>(emptyList()) }
    var hot by remember { mutableStateOf<List<GameSummary>>(emptyList()) }
    var weekly by remember { mutableStateOf<List<GameSummary>>(emptyList()) }
    var achievements by remember { mutableStateOf<List<GameSummary>>(emptyList()) }
    var heroIndex by remember { mutableIntStateOf(0) }
    var heroFocused by remember { mutableStateOf(false) }
    var randomizing by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var sectionIndex by remember { mutableIntStateOf(0) }
    var lastTrigger by remember { mutableIntStateOf(triggerStepSignal.first) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var lastFocusedZone by remember { mutableStateOf("hero") }
    var lastFocusedRowIdx by remember { mutableIntStateOf(0) }
    var wasCoveredByDetails by remember { mutableStateOf(false) }

    LaunchedEffect(showNotifications, coveredByDetails) {
        if (!coveredByDetails) onOverlayActiveChange(showNotifications)
    }
    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            if (!coveredByDetails && showNotifications) showNotifications = false
        }
    }

    BindRightStickScroll(listState, enabled = !showNotifications && !coveredByDetails)

    fun load() {
        loadJob?.cancel()
        loadJob = scope.launch {
            loading = true
            error = null
            try {
                val fDef = async { repo.fetchFeatured() }
                val hDef = async { repo.fetchHomeSection("hot", 14) }
                val wDef = async { repo.fetchHomeSection("weekly", 14) }
                val aDef = async { repo.fetchHomeSection("achievements", 12) }
                val fRes = fDef.await()
                val hRes = hDef.await()
                val wRes = wDef.await()
                val aRes = aDef.await()
                featured = fRes.getOrDefault(emptyList()).distinctBy { it.key }
                hot = hRes.getOrDefault(emptyList()).distinctBy { it.key }
                weekly = wRes.getOrDefault(emptyList()).distinctBy { it.key }
                achievements = aRes.getOrDefault(emptyList()).distinctBy { it.key }
                if (featured.isEmpty() && hot.isEmpty()) {
                    error = hRes.exceptionOrNull()?.message ?: fRes.exceptionOrNull()?.message ?: s.failedLoadCatalogue
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(s.langCode, showNsfw) { load() }

    val heroSlides = remember(featured, hot) {
        if (featured.isNotEmpty()) featured else hot.take(1)
    }
    LaunchedEffect(heroSlides.size) {
        if (heroIndex >= heroSlides.size) heroIndex = 0
    }
    LaunchedEffect(heroSlides.size, heroFocused) {
        if (heroSlides.size > 1 && !heroFocused) {
            while (true) {
                delay(9000)
                heroIndex = (heroIndex + 1) % heroSlides.size
            }
        }
    }

    val hero = heroSlides.getOrNull(heroIndex.coerceIn(0, (heroSlides.size - 1).coerceAtLeast(0)))
    val readyLibraryGames = remember(library) {
        library
            .sortedWith(
                compareByDescending<com.hydralauncher.android.core.LibraryGame> { it.finishedStep == "play" }
                    .thenByDescending { it.downloadStatus == "complete" || it.downloadStatus == "seeding" }
                    .thenByDescending { it.favorite },
            )
            .take(10)
            .map { g ->
                GameSummary(
                    shop = g.shop,
                    objectId = g.objectId,
                    title = g.title,
                    coverImageUrl = g.coverImageUrl,
                    libraryImageUrl = g.coverImageUrl,
                    iconUrl = g.iconUrl,
                    downloadSources = when (g.finishedStep) {
                        "play" -> listOf("DroidDeck")
                        "install" -> listOf("setup.exe")
                        else -> emptyList()
                    },
                )
            }
    }
    val hasErrorCard = error != null && hot.isEmpty()

    // Compute exact LazyColumn indices dynamically so QuickPills never land on wrong rows.
    var cursor = 0
    if (needsStoragePermission) cursor++
    if (hasErrorCard) cursor++
    if (hero != null) cursor++
    cursor++ // QuickPills row
    if (readyLibraryGames.isNotEmpty()) cursor++
    val hotRowIndex = if (hot.isNotEmpty()) cursor++ else -1
    val weeklyRowIndex = if (weekly.isNotEmpty()) cursor++ else -1

    LaunchedEffect(coveredByDetails) {
        if (coveredByDetails) {
            wasCoveredByDetails = true
        } else if (wasCoveredByDetails) {
            wasCoveredByDetails = false
            withFrameNanos { }
            when (lastFocusedZone) {
                "library" -> if (readyLibraryGames.isNotEmpty()) libraryRowCoord.moveTo(lastFocusedRowIdx.coerceIn(0, readyLibraryGames.lastIndex), readyLibraryGames.size)
                "hot" -> if (hot.isNotEmpty()) hotRowCoord.moveTo(lastFocusedRowIdx.coerceIn(0, hot.lastIndex), hot.size)
                "weekly" -> if (weekly.isNotEmpty()) weeklyRowCoord.moveTo(lastFocusedRowIdx.coerceIn(0, weekly.lastIndex), weekly.size)
                "achievements" -> if (achievements.isNotEmpty()) achRowCoord.moveTo(lastFocusedRowIdx.coerceIn(0, achievements.lastIndex), achievements.size)
                "pills" -> pillsCoordinator.moveTo(lastFocusedRowIdx.coerceIn(0, 4), 5)
                else -> runCatching { heroFocus.requestFocus() }
            }
        }
    }

    LaunchedEffect(focusRequestToken) {
        if (!coveredByDetails) {
            sectionIndex = 0
            if (!loading && lastFocusedZone == "hero") {
                listState.scrollToItem(0)
            }
        }
    }
    RequestInitialFocus(heroFocus, loading, hero?.key, focusRequestToken, showNotifications, enabled = !coveredByDetails && !loading && hero != null && !showNotifications && lastFocusedZone == "hero")
    RequestInitialFocus(retryFocus, loading, error, focusRequestToken, showNotifications, enabled = !coveredByDetails && !loading && hero == null && error != null && !showNotifications)

    LaunchedEffect(triggerStepSignal.first) {
        if (triggerStepSignal.first > lastTrigger) {
            lastTrigger = triggerStepSignal.first
            if (!loading && !coveredByDetails) {
                val maxIdx = listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1
                sectionIndex = (sectionIndex + triggerStepSignal.second).coerceIn(0, maxIdx)
                listState.animateScrollToItem(sectionIndex)
            }
        }
    }

    if (loading && hot.isEmpty() && featured.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = HydraColors.Teal, strokeWidth = 3.dp)
                Text(s.loadingCatalogue, color = HydraColors.Subtle, fontSize = 13.sp)
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .focusProperties { canFocus = !showNotifications },
            contentPadding = PaddingValues(top = 8.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        if (needsStoragePermission) {
            item(key = "storage_banner") {
                StorageBanner(onFocused = { onHoverGame(null) }, onGrant = onGrantStorage)
            }
        }

        if (hasErrorCard) {
            item(key = "error_card") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(12.dp))
                        .padding(20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(s.couldNotReachApi, color = HydraColors.Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(error ?: "", color = HydraColors.Subtle, fontSize = 12.sp)
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    cornerRadius = 8.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    focusRequester = retryFocus,
                                    onFocused = { onHoverGame(null) },
                                    onClick = { load() },
                                )
                                .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Refresh, null, tint = Color(0xFF071A16), modifier = Modifier.size(16.dp))
                            Text(s.retry, color = Color(0xFF071A16), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        if (hero != null) {
            item(key = "hero") {
                HeroBanner(
                    game = hero,
                    slideIndex = heroIndex,
                    slideCount = heroSlides.size,
                    isCompact = isCompact,
                    focusRequester = heroFocus,
                    downFocusRequester = firstPillFocus,
                    onFocusChanged = { heroFocused = it },
                    onFocused = {
                        lastFocusedZone = "hero"
                        lastFocusedRowIdx = 0
                        onHoverGame(hero)
                    },
                    onPrevSlide = {
                        if (heroSlides.size > 1) {
                            heroIndex = (heroIndex - 1 + heroSlides.size) % heroSlides.size
                            onHoverGame(heroSlides[heroIndex])
                        }
                    },
                    onNextSlide = {
                        if (heroSlides.size > 1) {
                            heroIndex = (heroIndex + 1) % heroSlides.size
                            onHoverGame(heroSlides[heroIndex])
                        }
                    },
                    onClick = { onOpenGame(hero) },
                )
            }
        }

        item(key = "quick_pills") {
            val pills = buildList<HomeQuickPillSpec> {
                add(
                    HomeQuickPillSpec(
                        key = "pill_surprise",
                        icon = Icons.Default.AutoAwesome,
                        label = if (randomizing) {
                            if (s.lang == AppLang.ES) "Buscando..." else "Picking..."
                        } else {
                            s.dt("home.surprise_me", "Surprise Me", "Sorpréndeme")
                        },
                        tint = Color(0xFFFBBF24),
                    ) {
                        if (randomizing) return@HomeQuickPillSpec
                        randomizing = true
                        scope.launch {
                            try {
                                repo.fetchRandomGame()
                                    .onSuccess { onOpenRandomGame(it) }
                                    .onFailure { repo.showToast(it.message ?: s.failedLoadCatalogue) }
                            } finally {
                                randomizing = false
                            }
                        }
                    },
                )
                if (hotRowIndex >= 0) {
                    add(
                        HomeQuickPillSpec(
                            key = "pill_hot",
                            icon = Icons.Default.LocalFireDepartment,
                            label = s.hotNow,
                            tint = Color(0xFFFF7043),
                        ) {
                            scope.launch {
                                listState.animateScrollToItem(hotRowIndex)
                                withFrameNanos { }
                                hotRowCoord.moveTo(0, hot.size)
                            }
                        },
                    )
                }
                if (weeklyRowIndex >= 0) {
                    add(
                        HomeQuickPillSpec(
                            key = "pill_weekly",
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            label = s.weeklyTop,
                            tint = HydraColors.Teal,
                        ) {
                            scope.launch {
                                listState.animateScrollToItem(weeklyRowIndex)
                                withFrameNanos { }
                                weeklyRowCoord.moveTo(0, weekly.size)
                            }
                        },
                    )
                }
                add(
                    HomeQuickPillSpec(
                        key = "pill_browse",
                        icon = Icons.Default.CloudDownload,
                        label = s.browseAll,
                        tint = HydraColors.Muted,
                        onClick = onOpenCatalogue,
                    ),
                )
                val unread = notifications.unreadCount
                val notifTitle = s.dt("notifications_page.title", "Inbox", "Avisos")
                add(
                    HomeQuickPillSpec(
                        key = "pill_notifications",
                        icon = Icons.Default.Notifications,
                        label = if (unread > 0) "$notifTitle ($unread)" else notifTitle,
                        tint = if (unread > 0) HydraColors.TealBright else HydraColors.Subtle,
                        onClick = { showNotifications = true },
                    ),
                )
            }
            LazyRow(
                state = pillsRowState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(pills, key = { _, p -> p.key }) { idx, pill ->
                    QuickPill(
                        icon = pill.icon,
                        label = pill.label,
                        tint = pill.tint,
                        focusRequester = pillsCoordinator.requesterFor(idx),
                        upFocus = if (hero != null) heroFocus else null,
                        onLeftRight = { d -> pillsCoordinator.handleHorizontal(idx, d, pills.size) },
                        onFocused = {
                            lastFocusedZone = "pills"
                            lastFocusedRowIdx = idx
                            onHoverGame(null)
                        },
                        onClick = pill.onClick,
                    )
                }
            }
        }

        if (readyLibraryGames.isNotEmpty()) {
            item(key = "row_library") {
                GameRowSection(
                    title = s.dt("app_shell.your_library", "Your Library", "Tu biblioteca"),
                    games = readyLibraryGames,
                    cardWidth = if (isCompact) 148.dp else 186.dp,
                    rowState = libraryRowState,
                    rowCoordinator = libraryRowCoord,
                    upFocus = firstPillFocus,
                    onFocusIndex = { idx -> lastFocusedZone = "library"; lastFocusedRowIdx = idx },
                    onHoverGame = onHoverGame,
                    onOpenGame = onOpenGame,
                )
            }
        }

        if (hot.isNotEmpty()) {
            item(key = "row_hot") {
                GameRowSection(
                    title = s.hotNow,
                    games = hot,
                    cardWidth = if (isCompact) 148.dp else 186.dp,
                    rowState = hotRowState,
                    rowCoordinator = hotRowCoord,
                    upFocus = if (readyLibraryGames.isEmpty()) firstPillFocus else null,
                    onFocusIndex = { idx -> lastFocusedZone = "hot"; lastFocusedRowIdx = idx },
                    onHoverGame = onHoverGame,
                    onOpenGame = onOpenGame,
                )
            }
        }
        if (weekly.isNotEmpty()) {
            item(key = "row_weekly") {
                GameRowSection(
                    title = s.topGamesWeek,
                    games = weekly,
                    cardWidth = if (isCompact) 148.dp else 186.dp,
                    rowState = weeklyRowState,
                    rowCoordinator = weeklyRowCoord,
                    onFocusIndex = { idx -> lastFocusedZone = "weekly"; lastFocusedRowIdx = idx },
                    onHoverGame = onHoverGame,
                    onOpenGame = onOpenGame,
                )
            }
        }
        if (achievements.isNotEmpty()) {
            item(key = "row_achievements") {
                GameRowSection(
                    title = s.gamesToBeat,
                    games = achievements,
                    cardWidth = if (isCompact) 148.dp else 186.dp,
                    rowState = achRowState,
                    rowCoordinator = achRowCoord,
                    onFocusIndex = { idx -> lastFocusedZone = "achievements"; lastFocusedRowIdx = idx },
                    onHoverGame = onHoverGame,
                    onOpenGame = onOpenGame,
                )
            }
        }
        }

        if (showNotifications) {
            NotificationsOverlay(
                repo = repo,
                isCompact = isCompact,
                onDismiss = { showNotifications = false },
            )
        }
    }
}

@Composable
private fun StorageBanner(onFocused: () -> Unit, onGrant: () -> Unit) {
    val s = S
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(HydraColors.TealSoft)
            .border(1.dp, HydraColors.Teal.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(s.grantStorageTitle, color = HydraColors.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(s.grantStorageDesc, color = HydraColors.Body, fontSize = 11.sp)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .hydraFocusable(
                    cornerRadius = 8.dp,
                    shape = RoundedCornerShape(8.dp),
                    onFocused = onFocused,
                    onClick = onGrant,
                )
                .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Text(s.allow, color = Color(0xFF071A16), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
private fun HeroBanner(
    game: GameSummary,
    slideIndex: Int,
    slideCount: Int,
    isCompact: Boolean,
    focusRequester: FocusRequester,
    downFocusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onFocused: () -> Unit,
    onPrevSlide: () -> Unit,
    onNextSlide: () -> Unit,
    onClick: () -> Unit,
) {
    val cleanDesc = remember(game.description) {
        if (game.description.isBlank()) {
            ""
        } else {
            HtmlCompat.fromHtml(game.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .height(if (isCompact) 148.dp else 166.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { down = downFocusRequester }
                .hydraFocusable(
                    shape = RoundedCornerShape(12.dp),
                    cornerRadius = 12.dp,
                    scaleOnFocus = 1.012f,
                    focusTint = Color(0x0DFFFFFF),
                    focusRequester = focusRequester,
                    onFocused = onFocused,
                    onFocusStateChanged = onFocusChanged,
                    onClick = onClick,
                )
                .background(HydraColors.Surface),
        ) {
            AsyncImage(
                model = game.bestHeroImage,
                contentDescription = game.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color(0xED0B0B0E),
                            0.58f to Color(0xA60B0B0E),
                            1.0f to Color(0x180B0B0E),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
                    .fillMaxWidth(if (isCompact) 0.90f else 0.65f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = if (slideCount > 1) "${S.featuredBadge}  •  ${slideIndex + 1}/$slideCount" else S.featuredBadge,
                    color = HydraColors.TealBright,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = game.title,
                    color = HydraColors.Muted,
                    fontSize = if (isCompact) 18.sp else 23.sp,
                    lineHeight = if (isCompact) 22.sp else 27.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (cleanDesc.isNotBlank()) {
                    Text(
                        text = cleanDesc,
                        color = HydraColors.Body,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (game.downloadSources.isNotEmpty()) {
                    Text(
                        text = "${game.downloadSources.joinToString(", ")}  •  ${S.heroHintSuffix}",
                        color = HydraColors.TealBright,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (slideCount > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .hydraFocusable(cornerRadius = 14.dp, shape = CircleShape, scaleOnFocus = 1.12f, onClick = onPrevSlide)
                        .background(Color(0xC00D0D12), CircleShape)
                        .border(1.dp, HydraColors.BorderStrong, CircleShape)
                        .padding(5.dp),
                ) {
                    Icon(Icons.Default.ChevronLeft, null, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(slideCount.coerceAtMost(8)) { idx ->
                        val active = idx == slideIndex
                        Box(
                            modifier = Modifier
                                .size(width = if (active) 14.dp else 5.dp, height = 5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (active) HydraColors.TealBright else Color(0x88FFFFFF)),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(cornerRadius = 14.dp, shape = CircleShape, scaleOnFocus = 1.12f, onClick = onNextSlide)
                        .background(Color(0xC00D0D12), CircleShape)
                        .border(1.dp, HydraColors.BorderStrong, CircleShape)
                        .padding(5.dp),
                ) {
                    Icon(Icons.Default.ChevronRight, null, tint = HydraColors.Muted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private data class HomeQuickPillSpec(
    val key: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val tint: Color,
    val onClick: () -> Unit,
)

@Composable
private fun QuickPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    onLeftRight: ((Int) -> Boolean)? = null,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(8.dp),
                cornerRadius = 8.dp,
                scaleOnFocus = 1.035f,
                focusRequester = focusRequester,
                upFocus = upFocus,
                onLeftRight = onLeftRight,
                onFocused = onFocused,
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Text(label, color = HydraColors.Muted, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun GameRowSection(
    title: String,
    games: List<GameSummary>,
    cardWidth: androidx.compose.ui.unit.Dp,
    rowState: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
    rowCoordinator: LazyRowFocusCoordinator = rememberLazyRowFocusCoordinator(rowState),
    upFocus: FocusRequester? = null,
    onFocusIndex: ((Int) -> Unit)? = null,
    onHoverGame: (GameSummary?) -> Unit,
    onOpenGame: (GameSummary) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = HydraColors.Muted,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(games, key = { _, g -> g.key }) { idx, game ->
                HydraGameCard(
                    game = game,
                    modifier = Modifier.width(cardWidth),
                    focusRequester = rowCoordinator.requesterFor(idx),
                    upFocus = upFocus,
                    onLeftRight = { d -> rowCoordinator.handleHorizontal(idx, d, games.size) },
                    onFocused = {
                        onFocusIndex?.invoke(idx)
                        onHoverGame(game)
                    },
                    onClick = { onOpenGame(game) },
                )
            }
        }
    }
}

@Composable
fun HydraGameCard(
    game: GameSummary,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    onUpDown: ((Int) -> Boolean)? = null,
    onLeftRight: ((Int) -> Boolean)? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .hydraFocusable(
                shape = RoundedCornerShape(10.dp),
                cornerRadius = 10.dp,
                scaleOnFocus = 1.035f,
                focusTint = Color(0x0AFFFFFF),
                focusRequester = focusRequester,
                upFocus = upFocus,
                downFocus = downFocus,
                onUpDown = onUpDown,
                onLeftRight = onLeftRight,
                onFocused = onFocused,
                onFocusStateChanged = { isFocused = it },
                onClick = onClick,
            )
            .background(HydraColors.Surface),
    ) {
        var imgFailed by remember(game.key) { mutableStateOf(false) }
        AsyncImage(
            model = if (imgFailed) game.iconUrl else game.bestCardImage,
            contentDescription = game.title,
            contentScale = ContentScale.Crop,
            onError = { if (!imgFailed && game.iconUrl != null) imgFailed = true },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.42f to if (isFocused) Color(0x5506080B) else Color.Transparent,
                        0.72f to if (isFocused) Color(0xC906080B) else Color(0x7006080B),
                        1.0f to if (isFocused) Color(0xF506080B) else Color(0xDC080A0D),
                    ),
                ),
        )
        if (game.downloadSources.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (isFocused) HydraColors.TealBright else HydraColors.Teal)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = if (isFocused) game.downloadSources.first() else "${game.downloadSources.size}",
                    color = Color(0xFF071A16),
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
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
                text = game.title,
                color = HydraColors.Muted,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isFocused) {
                Text(
                    text = if (game.downloadSources.isNotEmpty()) S.cardHintWithSources else S.cardHintNoSources,
                    color = HydraColors.TealBright,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
