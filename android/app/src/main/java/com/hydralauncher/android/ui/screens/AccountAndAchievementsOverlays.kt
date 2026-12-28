package com.hydralauncher.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.AchievementsPage
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.UserProfileInfo
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerStepperRow
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AchievementsOverlay(
    repo: HydraRepository,
    shop: String,
    objectId: String,
    gameTitle: String,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val auth by repo.auth.collectAsState()
    val listState = rememberLazyListState()
    val closeFocus = remember { FocusRequester() }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf(AchievementsPage()) }
    var statusFilter by remember { mutableStateOf("all") }
    var showHidden by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val revealedMap = remember { mutableStateMapOf<String, Boolean>() }

    BindRightStickScroll(listState)
    RequestInitialFocus(closeFocus, loading)

    LaunchedEffect(shop, objectId, s.lang) {
        loading = true
        error = null
        repo.fetchGameAchievements(shop, objectId)
            .onSuccess { page = it }
            .onFailure { error = it.message }
        loading = false
    }

    val filtered = remember(page.items, statusFilter, query) {
        val q = query.trim().lowercase()
        page.items.filter { a ->
            val okStatus = when (statusFilter) {
                "unlocked" -> a.unlocked
                "locked" -> !a.unlocked
                else -> true
            }
            val okQuery = q.isEmpty() ||
                a.displayName.lowercase().contains(q) ||
                a.description.lowercase().contains(q)
            okStatus && okQuery
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8070709))
            .padding(if (isCompact) 10.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.98f else 0.82f)
                .fillMaxHeight(0.92f)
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.EmojiEvents, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            s.dt("achievement.your_achievements", "Achievements", "Logros"),
                            color = HydraColors.Muted,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            gameTitle,
                            color = HydraColors.Subtle,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            shape = RoundedCornerShape(8.dp),
                            cornerRadius = 8.dp,
                            focusRequester = closeFocus,
                            onClick = onDismiss,
                        )
                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(if (isEs) "Cerrar (B)" else "Close (B)", color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HydraColors.Teal, strokeWidth = 3.dp)
                }
            } else if (error != null && page.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isEs) "No se pudieron cargar los logros ($error)" else "Could not load achievements ($error)",
                        color = HydraColors.Subtle,
                        fontSize = 13.sp,
                    )
                }
            } else if (page.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (page.requiresLogin && page.totalCount == 0) {
                            if (isEs) "Este juego no tiene logros registrados en Steam (o inicia sesión en Hydra Cloud en Ajustes > Cuenta)."
                            else "No Steam achievements found (or sign in to Hydra Cloud under Settings > Account)."
                        } else {
                            if (isEs) "Este juego no tiene logros registrados." else "No achievements found for this game."
                        },
                        color = HydraColors.Subtle,
                        fontSize = 13.sp,
                    )
                }
            } else {
                val pct = if (page.totalCount > 0) page.unlockedCount.toFloat() / page.totalCount.toFloat() else 0f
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
                        Text(
                            if (auth.loggedIn && !page.requiresLogin) {
                                if (isEs) "${page.unlockedCount} / ${page.totalCount} desbloqueados (${(pct * 100).toInt()}%)"
                                else "${page.unlockedCount} / ${page.totalCount} unlocked (${(pct * 100).toInt()}%)"
                            } else {
                                if (isEs) "${page.totalCount} logros en Steam (mostrando ${page.items.size} destacados — inicia sesión en Hydra Cloud para ver todos, rareza y puntos Hydra)"
                                else "${page.totalCount} Steam achievements (showing ${page.items.size} highlighted — sign in to Hydra Cloud for full list, rarity & Hydra Points)"
                            },
                            color = HydraColors.Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (page.totalPoints > 0L) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF2B2412))
                                    .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    if (auth.loggedIn) "${page.earnedPoints}/${page.totalPoints} Hydra pts"
                                    else "${page.totalPoints} Hydra pts",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    if (auth.loggedIn) {
                        LinearProgressIndicator(
                            progress = { pct },
                            color = Color(0xFFFBBF24),
                            trackColor = HydraColors.DarkBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val filters = listOf(
                        "all" to (if (isEs) "Todos (${page.totalCount})" else "All (${page.totalCount})"),
                        "unlocked" to (if (isEs) "Desbloqueados (${page.unlockedCount})" else "Unlocked (${page.unlockedCount})"),
                        "locked" to (if (isEs) "Bloqueados (${(page.totalCount - page.unlockedCount).coerceAtLeast(0)})" else "Locked (${(page.totalCount - page.unlockedCount).coerceAtLeast(0)})"),
                    )
                    filters.forEach { (id, label) ->
                        val sel = statusFilter == id
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(14.dp),
                                    cornerRadius = 14.dp,
                                    onClick = { statusFilter = id },
                                )
                                .background(if (sel) HydraColors.TealFocused else HydraColors.Surface, RoundedCornerShape(14.dp))
                                .border(1.dp, if (sel) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(label, color = if (sel) HydraColors.TealBright else HydraColors.Body, fontSize = 11.sp)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(14.dp),
                                cornerRadius = 14.dp,
                                onClick = { showHidden = !showHidden },
                            )
                            .background(if (showHidden) HydraColors.TealSoft else HydraColors.Surface, RoundedCornerShape(14.dp))
                            .border(1.dp, if (showHidden) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            null,
                            tint = if (showHidden) HydraColors.TealBright else HydraColors.Subtle,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            if (isEs) "Ocultos" else "Hidden",
                            color = if (showHidden) HydraColors.TealBright else HydraColors.Body,
                            fontSize = 11.sp,
                        )
                    }
                }

                ControllerTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = if (isEs) "Buscar logros..." else "Filter achievements...",
                    dismissEditingSignal = dismissEditSignal,
                    modifier = Modifier.fillMaxWidth(),
                    onEditingChanged = onEditingTextChange,
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.name }) { a ->
                        val isConcealed = a.hidden && !a.unlocked && !showHidden && revealedMap[a.name] != true
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    scaleOnFocus = 1.01f,
                                    onFocusStateChanged = { focused = it },
                                    onClick = {
                                        if (a.hidden && !a.unlocked) {
                                            revealedMap[a.name] = !(revealedMap[a.name] == true)
                                        }
                                    },
                                )
                                .background(
                                    when {
                                        focused -> HydraColors.SurfaceFocused
                                        a.unlocked -> Color(0xFF142420)
                                        else -> HydraColors.Surface
                                    },
                                    RoundedCornerShape(8.dp),
                                )
                                .border(
                                    1.dp,
                                    if (a.unlocked) HydraColors.Teal.copy(alpha = 0.4f) else HydraColors.Border,
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(HydraColors.DarkBackground),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isConcealed) {
                                    Icon(Icons.Default.Lock, null, tint = HydraColors.Subtle, modifier = Modifier.size(20.dp))
                                } else {
                                    val imgUrl = if (a.unlocked || !auth.loggedIn) a.icon else a.iconGray
                                    AsyncImage(
                                        model = imgUrl,
                                        contentDescription = a.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .alpha(if (a.unlocked || !auth.loggedIn) 1f else 0.55f),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        if (isConcealed) (if (isEs) "Logro oculto" else "Hidden Achievement") else a.displayName,
                                        color = if (a.unlocked) HydraColors.TealBright else HydraColors.Muted,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (a.unlocked) {
                                        Icon(Icons.Default.CheckCircle, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Text(
                                    when {
                                        isConcealed -> if (isEs) "Pulsa A para revelar spoiler" else "Press A to reveal spoiler"
                                        a.description.isNotBlank() -> a.description
                                        else -> if (isEs) "Sin descripción" else "No description"
                                    },
                                    color = HydraColors.Body,
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                a.globalUnlockPercentage?.let { gp ->
                                    Text(
                                        "%.1f%%".format(gp),
                                        color = if (gp < 10.0) Color(0xFFFBBF24) else HydraColors.Subtle,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                if (a.points > 0L) {
                                    Text(
                                        "+${a.points} pts",
                                        color = HydraColors.TealBright,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileOverlay(
    repo: HydraRepository,
    isCompact: Boolean,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val closeFocus = remember { FocusRequester() }

    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var profile by remember { mutableStateOf<UserProfileInfo?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var syncing by remember { mutableStateOf(false) }

    val visibilityOptions = remember(s.langCode) {
        listOf(
            "PUBLIC" to s.dt("settings.public", "Public", "Público"),
            "FRIENDS" to s.dt("settings.friends_only", "Friends Only", "Solo amigos"),
            "PRIVATE" to s.dt("settings.private", "Private", "Privado"),
        )
    }

    BindRightStickScroll(listState)
    RequestInitialFocus(closeFocus, loading)

    LaunchedEffect(reloadTick) {
        loading = true
        error = null
        repo.fetchProfile()
            .onSuccess { profile = it }
            .onFailure { error = it.message }
        loading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8070709))
            .padding(if (isCompact) 10.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.98f else 0.76f)
                .fillMaxHeight(0.9f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Person, null, tint = HydraColors.TealBright, modifier = Modifier.size(20.dp))
                    Text(
                        if (isEs) "Perfil de Hydra Cloud y privacidad" else "Hydra Cloud Profile & Privacy",
                        color = HydraColors.Muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            shape = RoundedCornerShape(8.dp),
                            cornerRadius = 8.dp,
                            focusRequester = closeFocus,
                            onClick = onDismiss,
                        )
                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(if (isEs) "Cerrar (B)" else "Close (B)", color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HydraColors.Teal, strokeWidth = 3.dp)
                }
            } else if (profile == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isEs) "No se pudo cargar el perfil (${error ?: ""})" else "Could not load profile (${error ?: ""})",
                        color = HydraColors.Subtle,
                        fontSize = 13.sp,
                    )
                }
            } else {
                val p = profile!!
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "header_card") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(HydraColors.Surface)
                                .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(HydraColors.SurfaceElevated),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!p.profileImageUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = p.profileImageUrl,
                                        contentDescription = p.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Default.Person, null, tint = HydraColors.TealBright, modifier = Modifier.size(28.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(p.displayName, color = HydraColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    if (p.subscriptionStatus == "active") {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(HydraColors.TealSoft)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text("Hydra Cloud", color = HydraColors.TealBright, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                if (!p.username.isNullOrBlank()) {
                                    Text("@${p.username}", color = HydraColors.Subtle, fontSize = 11.sp)
                                }
                                if (!p.bio.isNullOrBlank()) {
                                    Text(p.bio, color = HydraColors.Body, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    item(key = "friend_code") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(HydraColors.Surface)
                                .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (isEs) "Código de amigo" else "Friend Code", color = HydraColors.Subtle, fontSize = 10.sp)
                                Text(p.id, color = HydraColors.TealBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(8.dp),
                                            cornerRadius = 8.dp,
                                            onClick = {
                                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("Hydra Friend Code", p.id))
                                                repo.showToast(s.toastCopied(p.id), log = false)
                                            },
                                        )
                                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Default.ContentCopy, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                                    Text(if (isEs) "Copiar" else "Copy", color = HydraColors.Muted, fontSize = 11.sp)
                                }
                                Row(
                                    modifier = Modifier
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(8.dp),
                                            cornerRadius = 8.dp,
                                            enabled = !syncing,
                                            onClick = {
                                                syncing = true
                                                scope.launch {
                                                    try {
                                                        repo.syncCloudLibrary()
                                                        reloadTick++
                                                    } finally {
                                                        syncing = false
                                                    }
                                                }
                                            },
                                        )
                                        .background(HydraColors.TealSoft, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Default.Sync, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                                    Text(
                                        if (syncing) "..." else (if (isEs) "Sincronizar" else "Sync"),
                                        color = HydraColors.TealBright,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "stats") {
                        val hours = p.totalPlayTimeInSeconds / 3600.0
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProfileStatChip(if (isEs) "Juegos" else "Games", p.libraryCount.toString())
                            ProfileStatChip(if (isEs) "Horas jugadas" else "Hours Played", "%.1fh".format(hours))
                            ProfileStatChip(if (isEs) "Logros" else "Achievements", p.achievementsCount.toString())
                            ProfileStatChip("Hydra Points", p.unlockedAchievementSum.toString())
                            ProfileStatChip(if (isEs) "Amigos" else "Friends", p.friendsCount.toString())
                            if (p.karma > 0L) ProfileStatChip("Karma", p.karma.toString())
                        }
                    }

                    if (p.badges.isNotEmpty()) {
                        item(key = "badges") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(HydraColors.Surface)
                                    .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(if (isEs) "Insignias" else "Badges", color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    p.badges.forEach { b ->
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(HydraColors.SurfaceElevated)
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            if (!b.url.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = b.url,
                                                    contentDescription = b.title,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            Text(b.title, color = HydraColors.Body, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "privacy") {
                        val idx = visibilityOptions.indexOfFirst { it.first.equals(p.profileVisibility, ignoreCase = true) }.coerceAtLeast(0)
                        ControllerStepperRow(
                            label = if (isEs) "Visibilidad del perfil" else "Profile Visibility",
                            subtitle = s.dpadOrAHint,
                            valueText = visibilityOptions[idx].second,
                            onStep = { delta ->
                                val next = (idx + delta + visibilityOptions.size) % visibilityOptions.size
                                val nextVal = visibilityOptions[next].first
                                profile = p.copy(profileVisibility = nextVal)
                                scope.launch { repo.updateProfilePrivacy(nextVal) }
                            },
                        )
                    }

                    item(key = "blocked_hdr") {
                        Text(
                            if (isEs) "Usuarios bloqueados (${p.blockedUsers.size})" else "Blocked Users (${p.blockedUsers.size})",
                            color = HydraColors.Muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    if (p.blockedUsers.isEmpty()) {
                        item(key = "no_blocked") {
                            Text(
                                if (isEs) "No hay usuarios bloqueados." else "No blocked users.",
                                color = HydraColors.Subtle,
                                fontSize = 12.sp,
                            )
                        }
                    } else {
                        items(p.blockedUsers, key = { it.id }) { bu ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(HydraColors.Surface)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Block, null, tint = HydraColors.Error, modifier = Modifier.size(16.dp))
                                    Text(bu.displayName, color = HydraColors.Muted, fontSize = 12.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .hydraFocusable(
                                            shape = RoundedCornerShape(7.dp),
                                            cornerRadius = 7.dp,
                                            onClick = {
                                                scope.launch {
                                                    repo.unblockUser(bu.id).onSuccess { reloadTick++ }
                                                }
                                            },
                                        )
                                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(7.dp))
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(if (isEs) "Desbloquear" else "Unblock", color = HydraColors.TealBright, fontSize = 11.sp)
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
private fun ProfileStatChip(label: String, value: String) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(HydraColors.Surface)
            .border(1.dp, HydraColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = HydraColors.Subtle, fontSize = 10.sp)
        Text(value, color = HydraColors.Muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun NotificationsOverlay(
    repo: HydraRepository,
    isCompact: Boolean,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val scope = rememberCoroutineScope()
    val state by repo.notifications.collectAsState()
    val listState = rememberLazyListState()
    val closeFocus = remember { FocusRequester() }

    BindRightStickScroll(listState)
    RequestInitialFocus(closeFocus, Unit)

    LaunchedEffect(Unit) { repo.refreshNotifications() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD8070709))
            .padding(if (isCompact) 10.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.98f else 0.72f)
                .fillMaxHeight(0.86f)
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Notifications, null, tint = HydraColors.TealBright, modifier = Modifier.size(20.dp))
                    Text(
                        "${s.dt("notifications_page.title", "Notifications", "Notificaciones")} (${state.unreadCount})",
                        color = HydraColors.Muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(8.dp),
                                cornerRadius = 8.dp,
                                onClick = { scope.launch { repo.refreshNotifications() } },
                            )
                            .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.Refresh, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                        Text(if (isEs) "Actualizar" else "Refresh", color = HydraColors.Muted, fontSize = 11.sp)
                    }
                    if (state.items.any { it.isLocal }) {
                        Row(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    onClick = { scope.launch { repo.clearAllNotifications() } },
                                )
                                .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Default.DeleteSweep, null, tint = HydraColors.Error, modifier = Modifier.size(14.dp))
                            Text(if (isEs) "Limpiar" else "Clear", color = HydraColors.Error, fontSize = 11.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(8.dp),
                                cornerRadius = 8.dp,
                                focusRequester = closeFocus,
                                onClick = onDismiss,
                            )
                            .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(if (isEs) "Cerrar (B)" else "Close (B)", color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (state.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (isEs) "No tienes notificaciones todavía." else "No notifications yet.",
                        color = HydraColors.Subtle,
                        fontSize = 13.sp,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(state.items, key = { "${it.isLocal}_${it.id}" }) { n ->
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (!n.isRead) Color(0xFF142420) else HydraColors.Surface)
                                .border(
                                    1.dp,
                                    if (!n.isRead) HydraColors.Teal.copy(alpha = 0.45f) else HydraColors.Border,
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(6.dp),
                                        cornerRadius = 6.dp,
                                        scaleOnFocus = 1.005f,
                                        onFocusStateChanged = { focused = it },
                                        onClick = {
                                            if (!n.isRead) {
                                                scope.launch { repo.markNotificationRead(n.id, n.isLocal) }
                                            }
                                        },
                                    )
                                    .background(if (focused) HydraColors.SurfaceFocused else Color.Transparent, RoundedCornerShape(6.dp))
                                    .padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (!n.isRead) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(HydraColors.TealBright),
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(n.title, color = HydraColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (n.isLocal) (if (isEs) "Local" else "Local") else "Hydra Cloud",
                                            color = HydraColors.Subtle,
                                            fontSize = 10.sp,
                                        )
                                    }
                                    if (n.body.isNotBlank()) {
                                        Text(n.body, color = HydraColors.Body, fontSize = 11.sp, lineHeight = 14.sp)
                                    }
                                    if (n.createdAt.length >= 16) {
                                        Text(
                                            n.createdAt.substring(0, 16).replace('T', ' '),
                                            color = HydraColors.Subtle,
                                            fontSize = 10.sp,
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(6.dp),
                                        cornerRadius = 6.dp,
                                        onClick = { scope.launch { repo.deleteNotification(n.id, n.isLocal) } },
                                    )
                                    .background(HydraColors.SurfaceElevated, RoundedCornerShape(6.dp))
                                    .padding(7.dp),
                            ) {
                                Icon(Icons.Default.Delete, null, tint = HydraColors.Error, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
