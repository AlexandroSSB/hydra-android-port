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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.CatalogueFilterState
import com.hydralauncher.android.core.DownloadSource
import com.hydralauncher.android.core.GameSummary
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.SearchSuggestion
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerStepperRow
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyGridFocusCoordinator
import com.hydralauncher.android.ui.input.rememberLazyListFocusCoordinator
import com.hydralauncher.android.ui.input.rememberLazyRowFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive

private fun protonTierBadges(tier: String?): List<String> = when (tier) {
    "silver_plus" -> listOf("silver", "gold", "platinum")
    "gold_plus" -> listOf("gold", "platinum")
    "platinum_only" -> listOf("platinum")
    else -> emptyList()
}

private fun protonTierLabel(tier: String?, lang: AppLang): String = when (tier) {
    "silver_plus" -> if (lang == AppLang.ES) "ProtonDB Plata+" else "ProtonDB Silver+"
    "gold_plus" -> if (lang == AppLang.ES) "ProtonDB Oro+" else "ProtonDB Gold+"
    "platinum_only" -> if (lang == AppLang.ES) "ProtonDB Platino" else "ProtonDB Platinum"
    else -> if (lang == AppLang.ES) "Cualquiera" else "Any"
}

@Composable
fun CatalogueScreen(
    repo: HydraRepository,
    isCompact: Boolean,
    pendingSearchEdit: Boolean,
    onPendingSearchEditConsumed: () -> Unit,
    focusRequestToken: Int,
    dismissOverlaySignal: Int,
    dismissEditSignal: Pair<Int, Int>,
    triggerStepSignal: Pair<Int, Int>,
    coveredByDetails: Boolean = false,
    onOverlayActiveChange: (Boolean) -> Unit,
    onEditingTextChange: (Boolean) -> Unit,
    onHoverGame: (GameSummary?) -> Unit,
    onOpenGame: (GameSummary) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val s = S
    val isEs = s.lang == AppLang.ES
    val prefs by repo.prefs.collectAsState()
    val filterState by repo.catalogueFilters.collectAsState()
    val showNsfw = prefs["showNsfwContent"]?.jsonPrimitive?.booleanOrNull == true
    val searchRequester = remember { FocusRequester() }
    val clearQueryRequester = remember { FocusRequester() }
    val filtersBtnRequester = remember { FocusRequester() }
    val resetFiltersRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    val filterRowState = rememberLazyListState()
    val sugRowState = rememberLazyListState()
    val histRowState = rememberLazyListState()
    val columns = if (isCompact) 2 else 3
    val gridCoordinator = rememberLazyGridFocusCoordinator(gridState, columns)
    val filterRowCoordinator = rememberLazyRowFocusCoordinator(filterRowState)
    val sugRowCoordinator = rememberLazyRowFocusCoordinator(sugRowState)
    val histRowCoordinator = rememberLazyRowFocusCoordinator(histRowState)
    val firstCardRequester = gridCoordinator.requesterFor(0)
    val firstFilterRequester = filterRowCoordinator.requesterFor(0)
    var lastFocusedFilterIdx by remember { mutableIntStateOf(0) }
    var lastFocusedCardIdx by remember { mutableIntStateOf(0) }
    var wasCoveredByDetails by remember { mutableStateOf(false) }

    // Full 7 desktop Hydra sorts
    val sorts = remember(s.langCode) {
        listOf(
            Triple("popularity", "desc", s.sortPopular),
            Triple("releaseDate", "desc", s.sortNewest),
            Triple("releaseDate", "asc", s.dt("catalogue.sort_oldest", "Oldest", "Más antiguos")),
            Triple("alphabetical", "asc", s.sortAZ),
            Triple("alphabetical", "desc", s.dt("catalogue.sort_title_desc", "Z-A", "Z-A")),
            Triple("hydraScore", "desc", s.sortTopRated),
            Triple("hydraScore", "asc", s.dt("catalogue.sort_lowest_rating", "Lowest Rated", "Menor puntuación")),
        )
    }

    var isEditingSearch by remember { mutableStateOf(false) }
    var searchAreaFocused by remember { mutableStateOf(false) }
    var showFilterModal by remember { mutableStateOf(false) }
    var suppressAutoCardFocus by remember { mutableStateOf(pendingSearchEdit) }
    var cardHasFocus by remember { mutableStateOf(false) }
    var refocusFirstCardTick by remember { mutableIntStateOf(0) }
    var refocusAfterReset by remember { mutableStateOf(false) }
    var lastFocusToken by remember { mutableIntStateOf(focusRequestToken) }
    var lastTrigger by remember { mutableIntStateOf(triggerStepSignal.first) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }

    var availableGenres by remember { mutableStateOf<List<String>>(emptyList()) }
    var availableTags by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var availableSources by remember { mutableStateOf<List<DownloadSource>>(emptyList()) }
    var searchHistory by remember { mutableStateOf<List<String>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<SearchSuggestion>>(emptyList()) }

    var games by remember { mutableStateOf<List<GameSummary>>(emptyList()) }
    var totalCount by remember { mutableLongStateOf(0L) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var skip by remember { mutableIntStateOf(0) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    val pageSize = 24
    val activeSort = sorts[filterState.sortIndex.coerceIn(0, sorts.lastIndex)]
    val hasActiveFilters = filterState.hasAnyFilter

    LaunchedEffect(showFilterModal, coveredByDetails) {
        if (!coveredByDetails) onOverlayActiveChange(showFilterModal)
    }
    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal > lastDismiss) {
            lastDismiss = dismissOverlaySignal
            if (!coveredByDetails && showFilterModal) showFilterModal = false
        }
    }

    BindRightStickScroll(gridState, enabled = !showFilterModal && !coveredByDetails)

    fun runSearch(reset: Boolean) {
        if (reset) {
            searchJob?.cancel()
        } else {
            if (loadingMore || loading || !hasMore || searchError != null) return
        }
        val fs = filterState
        val cleanQuery = fs.query.trim()
        val sort = sorts[fs.sortIndex.coerceIn(0, sorts.lastIndex)]
        val nextSkip = if (reset) 0 else skip
        val wantsRefocus = reset && (refocusAfterReset || cardHasFocus)

        searchJob = scope.launch {
            if (reset) {
                loading = true
                loadingMore = false
                searchError = null
                skip = 0
                refocusAfterReset = false
            } else {
                loadingMore = true
            }
            repo.searchCatalogue(
                title = cleanQuery,
                sortBy = sort.first,
                sortOrder = sort.second,
                genres = fs.genres,
                tags = fs.tags,
                sourceIds = fs.sources,
                developers = fs.developers,
                publishers = fs.publishers,
                protondbSupportBadges = protonTierBadges(fs.protonTier),
                deckCompatibility = if (fs.deckCompatible) listOf("playable", "verified") else emptyList(),
                yearMin = fs.yearMin,
                yearMax = fs.yearMax,
                showNsfw = showNsfw,
                take = pageSize,
                skip = nextSkip,
            ).onSuccess { page ->
                games = if (reset) page.games.distinctBy { it.key } else (games + page.games).distinctBy { it.key }
                totalCount = page.count
                skip = page.nextSkip
                hasMore = page.hasMore
                searchError = null
                if (reset && page.games.isNotEmpty()) {
                    gridState.scrollToItem(0)
                    if (wantsRefocus && !suppressAutoCardFocus && !isEditingSearch && !showFilterModal) {
                        refocusFirstCardTick++
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                hasMore = false
                searchError = err.message ?: s.searchFailedPrefix
                if (reset) {
                    games = emptyList()
                    totalCount = 0L
                }
                repo.showToast("${s.searchFailedPrefix} ${err.message}")
            }
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(s.lang, showNsfw) {
        searchHistory = repo.getSearchHistory()
        repo.fetchFilters(showNsfw = showNsfw).onSuccess { f ->
            availableGenres = f.genres.distinct().take(18)
            availableTags = f.tags
            availableSources = f.sources
            if (!showNsfw) {
                repo.updateCatalogueFilters { fs ->
                    fs.copy(
                        genres = fs.genres.filterNot {
                            it.equals("Sexual Content", ignoreCase = true) || it.equals("Nudity", ignoreCase = true)
                        },
                    )
                }
            }
        }
    }

    // Live search suggestions while editing/typing (>= 2 chars)
    LaunchedEffect(filterState.query, isEditingSearch, searchAreaFocused, showNsfw) {
        val q = filterState.query.trim()
        if ((isEditingSearch || searchAreaFocused) && q.length >= 2) {
            delay(220)
            repo.fetchSearchSuggestions(q, 5).onSuccess { suggestions = it }
        } else {
            suggestions = emptyList()
        }
    }

    LaunchedEffect(coveredByDetails) {
        if (coveredByDetails) {
            wasCoveredByDetails = true
        } else if (wasCoveredByDetails) {
            wasCoveredByDetails = false
            withFrameNanos { }
            if (games.isNotEmpty()) {
                val target = lastFocusedCardIdx.coerceIn(0, games.lastIndex)
                gridCoordinator.moveTo(target, games.size)
            } else {
                runCatching { firstFilterRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(focusRequestToken) {
        if (focusRequestToken != lastFocusToken) {
            lastFocusToken = focusRequestToken
            suppressAutoCardFocus = false
            if (!coveredByDetails && games.isNotEmpty()) {
                val target = lastFocusedCardIdx.coerceIn(0, games.lastIndex)
                gridCoordinator.moveTo(target, games.size)
            }
        }
    }

    LaunchedEffect(pendingSearchEdit) {
        if (pendingSearchEdit) {
            suppressAutoCardFocus = true
        }
    }

    RequestInitialFocus(
        firstCardRequester,
        games.isNotEmpty(),
        refocusFirstCardTick,
        showFilterModal,
        enabled = !coveredByDetails && games.isNotEmpty() && !suppressAutoCardFocus && !isEditingSearch && !showFilterModal && lastFocusedCardIdx == 0,
    )
    RequestInitialFocus(
        resetFiltersRequester,
        loading,
        games.isEmpty(),
        hasActiveFilters,
        searchError,
        focusRequestToken,
        showFilterModal,
        enabled = !coveredByDetails && !loading && games.isEmpty() && !suppressAutoCardFocus && !isEditingSearch && !showFilterModal,
    )

    LaunchedEffect(triggerStepSignal.first) {
        if (triggerStepSignal.first > lastTrigger) {
            lastTrigger = triggerStepSignal.first
            if (!showFilterModal && !coveredByDetails) {
                refocusAfterReset = true
                lastFocusedCardIdx = 0
                val nextIdx = (filterState.sortIndex + triggerStepSignal.second + sorts.size) % sorts.size
                repo.updateCatalogueFilters { it.copy(sortIndex = nextIdx) }
                repo.showToast(s.sortToast(sorts[nextIdx].third))
            }
        }
    }

    LaunchedEffect(filterState, showNsfw) {
        if (hasLoadedOnce && filterState.query.isNotEmpty()) {
            delay(260)
        } else if (hasLoadedOnce) {
            delay(60)
        }
        hasLoadedOnce = true
        runSearch(reset = true)
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            hasMore && !loading && !loadingMore && searchError == null && games.isNotEmpty() && last >= games.size - 6
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) runSearch(reset = false)
    }

    fun resetAllFilters() {
        onHoverGame(null)
        suppressAutoCardFocus = false
        repo.updateCatalogueFilters { CatalogueFilterState() }
        scope.launch {
            gridState.scrollToItem(0)
            withFrameNanos { }
            runCatching { firstFilterRequester.requestFocus() }
        }
    }

    // Unified filter & sort bar items (hoisted so Top Row and strips can target any chip cleanly)
    val filterChips = remember(
        hasActiveFilters,
        filterState,
        sorts,
        showNsfw,
        availableSources,
        availableGenres,
        availableTags,
        s.langCode,
    ) {
        buildList {
            if (hasActiveFilters) {
                add(CatalogueBarChip("clear", s.clear, selected = false, isClear = true, accent = HydraColors.Error) { resetAllFilters() })
            }
            if (filterState.deckCompatible) {
                add(CatalogueBarChip("chip_deck", "Steam Deck ×", selected = true) { repo.updateCatalogueFilters { it.copy(deckCompatible = false) } })
            }
            if (filterState.protonTier != null) {
                add(CatalogueBarChip("chip_proton", "${protonTierLabel(filterState.protonTier, s.lang)} ×", selected = true) { repo.updateCatalogueFilters { it.copy(protonTier = null) } })
            }
            if (filterState.yearMin != null || filterState.yearMax != null) {
                val yrLabel = "${filterState.yearMin ?: "…"}–${filterState.yearMax ?: "…"} ×"
                add(CatalogueBarChip("chip_year", yrLabel, selected = true) { repo.updateCatalogueFilters { it.copy(yearMin = null, yearMax = null) } })
            }
            filterState.tags.forEach { tagId ->
                val name = availableTags.firstOrNull { it.first == tagId }?.second ?: "#$tagId"
                add(CatalogueBarChip("chip_tag:$tagId", "$name ×", selected = true) { repo.updateCatalogueFilters { it.copy(tags = it.tags - tagId) } })
            }
            filterState.developers.forEach { dev ->
                add(CatalogueBarChip("chip_dev:$dev", "$dev ×", selected = true) { repo.updateCatalogueFilters { it.copy(developers = it.developers - dev) } })
            }
            filterState.publishers.forEach { pub ->
                add(CatalogueBarChip("chip_pub:$pub", "$pub ×", selected = true) { repo.updateCatalogueFilters { it.copy(publishers = it.publishers - pub) } })
            }
            sorts.forEachIndexed { idx, (_, _, label) ->
                add(CatalogueBarChip("sort:$idx", label, selected = filterState.sortIndex == idx) { repo.updateCatalogueFilters { it.copy(sortIndex = idx) } })
            }
            add(
                CatalogueBarChip(
                    key = "nsfw_toggle",
                    label = if (showNsfw) s.nsfwVisibleChip else s.nsfwHiddenChip,
                    selected = showNsfw,
                    accent = if (showNsfw) HydraColors.Warning else HydraColors.Subtle,
                ) {
                    val next = !showNsfw
                    scope.launch {
                        repo.setShowNsfw(next)
                        repo.showToast(if (next) s.nsfwToastOn else s.nsfwToastOff)
                    }
                },
            )
            availableSources.forEach { src ->
                val active = src.id in filterState.sources
                add(
                    CatalogueBarChip("src:${src.id}", src.name, selected = active) {
                        repo.updateCatalogueFilters {
                            it.copy(sources = if (active) it.sources - src.id else it.sources + src.id)
                        }
                    },
                )
            }
            availableGenres.forEach { genre ->
                val active = genre in filterState.genres
                add(
                    CatalogueBarChip("g:$genre", s.localizeGenre(genre), selected = active) {
                        repo.updateCatalogueFilters {
                            it.copy(genres = if (active) it.genres - genre else it.genres + genre)
                        }
                    },
                )
            }
        }
    }

    val showSuggestionsStrip = (isEditingSearch || searchAreaFocused) && suggestions.isNotEmpty()
    val showHistoryStrip = (isEditingSearch || searchAreaFocused) && filterState.query.isBlank() && searchHistory.isNotEmpty()
    val moveToFilterBar: () -> Boolean = {
        val target = lastFocusedFilterIdx.coerceIn(0, (filterChips.size - 1).coerceAtLeast(0))
        filterRowCoordinator.moveTo(target, filterChips.size)
    }
    val moveDownFromTopBar: (Int) -> Boolean = { dir ->
        if (dir > 0) {
            when {
                showSuggestionsStrip -> sugRowCoordinator.moveTo(0, suggestions.size)
                showHistoryStrip -> histRowCoordinator.moveTo(0, searchHistory.take(8).size + 1)
                else -> moveToFilterBar()
            }
        } else {
            true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(HydraColors.Background)
                .focusProperties { canFocus = !showFilterModal },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ControllerTextField(
                    value = filterState.query,
                    onValueChange = { v -> repo.updateCatalogueFilters { it.copy(query = v) } },
                    placeholder = s.searchGamesPlaceholder,
                    leadingIcon = Icons.Default.Search,
                    imeAction = ImeAction.Search,
                    focusRequester = searchRequester,
                    rightFocus = if (filterState.query.isNotEmpty()) clearQueryRequester else filtersBtnRequester,
                    onUpDown = moveDownFromTopBar,
                    pendingEdit = pendingSearchEdit,
                    onPendingEditConsumed = onPendingSearchEditConsumed,
                    dismissEditingSignal = dismissEditSignal,
                    modifier = Modifier.weight(1f),
                    onFocused = {
                        cardHasFocus = false
                        searchAreaFocused = true
                        onHoverGame(null)
                    },
                    onEditingChanged = { editing ->
                        isEditingSearch = editing
                        if (editing) searchAreaFocused = true
                        onEditingTextChange(editing)
                        if (editing) suppressAutoCardFocus = true
                    },
                    onSubmit = {
                        suppressAutoCardFocus = false
                        val submitted = filterState.query.trim()
                        if (submitted.isNotEmpty()) {
                            scope.launch { searchHistory = repo.addSearchHistory(submitted) }
                        }
                        runSearch(reset = true)
                        scope.launch {
                            delay(60)
                            val target = if (games.isNotEmpty()) firstCardRequester else firstFilterRequester
                            runCatching { target.requestFocus() }
                        }
                    },
                    onExitDirection = { dir ->
                        scope.launch {
                            delay(40)
                            if (dir > 0) {
                                moveDownFromTopBar(1)
                            } else {
                                runCatching { searchRequester.requestFocus() }
                            }
                        }
                    },
                )
                if (filterState.query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .hydraFocusable(
                                cornerRadius = 8.dp,
                                shape = RoundedCornerShape(8.dp),
                                focusRequester = clearQueryRequester,
                                leftFocus = searchRequester,
                                rightFocus = filtersBtnRequester,
                                onUpDown = moveDownFromTopBar,
                                onFocused = { cardHasFocus = false; onHoverGame(null) },
                                onClick = {
                                    onHoverGame(null)
                                    suppressAutoCardFocus = false
                                    repo.updateCatalogueFilters { it.copy(query = "") }
                                    scope.launch {
                                        gridState.scrollToItem(0)
                                        withFrameNanos { }
                                        runCatching { searchRequester.requestFocus() }
                                    }
                                },
                            )
                            .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Default.Close, s.clear, tint = HydraColors.Subtle, modifier = Modifier.size(16.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 8.dp,
                            shape = RoundedCornerShape(8.dp),
                            focusRequester = filtersBtnRequester,
                            leftFocus = if (filterState.query.isNotEmpty()) clearQueryRequester else searchRequester,
                            onLeftRight = { d -> d > 0 },
                            onUpDown = moveDownFromTopBar,
                            onFocused = { cardHasFocus = false; searchAreaFocused = false; onHoverGame(null) },
                            onClick = { showFilterModal = true },
                        )
                        .background(
                            if (filterState.advancedCount > 0) HydraColors.TealFocused else HydraColors.Surface,
                            RoundedCornerShape(8.dp),
                        )
                        .border(
                            1.dp,
                            if (filterState.advancedCount > 0) HydraColors.Teal else HydraColors.Border,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        Icons.Default.Tune,
                        null,
                        tint = if (filterState.advancedCount > 0) HydraColors.TealBright else HydraColors.Muted,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (filterState.advancedCount > 0) {
                            (if (isEs) "Filtros" else "Filters") + " (${filterState.advancedCount})"
                        } else {
                            if (isEs) "Filtros" else "Filters"
                        },
                        color = if (filterState.advancedCount > 0) HydraColors.TealBright else HydraColors.Muted,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = if (totalCount > 0) "$totalCount" else "",
                    color = HydraColors.Subtle,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                )
            }

            // Recent search history or live search suggestions strip
            if (showSuggestionsStrip) {
                LazyRow(
                    state = sugRowState,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(suggestions, key = { _, it -> "sug:${it.shop}:${it.objectId}" }) { idx, sug ->
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    focusRequester = sugRowCoordinator.requesterFor(idx),
                                    upFocus = searchRequester,
                                    onLeftRight = { d -> sugRowCoordinator.handleHorizontal(idx, d, suggestions.size) },
                                    onUpDown = { d -> if (d > 0) moveToFilterBar() else false },
                                    onFocused = { cardHasFocus = false; searchAreaFocused = true; onHoverGame(null) },
                                    onClick = {
                                        scope.launch { searchHistory = repo.addSearchHistory(sug.title) }
                                        onOpenGame(
                                            GameSummary(
                                                shop = sug.shop,
                                                objectId = sug.objectId,
                                                title = sug.title,
                                                iconUrl = sug.iconUrl,
                                            ),
                                        )
                                    },
                                )
                                .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                .border(1.dp, HydraColors.Teal.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!sug.iconUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = sug.iconUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)),
                                )
                            }
                            Text(sug.title, color = HydraColors.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else if (showHistoryStrip) {
                val visibleHist = searchHistory.take(8)
                val histCount = visibleHist.size + 1
                LazyRow(
                    state = histRowState,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(visibleHist, key = { _, it -> "hist:$it" }) { idx, hist ->
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(14.dp),
                                    cornerRadius = 14.dp,
                                    focusRequester = histRowCoordinator.requesterFor(idx),
                                    upFocus = searchRequester,
                                    onLeftRight = { d -> histRowCoordinator.handleHorizontal(idx, d, histCount) },
                                    onUpDown = { d -> if (d > 0) moveToFilterBar() else false },
                                    onFocused = { cardHasFocus = false; searchAreaFocused = true; onHoverGame(null) },
                                    onClick = {
                                        suppressAutoCardFocus = false
                                        repo.updateCatalogueFilters { it.copy(query = hist) }
                                    },
                                )
                                .background(HydraColors.Surface, RoundedCornerShape(14.dp))
                                .border(1.dp, HydraColors.Border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.History, null, tint = HydraColors.Subtle, modifier = Modifier.size(12.dp))
                            Text(hist, color = HydraColors.Body, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    item(key = "hist_clear") {
                        val clearIdx = visibleHist.size
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(14.dp),
                                    cornerRadius = 14.dp,
                                    focusRequester = histRowCoordinator.requesterFor(clearIdx),
                                    upFocus = searchRequester,
                                    onLeftRight = { d -> histRowCoordinator.handleHorizontal(clearIdx, d, histCount) },
                                    onUpDown = { d -> if (d > 0) moveToFilterBar() else false },
                                    onFocused = { cardHasFocus = false; searchAreaFocused = true; onHoverGame(null) },
                                    onClick = {
                                        scope.launch {
                                            searchHistory = repo.clearSearchHistory()
                                            runCatching { searchRequester.requestFocus() }
                                        }
                                    },
                                )
                                .background(HydraColors.Surface, RoundedCornerShape(14.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(if (isEs) "Borrar historial" else "Clear History", color = HydraColors.Subtle, fontSize = 10.sp)
                        }
                    }
                }
            }

            LazyRow(
                state = filterRowState,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filterChips.size, key = { filterChips[it].key }) { idx ->
                    val chip = filterChips[idx]
                    val moveDownFromFilter: (Int) -> Boolean = { delta ->
                        if (delta > 0) {
                            if (games.isNotEmpty()) {
                                gridCoordinator.moveTo(0, games.size)
                            } else {
                                runCatching { resetFiltersRequester.requestFocus() }.isSuccess
                            }
                        } else {
                            false
                        }
                    }
                    if (chip.isClear) {
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(16.dp),
                                    cornerRadius = 16.dp,
                                    scaleOnFocus = 1.04f,
                                    focusRequester = filterRowCoordinator.requesterFor(idx),
                                    upFocus = searchRequester,
                                    onLeftRight = { d -> filterRowCoordinator.handleHorizontal(idx, d, filterChips.size) },
                                    onUpDown = moveDownFromFilter,
                                    onFocused = {
                                        lastFocusedFilterIdx = idx
                                        cardHasFocus = false
                                        searchAreaFocused = false
                                        onHoverGame(null)
                                    },
                                    onClick = chip.onClick,
                                )
                                .background(Color(0x2AE11D48), RoundedCornerShape(16.dp))
                                .border(1.dp, HydraColors.Error.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.FilterAltOff, null, tint = HydraColors.Error, modifier = Modifier.size(13.dp))
                            Text(chip.label, color = HydraColors.Error, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        FilterPill(
                            label = chip.label,
                            selected = chip.selected,
                            accent = chip.accent,
                            focusRequester = filterRowCoordinator.requesterFor(idx),
                            upFocus = searchRequester,
                            onLeftRight = { d -> filterRowCoordinator.handleHorizontal(idx, d, filterChips.size) },
                            onUpDown = moveDownFromFilter,
                            onFocused = {
                                lastFocusedFilterIdx = idx
                                cardHasFocus = false
                                searchAreaFocused = false
                                onHoverGame(null)
                            },
                            onClick = chip.onClick,
                        )
                    }
                }
            }

            if (loading && games.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HydraColors.Teal, strokeWidth = 3.dp)
                }
            } else if (games.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val onlySearchQuery = filterState.query.isNotBlank() &&
                            filterState.genres.isEmpty() &&
                            filterState.sources.isEmpty() &&
                            filterState.advancedCount == 0 &&
                            filterState.sortIndex == 0
                        val emptyMsg = when {
                            searchError != null -> "${s.searchFailedPrefix} $searchError"
                            onlySearchQuery -> s.noGamesForQuery(filterState.query.trim())
                            hasActiveFilters -> s.noGamesMatchedFilters
                            else -> s.noGamesLoaded
                        }
                        Text(emptyMsg, color = if (searchError != null) HydraColors.Error else HydraColors.Subtle, fontSize = 14.sp)
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    focusRequester = resetFiltersRequester,
                                    onUpDown = { d -> if (d < 0) filterRowCoordinator.moveTo(0, filterChips.size) else false },
                                    onFocused = { cardHasFocus = false; searchAreaFocused = false; onHoverGame(null) },
                                    onClick = {
                                        if (searchError != null || !hasActiveFilters) {
                                            suppressAutoCardFocus = false
                                            runSearch(reset = true)
                                        } else {
                                            resetAllFilters()
                                        }
                                    },
                                )
                                .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                if (searchError != null || !hasActiveFilters) Icons.Default.Refresh else Icons.Default.FilterAltOff,
                                null,
                                tint = Color(0xFF071A16),
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                when {
                                    searchError != null -> s.retry
                                    onlySearchQuery -> s.clearSearch
                                    hasActiveFilters -> s.resetFilters
                                    else -> s.reload
                                },
                                color = Color(0xFF071A16),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(games, key = { _, g -> g.key }) { index, game ->
                        HydraGameCard(
                            game = game,
                            focusRequester = gridCoordinator.requesterFor(index),
                            onUpDown = { delta ->
                                gridCoordinator.handleVertical(index, delta, games.size) {
                                    val targetChip = lastFocusedFilterIdx.coerceIn(0, (filterChips.size - 1).coerceAtLeast(0))
                                    filterRowCoordinator.moveTo(targetChip, filterChips.size)
                                }
                            },
                            onLeftRight = { delta ->
                                gridCoordinator.handleHorizontal(index, delta, games.size)
                            },
                            onFocused = {
                                lastFocusedCardIdx = index
                                cardHasFocus = true
                                searchAreaFocused = false
                                onHoverGame(game)
                            },
                            onClick = { onOpenGame(game) },
                        )
                    }
                    if (loadingMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        }

        if (showFilterModal) {
            CatalogueFiltersOverlay(
                repo = repo,
                state = filterState,
                tags = availableTags,
                isCompact = isCompact,
                dismissEditSignal = dismissEditSignal,
                onEditingTextChange = onEditingTextChange,
                onUpdate = { next -> repo.updateCatalogueFilters { next } },
                onClearAll = { resetAllFilters(); showFilterModal = false },
                onDismiss = { showFilterModal = false },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogueFiltersOverlay(
    repo: HydraRepository,
    state: CatalogueFilterState,
    tags: List<Pair<Int, String>>,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onUpdate: (CatalogueFilterState) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    var activeTab by remember { mutableStateOf("compat") }
    var searchTerm by remember { mutableStateOf("") }
    var developers by remember { mutableStateOf<List<String>>(emptyList()) }
    var publishers by remember { mutableStateOf<List<String>>(emptyList()) }
    var loadingNames by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val tabRowState = rememberLazyListState()
    val listCoordinator = rememberLazyListFocusCoordinator(listState)
    val tabRowCoordinator = rememberLazyRowFocusCoordinator(tabRowState)
    val resetFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }
    val modalSearchFocus = remember { FocusRequester() }
    val protonFocus = remember { FocusRequester() }
    val deckFocus = remember { FocusRequester() }
    val yearMinFocus = remember { FocusRequester() }
    val yearMaxFocus = remember { FocusRequester() }

    val yearStops = remember { listOf<Int?>(null, 1990, 1995, 2000, 2005, 2010, 2015, 2018, 2020, 2022, 2024, 2025, 2026) }
    val protonOptions = remember { listOf<String?>(null, "silver_plus", "gold_plus", "platinum_only") }

    LaunchedEffect(activeTab) {
        searchTerm = ""
        listState.scrollToItem(0)
        if (activeTab == "developers" && developers.isEmpty()) {
            loadingNames = true
            repo.fetchCatalogueNames("developers").onSuccess { developers = it }
            loadingNames = false
        } else if (activeTab == "publishers" && publishers.isEmpty()) {
            loadingNames = true
            repo.fetchCatalogueNames("publishers").onSuccess { publishers = it }
            loadingNames = false
        }
    }

    BindRightStickScroll(listState)
    RequestInitialFocus(firstFocus, Unit)

    val tabs = remember(s.lang, state.tags.size, state.developers.size, state.publishers.size) {
        listOf(
            "compat" to (if (isEs) "Compatibilidad y año" else "Compatibility & Year"),
            "tags" to (if (isEs) "Etiquetas (${state.tags.size})" else "Tags (${state.tags.size})"),
            "developers" to (if (isEs) "Desarrolladores (${state.developers.size})" else "Developers (${state.developers.size})"),
            "publishers" to (if (isEs) "Editores (${state.publishers.size})" else "Publishers (${state.publishers.size})"),
        )
    }
    val activeTabIdx = tabs.indexOfFirst { it.first == activeTab }.coerceAtLeast(0)
    val activeTabFocus = tabRowCoordinator.requesterFor(activeTabIdx)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .padding(horizontal = if (isCompact) 12.dp else 28.dp, vertical = 14.dp),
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
                Text(
                    if (isEs) "Filtros avanzados del catálogo" else "Advanced Catalogue Filters",
                    color = HydraColors.Muted,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.advancedCount > 0) {
                        SmallActionBtn(
                            Icons.Default.FilterAltOff,
                            s.resetFilters,
                            HydraColors.Error,
                            focusRequester = resetFocus,
                            rightFocus = firstFocus,
                            onLeftRight = { d -> d < 0 },
                            onUpDown = { d -> if (d > 0) tabRowCoordinator.moveTo(activeTabIdx, tabs.size) else true },
                        ) { onClearAll() }
                    }
                    SmallActionBtn(
                        Icons.Default.Check,
                        "${s.done} (B)",
                        HydraColors.TealBright,
                        focusRequester = firstFocus,
                        leftFocus = if (state.advancedCount > 0) resetFocus else null,
                        onLeftRight = { d -> d > 0 || state.advancedCount == 0 },
                        onUpDown = { d -> if (d > 0) tabRowCoordinator.moveTo(activeTabIdx, tabs.size) else true },
                    ) {
                        onDismiss()
                    }
                }
            }

            // Section tabs (deterministic horizontal focus)
            LazyRow(
                state = tabRowState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(tabs, key = { _, t -> t.first }) { idx, (id, label) ->
                    FilterPill(
                        label = label,
                        selected = activeTab == id,
                        focusRequester = tabRowCoordinator.requesterFor(idx),
                        upFocus = firstFocus,
                        onLeftRight = { d -> tabRowCoordinator.handleHorizontal(idx, d, tabs.size, allowLeftExit = false) },
                        onUpDown = { d ->
                            if (d > 0) {
                                if (activeTab == "compat") {
                                    runCatching { protonFocus.requestFocus() }.isSuccess
                                } else {
                                    runCatching { modalSearchFocus.requestFocus() }.isSuccess
                                }
                            } else {
                                false
                            }
                        },
                        onFocused = {},
                        onClick = { activeTab = id },
                    )
                }
            }

            if (activeTab != "compat") {
                ControllerTextField(
                    value = searchTerm,
                    onValueChange = { searchTerm = it },
                    placeholder = if (isEs) "Filtrar lista..." else "Filter list...",
                    leadingIcon = Icons.Default.Search,
                    imeAction = ImeAction.Search,
                    focusRequester = modalSearchFocus,
                    upFocus = activeTabFocus,
                    onLeftRight = { true },
                    onUpDown = { d ->
                        if (d > 0) {
                            listCoordinator.moveTo(0, 80)
                        } else {
                            false
                        }
                    },
                    dismissEditingSignal = dismissEditSignal,
                    modifier = Modifier.fillMaxWidth(),
                    onEditingChanged = onEditingTextChange,
                    onExitDirection = { dir ->
                        if (dir > 0) listCoordinator.moveTo(0, 80) else runCatching { activeTabFocus.requestFocus() }
                    },
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.height(if (isCompact) 240.dp else 235.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (activeTab) {
                    "compat" -> {
                        item(key = "proton_step") {
                            val idx = protonOptions.indexOf(state.protonTier).coerceAtLeast(0)
                            ControllerStepperRow(
                                label = "ProtonDB (Proton / DroidDeck)",
                                valueText = protonTierLabel(state.protonTier, s.lang),
                                subtitle = s.dpadOrAHint,
                                focusRequester = protonFocus,
                                upFocus = activeTabFocus,
                                downFocus = deckFocus,
                                onStep = { delta ->
                                    val next = protonOptions[(idx + delta + protonOptions.size) % protonOptions.size]
                                    onUpdate(state.copy(protonTier = next))
                                },
                            )
                        }
                        item(key = "deck_toggle") {
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        scaleOnFocus = 1.015f,
                                        focusRequester = deckFocus,
                                        upFocus = protonFocus,
                                        downFocus = yearMinFocus,
                                        onLeftRight = { true },
                                        onFocusStateChanged = { focused = it },
                                        onClick = { onUpdate(state.copy(deckCompatible = !state.deckCompatible)) },
                                    )
                                    .background(if (focused) HydraColors.SurfaceFocused else HydraColors.Surface, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (isEs) "Compatible con Steam Deck" else "Steam Deck Compatible",
                                        color = HydraColors.Muted,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        if (isEs) "Verificado y Jugable (ideal para mando y Proton)" else "Verified & Playable (great for gamepad & Proton)",
                                        color = HydraColors.Subtle,
                                        fontSize = 10.sp,
                                    )
                                }
                                Switch(
                                    checked = state.deckCompatible,
                                    onCheckedChange = null,
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF071A16), checkedTrackColor = HydraColors.Teal),
                                    modifier = Modifier.focusProperties { canFocus = false },
                                )
                            }
                        }
                        item(key = "year_min") {
                            val idx = yearStops.indexOf(state.yearMin).coerceAtLeast(0)
                            ControllerStepperRow(
                                label = if (isEs) "Año de lanzamiento (Desde)" else "Release Year (From)",
                                valueText = state.yearMin?.toString() ?: (if (isEs) "Cualquiera" else "Any"),
                                subtitle = s.dpadOrAHint,
                                focusRequester = yearMinFocus,
                                upFocus = deckFocus,
                                downFocus = yearMaxFocus,
                                onStep = { delta ->
                                    val next = yearStops[(idx + delta + yearStops.size) % yearStops.size]
                                    val maxClamped = if (next != null && state.yearMax != null && state.yearMax < next) next else state.yearMax
                                    onUpdate(state.copy(yearMin = next, yearMax = maxClamped))
                                },
                            )
                        }
                        item(key = "year_max") {
                            val idx = yearStops.indexOf(state.yearMax).coerceAtLeast(0)
                            ControllerStepperRow(
                                label = if (isEs) "Año de lanzamiento (Hasta)" else "Release Year (To)",
                                valueText = state.yearMax?.toString() ?: (if (isEs) "Cualquiera" else "Any"),
                                subtitle = s.dpadOrAHint,
                                focusRequester = yearMaxFocus,
                                upFocus = yearMinFocus,
                                onStep = { delta ->
                                    val next = yearStops[(idx + delta + yearStops.size) % yearStops.size]
                                    val minClamped = if (next != null && state.yearMin != null && state.yearMin > next) next else state.yearMin
                                    onUpdate(state.copy(yearMin = minClamped, yearMax = next))
                                },
                            )
                        }
                    }
                    "tags" -> {
                        val term = searchTerm.trim().lowercase()
                        val filtered = tags.filter { term.isEmpty() || it.second.lowercase().contains(term) }
                            .sortedByDescending { it.first in state.tags }
                            .take(80)
                        itemsIndexed(filtered, key = { _, t -> "tag:${t.first}" }) { idx, (id, name) ->
                            val selected = id in state.tags
                            SelectableFilterRow(
                                label = name,
                                selected = selected,
                                focusRequester = listCoordinator.requesterFor(idx),
                                onUpDown = { d ->
                                    when {
                                        d < 0 && idx == 0 -> runCatching { modalSearchFocus.requestFocus() }.isSuccess
                                        d < 0 -> listCoordinator.moveTo(idx - 1, filtered.size)
                                        d > 0 && idx + 1 < filtered.size -> listCoordinator.moveTo(idx + 1, filtered.size)
                                        else -> true
                                    }
                                },
                            ) {
                                onUpdate(state.copy(tags = if (selected) state.tags - id else state.tags + id))
                            }
                        }
                    }
                    "developers" -> {
                        if (loadingNames) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        } else {
                            val term = searchTerm.trim().lowercase()
                            val filtered = developers.filter { term.isEmpty() || it.lowercase().contains(term) }
                                .sortedByDescending { it in state.developers }
                                .take(80)
                            itemsIndexed(filtered, key = { _, d -> "dev:$d" }) { idx, dev ->
                                val selected = dev in state.developers
                                SelectableFilterRow(
                                    label = dev,
                                    selected = selected,
                                    focusRequester = listCoordinator.requesterFor(idx),
                                    onUpDown = { d ->
                                        when {
                                            d < 0 && idx == 0 -> runCatching { modalSearchFocus.requestFocus() }.isSuccess
                                            d < 0 -> listCoordinator.moveTo(idx - 1, filtered.size)
                                            d > 0 && idx + 1 < filtered.size -> listCoordinator.moveTo(idx + 1, filtered.size)
                                            else -> true
                                        }
                                    },
                                ) {
                                    onUpdate(state.copy(developers = if (selected) state.developers - dev else state.developers + dev))
                                }
                            }
                        }
                    }
                    "publishers" -> {
                        if (loadingNames) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                        } else {
                            val term = searchTerm.trim().lowercase()
                            val filtered = publishers.filter { term.isEmpty() || it.lowercase().contains(term) }
                                .sortedByDescending { it in state.publishers }
                                .take(80)
                            itemsIndexed(filtered, key = { _, p -> "pub:$p" }) { idx, pub ->
                                val selected = pub in state.publishers
                                SelectableFilterRow(
                                    label = pub,
                                    selected = selected,
                                    focusRequester = listCoordinator.requesterFor(idx),
                                    onUpDown = { d ->
                                        when {
                                            d < 0 && idx == 0 -> runCatching { modalSearchFocus.requestFocus() }.isSuccess
                                            d < 0 -> listCoordinator.moveTo(idx - 1, filtered.size)
                                            d > 0 && idx + 1 < filtered.size -> listCoordinator.moveTo(idx + 1, filtered.size)
                                            else -> true
                                        }
                                    },
                                ) {
                                    onUpdate(state.copy(publishers = if (selected) state.publishers - pub else state.publishers + pub))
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
private fun SelectableFilterRow(
    label: String,
    selected: Boolean,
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
                onLeftRight = { true },
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(
                when {
                    selected -> HydraColors.TealSoft
                    focused -> HydraColors.SurfaceFocused
                    else -> HydraColors.Surface
                },
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (selected) HydraColors.TealBright else HydraColors.Muted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(Icons.Default.Check, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
        }
    }
}

private data class CatalogueBarChip(
    val key: String,
    val label: String,
    val selected: Boolean,
    val isClear: Boolean = false,
    val accent: Color = HydraColors.Body,
    val onClick: () -> Unit,
)

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    accent: Color = HydraColors.Body,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    onUpDown: ((Int) -> Boolean)? = null,
    onLeftRight: ((Int) -> Boolean)? = null,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected -> HydraColors.TealFocused
        focused -> HydraColors.SurfaceFocused
        else -> HydraColors.Surface
    }
    val fg = if (selected) HydraColors.TealBright else accent
    Box(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(16.dp),
                cornerRadius = 16.dp,
                scaleOnFocus = 1.04f,
                focusRequester = focusRequester,
                upFocus = upFocus,
                onUpDown = onUpDown,
                onLeftRight = onLeftRight,
                onFocused = onFocused,
                onFocusStateChanged = { focused = it },
                onClick = onClick,
            )
            .background(bg, RoundedCornerShape(16.dp))
            .border(1.dp, if (selected) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(16.dp))
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(label, color = fg, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}
