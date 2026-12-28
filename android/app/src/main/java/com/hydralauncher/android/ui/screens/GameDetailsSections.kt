package com.hydralauncher.android.ui.screens

import android.view.KeyEvent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.hydralauncher.android.core.GameDetails
import com.hydralauncher.android.core.GameReview
import com.hydralauncher.android.core.GameSummary
import com.hydralauncher.android.core.HltbEntry
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.MovieItem
import com.hydralauncher.android.core.ProtonDbInfo
import com.hydralauncher.android.core.ReviewReply
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.ControllerStepperRow
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyRowFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private fun formatCompactCount(n: Long): String = when {
    n >= 1_000_000L -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 1_000L -> String.format(Locale.US, "%.1fK", n / 1_000.0)
    else -> n.toString()
}

private fun protonBadgeStyle(tier: String?, isEs: Boolean): Pair<String, Color> = when (tier?.lowercase(Locale.ROOT)) {
    "platinum" -> (if (isEs) "ProtonDB Platino" else "ProtonDB Platinum") to Color(0xFFB4C7DC)
    "gold" -> (if (isEs) "ProtonDB Oro" else "ProtonDB Gold") to Color(0xFFCFB53B)
    "silver" -> (if (isEs) "ProtonDB Plata" else "ProtonDB Silver") to Color(0xFFA6A6A6)
    "bronze" -> (if (isEs) "ProtonDB Bronce" else "ProtonDB Bronze") to Color(0xFFCD7F32)
    "borked" -> "ProtonDB Borked" to HydraColors.Error
    "native" -> (if (isEs) "Linux Nativo" else "Native Linux") to Color(0xFF22C55E)
    else -> "ProtonDB" to HydraColors.Subtle
}

private fun deckBadgeStyle(deck: String?, isEs: Boolean): Pair<String, Color>? = when (deck?.lowercase(Locale.ROOT)) {
    "verified" -> (if (isEs) "Steam Deck Verificado" else "Steam Deck Verified") to Color(0xFF22C55E)
    "playable" -> (if (isEs) "Steam Deck Jugable" else "Steam Deck Playable") to Color(0xFFFBBF24)
    "unsupported" -> (if (isEs) "Steam Deck No compatible" else "Steam Deck Unsupported") to HydraColors.Error
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GameStatsAndCompatCard(
    game: GameDetails,
    protonDb: ProtonDbInfo?,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val hasStats = (game.playerCount ?: 0L) > 0L || (game.downloadCount ?: 0L) > 0L || game.averageScore != null
    val hasCompat = protonDb?.tier != null || protonDb?.deckCompatibility != null || game.controllerSupport != "none"
    val hasPublishers = game.publishers.isNotEmpty()
    if (!hasStats && !hasCompat && !hasPublishers) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(HydraColors.Surface)
            .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (hasStats) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                game.playerCount?.takeIf { it > 0L }?.let { players ->
                    StatPill(Icons.Default.People, formatCompactCount(players), if (isEs) "Jugadores" else "Players", HydraColors.TealBright)
                }
                game.downloadCount?.takeIf { it > 0L }?.let { dls ->
                    StatPill(Icons.Default.CloudDownload, formatCompactCount(dls), if (isEs) "Descargas" else "Downloads", HydraColors.Muted)
                }
                game.averageScore?.let { score ->
                    StatPill(Icons.Default.Star, String.format(Locale.US, "%.1f / 5", score), if (isEs) "Puntuación" else "Rating", Color(0xFFFBBF24))
                }
            }
        }

        if (hasCompat) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                protonDb?.tier?.takeIf { it.isNotBlank() }?.let { tier ->
                    val (label, col) = protonBadgeStyle(tier, isEs)
                    val scoreTxt = protonDb.score?.let { " (${(it * 100).toInt()}%)" }.orEmpty()
                    CompatChip(Icons.Default.Verified, "$label$scoreTxt", col)
                }
                deckBadgeStyle(protonDb?.deckCompatibility, isEs)?.let { (label, col) ->
                    CompatChip(Icons.Default.SportsEsports, label, col)
                }
                if (game.controllerSupport == "full" || game.controllerSupport == "partial") {
                    val ctrlLabel = when (game.controllerSupport) {
                        "full" -> if (isEs) "Mando total" else "Full Controller"
                        else -> if (isEs) "Mando parcial" else "Partial Controller"
                    }
                    CompatChip(
                        Icons.Default.SportsEsports,
                        ctrlLabel,
                        if (game.controllerSupport == "full") HydraColors.TealBright else HydraColors.Body,
                    )
                }
            }
        }

        if (hasPublishers || game.developers.isNotEmpty()) {
            val parts = buildList {
                if (game.developers.isNotEmpty()) add("${s.developerLabel}: ${game.developers.joinToString(", ")}")
                if (game.publishers.isNotEmpty()) add("${s.publisherLabel}: ${game.publishers.joinToString(", ")}")
            }
            Text(parts.joinToString("  •  "), color = HydraColors.Subtle, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun StatPill(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Column {
            Text(value, color = HydraColors.Muted, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
            Text(label, color = HydraColors.Subtle, fontSize = 10.sp, lineHeight = 12.sp)
        }
    }
}

@Composable
private fun CompatChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(13.dp))
        Text(label, color = color, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HowLongToBeatCard(entries: List<HltbEntry>) {
    if (entries.isEmpty()) return
    val isEs = S.lang == AppLang.ES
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
            Icon(Icons.Default.Schedule, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
            Text("HowLongToBeat", color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { entry ->
                val localizedTitle = if (isEs) {
                    when (entry.title.lowercase(Locale.ROOT)) {
                        "main story" -> "Historia principal"
                        "main + extra", "main + sides", "main + extras" -> "Principal + extras"
                        "completionist" -> "Completista"
                        else -> entry.title
                    }
                } else {
                    entry.title
                }
                val localizedDuration = if (isEs) {
                    entry.duration.replace("Hours", "horas").replace("Hour", "hora").replace("Mins", "min")
                } else {
                    entry.duration
                }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(HydraColors.SurfaceElevated)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(localizedTitle, color = HydraColors.Subtle, fontSize = 10.sp, lineHeight = 12.sp)
                    Text(localizedDuration, color = HydraColors.TealBright, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun SpecsAndLanguagesCard(game: GameDetails) {
    val isEs = S.lang == AppLang.ES
    val hasMin = !game.pcRequirements.minimum.isNullOrBlank()
    val hasRec = !game.pcRequirements.recommended.isNullOrBlank()
    val hasLangs = !game.supportedLanguages.isNullOrBlank()
    if (!hasMin && !hasRec && !hasLangs) return

    var showRecommended by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }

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
        if (hasMin || hasRec) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Computer, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
                    Text(
                        if (isEs) "Requisitos del sistema" else "System Requirements",
                        color = HydraColors.Muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (hasMin && hasRec) {
                        SmallActionBtn(
                            Icons.Default.Computer,
                            if (showRecommended) {
                                if (isEs) "Recomendados" else "Recommended"
                            } else {
                                if (isEs) "Mínimos" else "Minimum"
                            },
                            HydraColors.TealBright,
                        ) { showRecommended = !showRecommended }
                    }
                    SmallActionBtn(
                        Icons.Default.Computer,
                        if (expanded) (if (isEs) "Ocultar" else "Hide") else (if (isEs) "Ver" else "Show"),
                    ) { expanded = !expanded }
                }
            }
            if (expanded) {
                val reqText = if (showRecommended && hasRec) game.pcRequirements.recommended else (game.pcRequirements.minimum ?: game.pcRequirements.recommended)
                if (!reqText.isNullOrBlank()) {
                    Text(reqText, color = HydraColors.Body, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }

        if (hasLangs) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Language, null, tint = HydraColors.Subtle, modifier = Modifier.size(15.dp).padding(top = 1.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (isEs) "Idiomas compatibles" else "Supported Languages",
                        color = HydraColors.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        game.supportedLanguages.orEmpty(),
                        color = HydraColors.Subtle,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = if (expanded) 12 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SimilarGamesRow(
    games: List<GameSummary>,
    isCompact: Boolean,
    onOpenGame: (GameSummary) -> Unit,
) {
    if (games.isEmpty()) return
    val isEs = S.lang == AppLang.ES
    val rowState = rememberLazyListState()
    val rowCoord = rememberLazyRowFocusCoordinator(rowState)
    Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            if (isEs) "Juegos similares" else "Similar Games",
            color = HydraColors.Muted,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(games, key = { _, sim -> "sim:${sim.key}" }) { idx, sim ->
                HydraGameCard(
                    game = sim,
                    modifier = Modifier.width(if (isCompact) 148.dp else 186.dp),
                    focusRequester = rowCoord.requesterFor(idx),
                    onLeftRight = { d -> rowCoord.handleHorizontal(idx, d, games.size) },
                    onClick = { onOpenGame(sim) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReviewsSection(
    repo: HydraRepository,
    shop: String,
    objectId: String,
    reviews: List<GameReview>,
    totalCount: Long,
    loading: Boolean,
    sortBy: String,
    loggedIn: Boolean,
    hasReviewed: Boolean,
    currentUsername: String?,
    onChangeSort: (String) -> Unit,
    onOpenWriteReview: () -> Unit,
    onRefresh: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val scope = rememberCoroutineScope()
    val translatedIds = remember { mutableStateMapOf<String, Boolean>() }
    val localVotes = remember { mutableStateMapOf<String, Triple<Long, Long, Int>>() } // up, down, state (-1/0/+1)
    val expandedReplies = remember { mutableStateMapOf<String, List<ReviewReply>>() }

    val sortOptions = remember(s.lang) {
        listOf(
            "newest" to (if (isEs) "Más recientes" else "Newest"),
            "mostHelpful" to (if (isEs) "Más útiles" else "Most Helpful"),
            "highestRated" to (if (isEs) "Mejor puntuación" else "Highest Rated"),
            "lowestRated" to (if (isEs) "Menor puntuación" else "Lowest Rated"),
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (isEs) "Reseñas ($totalCount)" else "Reviews ($totalCount)",
                color = HydraColors.Muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            if (loggedIn && !hasReviewed) {
                SmallActionBtn(Icons.Default.Edit, if (isEs) "Escribir reseña" else "Write Review", HydraColors.TealBright) {
                    onOpenWriteReview()
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            sortOptions.forEach { (key, label) ->
                val sel = sortBy == key
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            shape = RoundedCornerShape(14.dp),
                            cornerRadius = 14.dp,
                            onClick = { onChangeSort(key) },
                        )
                        .background(if (sel) HydraColors.TealFocused else HydraColors.Surface, RoundedCornerShape(14.dp))
                        .border(1.dp, if (sel) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(label, color = if (sel) HydraColors.TealBright else HydraColors.Body, fontSize = 11.sp)
                }
            }
        }

        if (loading && reviews.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        } else if (reviews.isEmpty()) {
            Text(
                if (isEs) "Aún no hay reseñas para este juego." else "No reviews yet for this game.",
                color = HydraColors.Subtle,
                fontSize = 12.sp,
            )
        } else {
            reviews.take(10).forEach { rev ->
                val appLangKey = s.lang.code
                val translation = rev.translations[appLangKey]?.takeIf {
                    it.isNotBlank() && rev.detectedLanguage?.startsWith(appLangKey, ignoreCase = true) != true
                }
                val showTranslated = translatedIds[rev.id] == true && translation != null
                val voteEntry = localVotes[rev.id] ?: Triple(
                    rev.upvotes,
                    rev.downvotes,
                    when {
                        rev.hasUpvoted -> 1
                        rev.hasDownvoted -> -1
                        else -> 0
                    },
                )
                val isOwn = !currentUsername.isNullOrBlank() && rev.user.displayName.equals(currentUsername, ignoreCase = true)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(rev.user.displayName, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            MiniBadge("★ ${rev.score}/5", Color(0x33FBBF24), Color(0xFFFBBF24))
                            rev.playTimeInSeconds?.takeIf { it >= 60.0 }?.let { sec ->
                                val hrs = sec / 3600.0
                                Text(
                                    String.format(Locale.US, "%.1fh", hrs),
                                    color = HydraColors.Subtle,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                        Text(rev.createdAt.take(10), color = HydraColors.Subtle, fontSize = 10.sp)
                    }

                    Text(
                        text = if (showTranslated) translation.orEmpty() else rev.text,
                        color = HydraColors.Body,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallActionBtn(
                            Icons.Default.ThumbUp,
                            "${voteEntry.first}",
                            if (voteEntry.third == 1) HydraColors.TealBright else HydraColors.Subtle,
                        ) {
                            if (!loggedIn) {
                                repo.showToast(if (isEs) "Inicia sesión en Ajustes > Cuenta para votar" else "Sign in via Settings > Account to vote", log = false)
                                return@SmallActionBtn
                            }
                            val (up, down, st) = voteEntry
                            localVotes[rev.id] = if (st == 1) Triple((up - 1).coerceAtLeast(0), down, 0)
                            else Triple(up + 1, if (st == -1) (down - 1).coerceAtLeast(0) else down, 1)
                            scope.launch { repo.voteGameReview(shop, objectId, rev.id, true) }
                        }
                        SmallActionBtn(
                            Icons.Default.ThumbDown,
                            "${voteEntry.second}",
                            if (voteEntry.third == -1) HydraColors.Error else HydraColors.Subtle,
                        ) {
                            if (!loggedIn) {
                                repo.showToast(if (isEs) "Inicia sesión en Ajustes > Cuenta para votar" else "Sign in via Settings > Account to vote", log = false)
                                return@SmallActionBtn
                            }
                            val (up, down, st) = voteEntry
                            localVotes[rev.id] = if (st == -1) Triple(up, (down - 1).coerceAtLeast(0), 0)
                            else Triple(if (st == 1) (up - 1).coerceAtLeast(0) else up, down + 1, -1)
                            scope.launch { repo.voteGameReview(shop, objectId, rev.id, false) }
                        }
                        if (translation != null) {
                            SmallActionBtn(
                                Icons.Default.Translate,
                                if (showTranslated) (if (isEs) "Ver original" else "Original") else (if (isEs) "Traducir" else "Translate"),
                                HydraColors.TealBright,
                            ) {
                                translatedIds[rev.id] = !showTranslated
                            }
                        }
                        if (rev.answerCount > 0L) {
                            val shown = expandedReplies[rev.id]
                            SmallActionBtn(
                                Icons.Default.Edit,
                                if (shown != null) {
                                    if (isEs) "Ocultar respuestas" else "Hide Replies"
                                } else {
                                    if (isEs) "Respuestas (${rev.answerCount})" else "Replies (${rev.answerCount})"
                                },
                            ) {
                                if (shown != null) {
                                    expandedReplies.remove(rev.id)
                                } else if (rev.answers.isNotEmpty()) {
                                    expandedReplies[rev.id] = rev.answers
                                } else {
                                    scope.launch {
                                        repo.fetchReviewReplies(shop, objectId, rev.id)
                                            .onSuccess { expandedReplies[rev.id] = it }
                                    }
                                }
                            }
                        }
                        if (isOwn) {
                            SmallActionBtn(Icons.Default.Delete, s.delete, HydraColors.Error) {
                                scope.launch {
                                    repo.deleteGameReview(shop, objectId, rev.id)
                                        .onSuccess {
                                            repo.showToast(if (isEs) "Reseña borrada" else "Review deleted")
                                            onRefresh()
                                        }
                                }
                            }
                        }
                    }

                    val replies = expandedReplies[rev.id]
                    if (!replies.isNullOrEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, top = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(HydraColors.DarkBackground)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            replies.forEach { rep ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(rep.user.displayName, color = HydraColors.TealBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Text(rep.createdAt.take(10), color = HydraColors.Subtle, fontSize = 10.sp)
                                    }
                                    Text(rep.text, color = HydraColors.Body, fontSize = 11.sp, lineHeight = 15.sp)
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
internal fun WriteReviewOverlay(
    repo: HydraRepository,
    shop: String,
    objectId: String,
    gameTitle: String,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onSubmitted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val scope = rememberCoroutineScope()
    var score by remember { mutableIntStateOf(5) }
    var text by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }
    RequestInitialFocus(firstFocus, Unit)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8060608))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.94f else 0.64f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (isEs) "Escribir reseña — $gameTitle" else "Write Review — $gameTitle",
                color = HydraColors.Muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ControllerStepperRow(
                label = if (isEs) "Puntuación" else "Score",
                valueText = "★ $score / 5",
                subtitle = s.dpadOrAHint,
                focusRequester = firstFocus,
                onStep = { delta -> score = ((score - 1 + delta + 5) % 5) + 1 },
            )
            ControllerTextField(
                value = text,
                onValueChange = { if (it.length <= 1000) text = it },
                placeholder = if (isEs) "Escribe tu opinión..." else "Write your review...",
                dismissEditingSignal = dismissEditSignal,
                modifier = Modifier.fillMaxWidth(),
                onEditingChanged = onEditingTextChange,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallActionBtn(Icons.Default.Close, s.cancelB, HydraColors.Muted, enabled = !submitting) { onDismiss() }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            cornerRadius = 8.dp,
                            shape = RoundedCornerShape(8.dp),
                            enabled = !submitting && text.trim().isNotEmpty(),
                            onClick = {
                                submitting = true
                                scope.launch {
                                    try {
                                        repo.submitGameReview(shop, objectId, text.trim(), score)
                                            .onSuccess {
                                                repo.showToast(if (isEs) "Reseña publicada" else "Review published")
                                                onSubmitted()
                                            }
                                            .onFailure { repo.showToast(it.message ?: "Error") }
                                    } finally {
                                        submitting = false
                                    }
                                }
                            },
                        )
                        .background(if (!submitting && text.trim().isNotEmpty()) HydraColors.Teal else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (submitting) "..." else (if (isEs) "Publicar" else "Publish"),
                        color = if (!submitting && text.trim().isNotEmpty()) Color(0xFF071A16) else HydraColors.Subtle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun TrailerPlayerOverlay(
    movie: MovieItem,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val s = S
    val isEs = s.lang == AppLang.ES
    val closeFocus = remember { FocusRequester() }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }

    val exoPlayer = remember(movie.url) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(movie.url))
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(400)
        }
    }

    RequestInitialFocus(closeFocus, movie.url)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFA050507))
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                            onDismiss()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_BUTTON_L1 -> {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_R1 -> {
                            val max = exoPlayer.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(max))
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize().padding(vertical = 44.dp),
            factory = { context ->
                PlayerView(context).apply {
                    player = exoPlayer
                    useController = false
                }
            },
        )

        if (isBuffering) {
            CircularProgressIndicator(
                color = HydraColors.Teal,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Top bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color(0xAA050507))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                movie.name.ifBlank { if (isEs) "Tráiler" else "Trailer" },
                color = HydraColors.Muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionBtn(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (isPlaying) s.pause else s.resume,
                    HydraColors.TealBright,
                    focusRequester = closeFocus,
                ) {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                }
                SmallActionBtn(
                    if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    if (isMuted) (if (isEs) "Sonido" else "Unmute") else (if (isEs) "Silenciar" else "Mute"),
                ) {
                    isMuted = !isMuted
                    exoPlayer.volume = if (isMuted) 0f else 1f
                }
                SmallActionBtn(Icons.Default.Close, "${s.close} (B)") { onDismiss() }
            }
        }

        // Bottom timeline bar
        val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xAA050507))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(HydraColors.SurfaceElevated),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .background(HydraColors.TealBright),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatVideoTime(positionMs), color = HydraColors.Body, fontSize = 10.sp)
                Text("D-pad / LB-RB ±10s", color = HydraColors.Subtle, fontSize = 10.sp)
                Text(formatVideoTime(durationMs), color = HydraColors.Body, fontSize = 10.sp)
            }
        }
    }
}

private fun formatVideoTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}
