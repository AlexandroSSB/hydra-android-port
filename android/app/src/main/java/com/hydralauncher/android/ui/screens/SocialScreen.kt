package com.hydralauncher.android.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hydralauncher.android.core.ChatConversation
import com.hydralauncher.android.core.ChatMessageItem
import com.hydralauncher.android.core.ChatMessagesPage
import com.hydralauncher.android.core.FriendRequestItem
import com.hydralauncher.android.core.GameSummary
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.PublicUserProfile
import com.hydralauncher.android.core.SocialFriend
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val OFFICIAL_CHAT_ID = "HYDRAOFC"
private val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "🔥", "🎮")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialScreen(
    repo: HydraRepository,
    isCompact: Boolean,
    focusRequestToken: Int,
    triggerStepSignal: Pair<Int, Int>,
    dismissOverlaySignal: Int,
    dismissEditSignal: Pair<Int, Int>,
    onOverlayActiveChange: (Boolean) -> Unit,
    onEditingTextChange: (Boolean) -> Unit,
    onRequestSignIn: () -> Unit,
    onOpenGame: (GameSummary) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = S
    val auth by repo.auth.collectAsState()
    val social by repo.social.collectAsState()
    val conversations by repo.chatConversations.collectAsState()

    val subTabs = remember(s.lang) {
        listOf(
            "friends" to s.socialFriends,
            "chat" to s.socialChat,
            "requests" to s.socialRequests,
        )
    }
    var activeSubTab by remember { mutableStateOf("friends") }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<SocialFriend>?>(null) }
    var friendCodeInput by remember { mutableStateOf("") }
    var addMode by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }

    // Chat state
    var activeChatId by remember { mutableStateOf<String?>(null) }
    var activeChatName by remember { mutableStateOf("") }
    var activeChatAvatar by remember { mutableStateOf<String?>(null) }
    var activeChatOfficial by remember { mutableStateOf(false) }
    var chatPage by remember { mutableStateOf(ChatMessagesPage()) }
    var loadingChat by remember { mutableStateOf(false) }
    var draftMessage by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessageItem?>(null) }
    var actionTargetMessage by remember { mutableStateOf<ChatMessageItem?>(null) }
    var sendingMessage by remember { mutableStateOf(false) }

    // Profile overlays
    var showOwnProfile by remember { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    var viewingUserId by remember { mutableStateOf<String?>(null) }

    var lastTrigger by remember { mutableIntStateOf(triggerStepSignal.first) }
    var lastDismiss by remember { mutableIntStateOf(dismissOverlaySignal) }

    val primaryFocus = remember { FocusRequester() }
    val profileBtnFocus = remember { FocusRequester() }
    val friendsListState = rememberLazyListState()
    val requestsListState = rememberLazyListState()
    val chatMessagesState = rememberLazyListState()

    val overlayOpen = showOwnProfile || showNotifications || viewingUserId != null || actionTargetMessage != null
    LaunchedEffect(overlayOpen) { onOverlayActiveChange(overlayOpen) }

    LaunchedEffect(dismissOverlaySignal) {
        if (dismissOverlaySignal != lastDismiss) {
            lastDismiss = dismissOverlaySignal
            when {
                actionTargetMessage != null -> actionTargetMessage = null
                viewingUserId != null -> viewingUserId = null
                showOwnProfile -> showOwnProfile = false
                showNotifications -> showNotifications = false
            }
        }
    }

    LaunchedEffect(triggerStepSignal.first) {
        if (triggerStepSignal.first != lastTrigger && !overlayOpen && auth.loggedIn) {
            lastTrigger = triggerStepSignal.first
            val idx = subTabs.indexOfFirst { it.first == activeSubTab }.coerceAtLeast(0)
            activeSubTab = subTabs[(idx + triggerStepSignal.second).mod(subTabs.size)].first
        }
    }

    LaunchedEffect(auth.loggedIn) {
        if (auth.loggedIn) {
            refreshing = true
            repo.refreshSocial()
            repo.refreshChats()
            refreshing = false
        }
    }

    // Periodic refresh while Social tab is visible
    LaunchedEffect(auth.loggedIn, activeSubTab, activeChatId) {
        if (!auth.loggedIn) return@LaunchedEffect
        while (true) {
            delay(if (activeSubTab == "chat" && activeChatId != null) 4_000L else 25_000L)
            if (activeSubTab == "chat" && activeChatId != null) {
                val fid = activeChatId ?: continue
                repo.fetchChatMessages(fid).onSuccess { page ->
                    val prevLast = chatPage.messages.lastOrNull()?.seq ?: 0L
                    val newLast = page.messages.lastOrNull()?.seq ?: 0L
                    chatPage = page
                    if (newLast > prevLast && page.messages.isNotEmpty()) {
                        repo.markChatRead(fid, newLast)
                    }
                }
            } else {
                repo.refreshSocial()
                if (activeSubTab == "chat") repo.refreshChats()
            }
        }
    }

    // Load messages whenever activeChatId changes
    LaunchedEffect(activeChatId, auth.loggedIn) {
        val fid = activeChatId ?: return@LaunchedEffect
        if (!auth.loggedIn) return@LaunchedEffect
        loadingChat = true
        replyTarget = null
        actionTargetMessage = null
        repo.fetchChatMessages(fid).onSuccess { page ->
            chatPage = page
            val lastSeq = page.messages.lastOrNull()?.seq ?: 0L
            if (lastSeq > 0L) {
                repo.markChatRead(fid, lastSeq)
            }
        }
        loadingChat = false
        if (chatPage.messages.isNotEmpty()) {
            runCatching { chatMessagesState.scrollToItem(chatPage.messages.lastIndex) }
        }
    }

    // Debounced friend search
    LaunchedEffect(searchQuery, auth.loggedIn) {
        if (!auth.loggedIn) return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            searchResults = null
            return@LaunchedEffect
        }
        delay(280)
        repo.searchFriends(q).onSuccess { searchResults = it }
    }

    fun openChatWith(friendId: String, name: String, avatar: String?, isOfficial: Boolean = false) {
        activeChatId = friendId
        activeChatName = name
        activeChatAvatar = avatar
        activeChatOfficial = isOfficial || friendId == OFFICIAL_CHAT_ID
        activeSubTab = "chat"
    }

    // Auto-select first conversation when entering chat tab if none chosen
    LaunchedEffect(activeSubTab, conversations) {
        if (activeSubTab == "chat" && activeChatId == null && conversations.isNotEmpty()) {
            val first = conversations.first()
            activeChatId = first.friendId
            activeChatName = first.displayName
            activeChatAvatar = first.profileImageUrl
            activeChatOfficial = first.isOfficial
        }
    }

    when (activeSubTab) {
        "friends" -> BindRightStickScroll(friendsListState, enabled = !overlayOpen)
        "requests" -> BindRightStickScroll(requestsListState, enabled = !overlayOpen)
        "chat" -> BindRightStickScroll(chatMessagesState, enabled = !overlayOpen)
    }

    RequestInitialFocus(primaryFocus, Pair(focusRequestToken, auth.loggedIn))

    Box(modifier = Modifier.fillMaxSize()) {
        if (!auth.loggedIn) {
            // Signed-out hero card with 1-tap Sign In
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(if (isCompact) 0.96f else 0.62f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(HydraColors.TealSoft)
                            .border(1.dp, HydraColors.Teal.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Group,
                            contentDescription = null,
                            tint = HydraColors.TealBright,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text(
                        s.socialSignInTitle,
                        color = HydraColors.Muted,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        s.socialSignInDesc,
                        color = HydraColors.Body,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .hydraFocusable(
                                shape = RoundedCornerShape(8.dp),
                                cornerRadius = 8.dp,
                                focusRequester = primaryFocus,
                                onClick = onRequestSignIn,
                            )
                            .background(HydraColors.Teal, RoundedCornerShape(8.dp))
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Login,
                                contentDescription = null,
                                tint = Color(0xFF071A16),
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                s.signIn,
                                color = Color(0xFF071A16),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        } else {
            val receivedRequests = remember(social.requests) {
                social.requests.filter { it.type == "RECEIVED" }
            }
            val sentRequests = remember(social.requests) {
                social.requests.filter { it.type == "SENT" }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Top identity + Friend Code + sub-tabs row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        SocialAvatar(
                            url = auth.profileImageUrl,
                            name = auth.displayName ?: auth.username ?: "H",
                            sizeDp = 36,
                            online = true,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                auth.displayName ?: auth.username ?: "Hydra",
                                color = HydraColors.Muted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${social.onlineFriends} ${s.socialOnline.lowercase()}  •  ${social.totalFriends} ${s.socialFriends.lowercase()}",
                                color = HydraColors.TealBright,
                                fontSize = 10.sp,
                            )
                        }
                        if (social.myId.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(6.dp),
                                        cornerRadius = 6.dp,
                                        downFocus = primaryFocus,
                                        onClick = {
                                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Hydra Friend Code", social.myId))
                                            repo.showToast(s.toastCopied(social.myId))
                                        },
                                    )
                                    .background(HydraColors.SurfaceElevated, RoundedCornerShape(6.dp))
                                    .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "${s.socialFriendCode}: ${social.myId}",
                                        color = HydraColors.Body,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = null,
                                        tint = HydraColors.Subtle,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        SocialIconBtn(
                            icon = Icons.Default.Person,
                            label = if (s.lang == AppLang.ES) "Perfil" else "Profile",
                            focusRequester = profileBtnFocus,
                            downFocus = primaryFocus,
                            onClick = { showOwnProfile = true },
                        )
                        SocialIconBtn(
                            icon = Icons.Default.Notifications,
                            label = null,
                            downFocus = primaryFocus,
                            onClick = { showNotifications = true },
                        )
                        SocialIconBtn(
                            icon = Icons.Default.Refresh,
                            label = null,
                            downFocus = primaryFocus,
                            onClick = {
                                scope.launch {
                                    refreshing = true
                                    repo.refreshSocial()
                                    repo.refreshChats()
                                    activeChatId?.let { fid ->
                                        repo.fetchChatMessages(fid).onSuccess { chatPage = it }
                                    }
                                    refreshing = false
                                }
                            },
                        )
                    }
                }

                // Sub-tabs row (LT/RT switchable)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    subTabs.forEachIndexed { idx, (key, title) ->
                        val selected = activeSubTab == key
                        val badgeCount = when (key) {
                            "chat" -> social.chatUnreadTotal
                            "requests" -> receivedRequests.size.toLong()
                            else -> 0L
                        }
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(20.dp),
                                    cornerRadius = 20.dp,
                                    focusRequester = if (idx == 0) primaryFocus else null,
                                    upFocus = profileBtnFocus,
                                    onClick = {
                                        activeSubTab = key
                                        if (key == "chat") scope.launch { repo.refreshChats() }
                                        if (key == "friends" || key == "requests") scope.launch { repo.refreshSocial() }
                                    },
                                )
                                .background(
                                    if (selected) HydraColors.TealSoft else HydraColors.Surface,
                                    RoundedCornerShape(20.dp),
                                )
                                .border(
                                    1.dp,
                                    if (selected) HydraColors.Teal else HydraColors.Border,
                                    RoundedCornerShape(20.dp),
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    title,
                                    color = if (selected) HydraColors.TealBright else HydraColors.Body,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                                if (badgeCount > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                                            .clip(CircleShape)
                                            .background(HydraColors.Teal)
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            if (badgeCount > 99) "99+" else "$badgeCount",
                                            color = Color(0xFF071A16),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (refreshing) {
                        CircularProgressIndicator(
                            color = HydraColors.Teal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Active sub-tab body
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeSubTab) {
                        "friends" -> FriendsTabContent(
                            friends = searchResults ?: social.friends,
                            officialUnread = social.officialUnread,
                            searchQuery = searchQuery,
                            addMode = addMode,
                            friendCodeInput = friendCodeInput,
                            listState = friendsListState,
                            dismissEditSignal = dismissEditSignal,
                            onEditingTextChange = onEditingTextChange,
                            onSearchChange = { searchQuery = it },
                            onToggleAddMode = { addMode = !addMode },
                            onFriendCodeChange = { raw ->
                                friendCodeInput = raw.trim().take(8)
                            },
                            onSendFriendRequest = {
                                val code = friendCodeInput.trim()
                                if (code.isNotEmpty()) {
                                    scope.launch {
                                        repo.sendFriendAction("SEND", code).onSuccess {
                                            friendCodeInput = ""
                                            addMode = false
                                        }
                                    }
                                }
                            },
                            onLookupProfile = {
                                val code = friendCodeInput.trim()
                                if (code.length == 8) viewingUserId = code
                                else repo.showToast(
                                    if (s.lang == AppLang.ES) "El código de amigo debe tener 8 caracteres"
                                    else "Friend code must be 8 characters",
                                )
                            },
                            onOpenOfficialChat = {
                                openChatWith(OFFICIAL_CHAT_ID, "Hydra", null, isOfficial = true)
                            },
                            onMessageFriend = { f ->
                                openChatWith(f.id, f.displayName, f.profileImageUrl, f.isOfficial)
                            },
                            onViewFriendProfile = { f ->
                                viewingUserId = f.id
                            },
                        )

                        "chat" -> ChatTabContent(
                            conversations = conversations,
                            activeChatId = activeChatId,
                            activeChatName = activeChatName,
                            activeChatAvatar = activeChatAvatar,
                            activeChatOfficial = activeChatOfficial,
                            chatPage = chatPage,
                            loadingChat = loadingChat,
                            draftMessage = draftMessage,
                            replyTarget = replyTarget,
                            sendingMessage = sendingMessage,
                            messagesListState = chatMessagesState,
                            dismissEditSignal = dismissEditSignal,
                            onEditingTextChange = onEditingTextChange,
                            onSelectConversation = { conv ->
                                activeChatId = conv.friendId
                                activeChatName = conv.displayName
                                activeChatAvatar = conv.profileImageUrl
                                activeChatOfficial = conv.isOfficial
                            },
                            onDraftChange = { draftMessage = it },
                            onClearReply = { replyTarget = null },
                            onSelectMessage = { msg ->
                                if (!msg.hidden && !activeChatOfficial) {
                                    actionTargetMessage = msg
                                }
                            },
                            onViewProfile = { fid ->
                                if (fid != OFFICIAL_CHAT_ID) viewingUserId = fid
                            },
                            onSend = {
                                val fid = activeChatId ?: return@ChatTabContent
                                val text = draftMessage.trim()
                                if (text.isEmpty() || sendingMessage) return@ChatTabContent
                                sendingMessage = true
                                val replySeq = replyTarget?.seq
                                scope.launch {
                                    repo.sendChatMessage(fid, text, replySeq).onSuccess {
                                        draftMessage = ""
                                        replyTarget = null
                                        repo.fetchChatMessages(fid).onSuccess { page ->
                                            chatPage = page
                                            if (page.messages.isNotEmpty()) {
                                                runCatching { chatMessagesState.animateScrollToItem(page.messages.lastIndex) }
                                            }
                                        }
                                        repo.refreshChats()
                                    }
                                    sendingMessage = false
                                }
                            },
                        )

                        "requests" -> RequestsTabContent(
                            received = receivedRequests,
                            sent = sentRequests,
                            listState = requestsListState,
                            onAccept = { id -> scope.launch { repo.sendFriendAction("ACCEPTED", id) } },
                            onRefuse = { id -> scope.launch { repo.sendFriendAction("REFUSED", id) } },
                            onCancel = { id -> scope.launch { repo.sendFriendAction("CANCEL", id) } },
                            onViewProfile = { id -> viewingUserId = id },
                        )
                    }
                }
            }
        }

        // Message quick-actions overlay (Reply + Quick Reactions)
        val msgAction = actionTargetMessage
        if (msgAction != null && activeChatId != null) {
            val fid = activeChatId!!
            val replyBtnFocus = remember { FocusRequester() }
            RequestInitialFocus(replyBtnFocus, msgAction.seq)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xC8060608))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(HydraColors.DarkBackground)
                        .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        msgAction.body.ifBlank { "..." },
                        color = HydraColors.Body,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(s.socialReact, color = HydraColors.Subtle, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val myExisting = msgAction.reactions.firstOrNull { it.fromMe }?.emoji
                        QUICK_REACTIONS.forEach { emoji ->
                            val active = myExisting == emoji
                            Box(
                                modifier = Modifier
                                    .hydraFocusable(
                                        shape = RoundedCornerShape(8.dp),
                                        cornerRadius = 8.dp,
                                        onClick = {
                                            actionTargetMessage = null
                                            scope.launch {
                                                repo.reactChatMessage(fid, msgAction.seq, if (active) null else emoji)
                                                repo.fetchChatMessages(fid).onSuccess { chatPage = it }
                                            }
                                        },
                                    )
                                    .background(
                                        if (active) HydraColors.TealSoft else HydraColors.Surface,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .border(
                                        1.dp,
                                        if (active) HydraColors.Teal else HydraColors.Border,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(emoji, fontSize = 16.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    focusRequester = replyBtnFocus,
                                    onClick = {
                                        replyTarget = msgAction
                                        actionTargetMessage = null
                                    },
                                )
                                .background(HydraColors.TealSoft, RoundedCornerShape(8.dp))
                                .border(1.dp, HydraColors.Teal, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Filled.Reply, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                                Text(s.socialReply, color = HydraColors.TealBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    onClick = { actionTargetMessage = null },
                                )
                                .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text("${s.close} (B)", color = HydraColors.Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (showOwnProfile) {
            ProfileOverlay(
                repo = repo,
                isCompact = isCompact,
                onDismiss = { showOwnProfile = false },
            )
        }

        if (showNotifications) {
            NotificationsOverlay(
                repo = repo,
                isCompact = isCompact,
                onDismiss = { showNotifications = false },
            )
        }

        val viewUid = viewingUserId
        if (viewUid != null) {
            PublicUserProfileOverlay(
                repo = repo,
                userId = viewUid,
                myId = social.myId,
                isCompact = isCompact,
                onMessage = { profile ->
                    viewingUserId = null
                    openChatWith(profile.id, profile.displayName, profile.profileImageUrl)
                },
                onOpenGame = { game ->
                    viewingUserId = null
                    onOpenGame(game)
                },
                onOpenUser = { uid ->
                    viewingUserId = uid
                },
                onDismiss = { viewingUserId = null },
            )
        }
    }
}

@Composable
private fun FriendsTabContent(
    friends: List<SocialFriend>,
    officialUnread: Long,
    searchQuery: String,
    addMode: Boolean,
    friendCodeInput: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleAddMode: () -> Unit,
    onFriendCodeChange: (String) -> Unit,
    onSendFriendRequest: () -> Unit,
    onLookupProfile: () -> Unit,
    onOpenOfficialChat: () -> Unit,
    onMessageFriend: (SocialFriend) -> Unit,
    onViewFriendProfile: (SocialFriend) -> Unit,
) {
    val s = S
    val online = remember(friends) { friends.filter { it.isOnline } }
    val offline = remember(friends) { friends.filter { !it.isOnline } }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Search / Add friend toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (addMode) {
                ControllerTextField(
                    value = friendCodeInput,
                    onValueChange = onFriendCodeChange,
                    placeholder = "${s.socialFriendCode} (8 chars)...",
                    modifier = Modifier.weight(1f),
                    dismissEditingSignal = dismissEditSignal,
                    onEditingChanged = onEditingTextChange,
                    onSubmit = onSendFriendRequest,
                )
                SocialPillButton(
                    icon = Icons.Default.PersonAdd,
                    label = s.socialSendRequest,
                    accent = true,
                    onClick = onSendFriendRequest,
                )
                SocialPillButton(
                    icon = Icons.Default.Person,
                    label = s.socialViewProfile,
                    onClick = onLookupProfile,
                )
                SocialPillButton(
                    icon = Icons.Default.Close,
                    label = s.cancel,
                    onClick = onToggleAddMode,
                )
            } else {
                ControllerTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = s.socialSearchFriends,
                    leadingIcon = Icons.Default.Search,
                    modifier = Modifier.weight(1f),
                    dismissEditingSignal = dismissEditSignal,
                    onEditingChanged = onEditingTextChange,
                )
                SocialPillButton(
                    icon = Icons.Default.PersonAdd,
                    label = s.socialAddFriend,
                    accent = true,
                    onClick = onToggleAddMode,
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            // Official Hydra Announcements row (mirrors Desktop FriendsWindow)
            item(key = "hydra_official") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hydraFocusable(
                            shape = RoundedCornerShape(10.dp),
                            cornerRadius = 10.dp,
                            onClick = onOpenOfficialChat,
                        )
                        .background(HydraColors.Surface, RoundedCornerShape(10.dp))
                        .border(1.dp, HydraColors.Teal.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(HydraColors.TealSoft)
                                .border(1.dp, HydraColors.Teal, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("H", color = HydraColors.TealBright, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Hydra", color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Icon(Icons.Default.Verified, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                            }
                            Text(s.socialOfficialChannel, color = HydraColors.Body, fontSize = 11.sp)
                        }
                    }
                    if (officialUnread > 0L) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                                .clip(CircleShape)
                                .background(HydraColors.Teal)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("$officialUnread", color = Color(0xFF071A16), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (online.isNotEmpty()) {
                item(key = "hdr_online") {
                    Text(
                        "${s.socialOnline} (${online.size})",
                        color = HydraColors.TealBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(online, key = { "on_${it.id}" }) { friend ->
                    FriendRowCard(
                        friend = friend,
                        onMessage = { onMessageFriend(friend) },
                        onProfile = { onViewFriendProfile(friend) },
                    )
                }
            }

            if (offline.isNotEmpty()) {
                item(key = "hdr_offline") {
                    Text(
                        "${s.socialOffline} (${offline.size})",
                        color = HydraColors.Subtle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(offline, key = { "off_${it.id}" }) { friend ->
                    FriendRowCard(
                        friend = friend,
                        onMessage = { onMessageFriend(friend) },
                        onProfile = { onViewFriendProfile(friend) },
                    )
                }
            }

            if (friends.isEmpty()) {
                item(key = "empty_friends") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(HydraColors.Surface)
                            .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(s.socialNoFriends, color = HydraColors.Body, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendRowCard(
    friend: SocialFriend,
    onMessage: () -> Unit,
    onProfile: () -> Unit,
) {
    val s = S
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(HydraColors.Surface)
            .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .hydraFocusable(
                    shape = RoundedCornerShape(8.dp),
                    cornerRadius = 8.dp,
                    scaleOnFocus = 1.012f,
                    onClick = onMessage,
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SocialAvatar(
                    url = friend.profileImageUrl,
                    name = friend.displayName,
                    sizeDp = 38,
                    online = friend.isOnline,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        friend.displayName,
                        color = HydraColors.Muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (friend.currentGame != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.SportsEsports,
                                contentDescription = null,
                                tint = HydraColors.TealBright,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                s.socialPlaying(friend.currentGame.title),
                                color = HydraColors.TealBright,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(
                            if (friend.isOnline) s.socialOnline else s.socialOffline,
                            color = if (friend.isOnline) Color(0xFF22C55E) else HydraColors.Subtle,
                            fontSize = 10.sp,
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(HydraColors.TealSoft)
                    .border(1.dp, HydraColors.Teal.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Filled.Chat, null, tint = HydraColors.TealBright, modifier = Modifier.size(13.dp))
                    Text(
                        if (friend.unreadCount > 0) "${s.socialMessage} (${friend.unreadCount})" else s.socialMessage,
                        color = HydraColors.TealBright,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .hydraFocusable(
                    shape = RoundedCornerShape(7.dp),
                    cornerRadius = 7.dp,
                    onClick = onProfile,
                )
                .background(HydraColors.SurfaceElevated, RoundedCornerShape(7.dp))
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(7.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Default.Person, contentDescription = s.socialViewProfile, tint = HydraColors.Muted, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun ChatTabContent(
    conversations: List<ChatConversation>,
    activeChatId: String?,
    activeChatName: String,
    activeChatAvatar: String?,
    activeChatOfficial: Boolean,
    chatPage: ChatMessagesPage,
    loadingChat: Boolean,
    draftMessage: String,
    replyTarget: ChatMessageItem?,
    sendingMessage: Boolean,
    messagesListState: androidx.compose.foundation.lazy.LazyListState,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onSelectConversation: (ChatConversation) -> Unit,
    onDraftChange: (String) -> Unit,
    onClearReply: () -> Unit,
    onSelectMessage: (ChatMessageItem) -> Unit,
    onViewProfile: (String) -> Unit,
    onSend: () -> Unit,
) {
    val s = S
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Left: Conversations sidebar
        Column(
            modifier = Modifier
                .weight(0.35f)
                .fillMaxHeight()
                .focusGroup()
                .clip(RoundedCornerShape(10.dp))
                .background(HydraColors.Surface)
                .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (conversations.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                    Text(s.socialNoChats, color = HydraColors.Subtle, fontSize = 11.sp, lineHeight = 16.sp)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(conversations, key = { it.friendId }) { conv ->
                        val selected = conv.friendId == activeChatId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .hydraFocusable(
                                    shape = RoundedCornerShape(8.dp),
                                    cornerRadius = 8.dp,
                                    onClick = { onSelectConversation(conv) },
                                )
                                .background(
                                    if (selected) HydraColors.TealSoft else HydraColors.SurfaceElevated,
                                    RoundedCornerShape(8.dp),
                                )
                                .border(
                                    1.dp,
                                    if (selected) HydraColors.Teal else Color.Transparent,
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (conv.isOfficial) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(HydraColors.TealSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("H", color = HydraColors.TealBright, fontWeight = FontWeight.Black, fontSize = 14.sp)
                                }
                            } else {
                                SocialAvatar(url = conv.profileImageUrl, name = conv.displayName, sizeDp = 32, online = false)
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        conv.displayName,
                                        color = if (selected) HydraColors.TealBright else HydraColors.Muted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (conv.isOfficial) {
                                        Icon(Icons.Default.Verified, null, tint = HydraColors.TealBright, modifier = Modifier.size(12.dp))
                                    }
                                }
                                Text(
                                    conv.lastMessageBody.ifBlank { "..." },
                                    color = HydraColors.Subtle,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (conv.unreadCount > 0L) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                        .clip(CircleShape)
                                        .background(HydraColors.Teal)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (conv.unreadCount > 99) "99+" else "${conv.unreadCount}",
                                        color = Color(0xFF071A16),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right: Active message thread + composer
        Column(
            modifier = Modifier
                .weight(0.65f)
                .fillMaxHeight()
                .focusGroup()
                .clip(RoundedCornerShape(10.dp))
                .background(HydraColors.Surface)
                .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp)),
        ) {
            if (activeChatId == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(s.socialNoChats, color = HydraColors.Body, fontSize = 12.sp)
                }
            } else {
                // Thread header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HydraColors.DarkBackground)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (activeChatOfficial) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(HydraColors.TealSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("H", color = HydraColors.TealBright, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                        } else {
                            SocialAvatar(url = activeChatAvatar, name = activeChatName, sizeDp = 28, online = false)
                        }
                        Text(activeChatName, color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (activeChatOfficial) {
                            Icon(Icons.Default.Verified, null, tint = HydraColors.TealBright, modifier = Modifier.size(14.dp))
                        }
                    }
                    if (!activeChatOfficial) {
                        SocialPillButton(
                            icon = Icons.Default.Person,
                            label = s.socialViewProfile,
                            onClick = { onViewProfile(activeChatId) },
                        )
                    }
                }

                // Messages list
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                    if (loadingChat && chatPage.messages.isEmpty()) {
                        CircularProgressIndicator(
                            color = HydraColors.Teal,
                            strokeWidth = 2.dp,
                            modifier = Modifier.align(Alignment.Center).size(24.dp),
                        )
                    } else {
                        LazyColumn(
                            state = messagesListState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                        ) {
                            items(chatPage.messages, key = { "${it.seq}_${it.clientNonce}" }) { msg ->
                                ChatMessageBubble(
                                    msg = msg,
                                    interactive = !activeChatOfficial && !msg.hidden,
                                    onClick = { onSelectMessage(msg) },
                                )
                            }
                        }
                    }
                }

                // Reply bar
                if (replyTarget != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HydraColors.DarkBackground)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${s.socialReply}: ${replyTarget.body}",
                            color = HydraColors.TealBright,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .hydraFocusable(shape = CircleShape, cornerRadius = 12.dp, onClick = onClearReply)
                                .padding(4.dp),
                        ) {
                            Icon(Icons.Default.Close, null, tint = HydraColors.Subtle, modifier = Modifier.size(14.dp))
                        }
                    }
                }

                // Composer or read-only banner
                if (activeChatOfficial || !chatPage.canSend) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HydraColors.DarkBackground)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(s.socialReadOnlyChannel, color = HydraColors.Subtle, fontSize = 11.sp)
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HydraColors.DarkBackground)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ControllerTextField(
                            value = draftMessage,
                            onValueChange = onDraftChange,
                            placeholder = s.socialTypeMessage,
                            modifier = Modifier.weight(1f),
                            dismissEditingSignal = dismissEditSignal,
                            onEditingChanged = onEditingTextChange,
                            onSubmit = onSend,
                        )
                        SocialPillButton(
                            icon = Icons.AutoMirrored.Filled.Send,
                            label = if (sendingMessage) "..." else s.socialSend,
                            accent = true,
                            onClick = onSend,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    msg: ChatMessageItem,
    interactive: Boolean,
    onClick: () -> Unit,
) {
    val align = if (msg.fromMe) Alignment.End else Alignment.Start
    val bg = when {
        msg.hidden -> HydraColors.SurfaceElevated.copy(alpha = 0.5f)
        msg.fromMe -> HydraColors.TealSoft
        else -> HydraColors.SurfaceElevated
    }
    val borderColor = if (msg.fromMe && !msg.hidden) HydraColors.Teal.copy(alpha = 0.55f) else HydraColors.Border
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .then(
                    if (interactive) {
                        Modifier.hydraFocusable(
                            shape = RoundedCornerShape(10.dp),
                            cornerRadius = 10.dp,
                            onClick = onClick,
                        )
                    } else {
                        Modifier.clip(RoundedCornerShape(10.dp))
                    },
                )
                .background(bg, RoundedCornerShape(10.dp))
                .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            msg.replyTo?.let { r ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x44000000))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        if (r.hidden) "..." else r.body.ifBlank { "Image" },
                        color = HydraColors.Subtle,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (msg.body.isNotBlank() || msg.hidden) {
                Text(
                    text = if (msg.hidden) "[Removed]" else msg.body,
                    color = if (msg.hidden) HydraColors.Subtle else HydraColors.Muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
            msg.attachmentUrls.forEach { url ->
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
            if (msg.reactions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    msg.reactions.groupBy { it.emoji }.forEach { (emoji, list) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(HydraColors.DarkBackground)
                                .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                if (list.size > 1) "$emoji ${list.size}" else emoji,
                                color = HydraColors.Muted,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestsTabContent(
    received: List<FriendRequestItem>,
    sent: List<FriendRequestItem>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onAccept: (String) -> Unit,
    onRefuse: (String) -> Unit,
    onCancel: (String) -> Unit,
    onViewProfile: (String) -> Unit,
) {
    val s = S
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        if (received.isNotEmpty()) {
            item(key = "hdr_rec") {
                Text("${s.socialReceived} (${received.size})", color = HydraColors.TealBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            items(received, key = { "rec_${it.id}" }) { req ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        SocialAvatar(url = req.profileImageUrl, name = req.displayName, sizeDp = 36, online = false)
                        Text(req.displayName, color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SocialPillButton(Icons.Default.Check, s.socialAccept, accent = true) { onAccept(req.id) }
                        SocialPillButton(Icons.Default.Close, s.socialRefuse) { onRefuse(req.id) }
                        SocialPillButton(Icons.Default.Person, s.socialViewProfile) { onViewProfile(req.id) }
                    }
                }
            }
        }

        if (sent.isNotEmpty()) {
            item(key = "hdr_sent") {
                Text("${s.socialSent} (${sent.size})", color = HydraColors.Subtle, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            items(sent, key = { "sent_${it.id}" }) { req ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        SocialAvatar(url = req.profileImageUrl, name = req.displayName, sizeDp = 36, online = false)
                        Text(req.displayName, color = HydraColors.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SocialPillButton(Icons.Default.Close, s.socialCancelRequest) { onCancel(req.id) }
                        SocialPillButton(Icons.Default.Person, s.socialViewProfile) { onViewProfile(req.id) }
                    }
                }
            }
        }

        if (received.isEmpty() && sent.isEmpty()) {
            item(key = "empty_reqs") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(HydraColors.Surface)
                        .border(1.dp, HydraColors.Border, RoundedCornerShape(10.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(s.socialNoRequests, color = HydraColors.Body, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PublicUserProfileOverlay(
    repo: HydraRepository,
    userId: String,
    myId: String,
    isCompact: Boolean,
    onMessage: (PublicUserProfile) -> Unit,
    onOpenGame: (GameSummary) -> Unit,
    onOpenUser: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val s = S
    val isEs = s.lang == AppLang.ES
    var profile by remember { mutableStateOf<PublicUserProfile?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val closeFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()

    BindRightStickScroll(listState)
    RequestInitialFocus(closeFocus, userId)

    LaunchedEffect(userId) {
        loading = true
        error = null
        repo.fetchUserProfile(userId)
            .onSuccess { profile = it }
            .onFailure { error = it.message }
        loading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC060608))
            .padding(if (isCompact) 12.dp else 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.96f else 0.78f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp)),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    profile?.displayName ?: userId,
                    color = HydraColors.Muted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Box(
                    modifier = Modifier
                        .hydraFocusable(shape = RoundedCornerShape(7.dp), cornerRadius = 7.dp, focusRequester = closeFocus, onClick = onDismiss)
                        .background(HydraColors.Surface, RoundedCornerShape(7.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text("${s.close} (B)", color = HydraColors.Muted, fontSize = 12.sp)
                }
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = HydraColors.Teal)
                }
            } else if (error != null || profile == null) {
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text(error ?: "Profile unavailable", color = HydraColors.Error, fontSize = 13.sp)
                }
            } else {
                val p = profile!!
                val isSelf = p.id == myId && myId.isNotEmpty()
                val isFriend = p.relationStatus.equals("ACCEPTED", ignoreCase = true)
                val isPending = p.relationStatus.equals("PENDING", ignoreCase = true)
                val sentByMe = isPending && p.relationAId == myId

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Banner + Identity + Actions
                    item(key = "hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(HydraColors.Surface)
                                .border(1.dp, HydraColors.Border, RoundedCornerShape(12.dp)),
                        ) {
                            if (!p.backgroundImageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = p.backgroundImageUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(0xE6141518), Color(0xAA141518)),
                                            ),
                                        ),
                                )
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SocialAvatar(url = p.profileImageUrl, name = p.displayName, sizeDp = 56, online = false)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(p.displayName, color = HydraColors.Muted, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            buildString {
                                                p.username?.let { append("@$it  •  ") }
                                                append("ID: ${p.id}")
                                            },
                                            color = HydraColors.Subtle,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                        if (!p.bio.isNullOrBlank()) {
                                            Text(p.bio, color = HydraColors.Body, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }

                                // Stats strip
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val hrs = p.totalPlayTimeInSeconds / 3600L
                                    StatBadge(s.tabLibrary, "${p.libraryCount}")
                                    StatBadge(s.socialFriends, "${p.friendsCount}")
                                    StatBadge(if (isEs) "Logros" else "Achievements", "${p.achievementsCount}")
                                    StatBadge(if (isEs) "Tiempo" else "Playtime", "${hrs}h")
                                }

                                // Actions
                                if (!isSelf) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (isFriend) {
                                            SocialPillButton(Icons.AutoMirrored.Filled.Chat, s.socialMessage, accent = true) {
                                                onMessage(p)
                                            }
                                            SocialPillButton(Icons.Default.PersonRemove, s.socialRemoveFriend) {
                                                if (!busy) {
                                                    busy = true
                                                    scope.launch {
                                                        repo.sendFriendAction("UNDO_FRIENDSHIP", p.id)
                                                        repo.fetchUserProfile(userId).onSuccess { profile = it }
                                                        busy = false
                                                    }
                                                }
                                            }
                                        } else if (isPending && sentByMe) {
                                            SocialPillButton(Icons.Default.Close, s.socialCancelRequest) {
                                                if (!busy) {
                                                    busy = true
                                                    scope.launch {
                                                        repo.sendFriendAction("CANCEL", p.relationBId ?: p.id)
                                                        repo.fetchUserProfile(userId).onSuccess { profile = it }
                                                        busy = false
                                                    }
                                                }
                                            }
                                        } else if (isPending) {
                                            SocialPillButton(Icons.Default.Check, s.socialAccept, accent = true) {
                                                if (!busy) {
                                                    busy = true
                                                    scope.launch {
                                                        repo.sendFriendAction("ACCEPTED", p.relationAId ?: p.id)
                                                        repo.fetchUserProfile(userId).onSuccess { profile = it }
                                                        busy = false
                                                    }
                                                }
                                            }
                                            SocialPillButton(Icons.Default.Close, s.socialRefuse) {
                                                if (!busy) {
                                                    busy = true
                                                    scope.launch {
                                                        repo.sendFriendAction("REFUSED", p.relationAId ?: p.id)
                                                        repo.fetchUserProfile(userId).onSuccess { profile = it }
                                                        busy = false
                                                    }
                                                }
                                            }
                                        } else {
                                            SocialPillButton(Icons.Default.PersonAdd, s.socialAddFriend, accent = true) {
                                                if (!busy) {
                                                    busy = true
                                                    scope.launch {
                                                        repo.sendFriendAction("SEND", p.id)
                                                        repo.fetchUserProfile(userId).onSuccess { profile = it }
                                                        busy = false
                                                    }
                                                }
                                            }
                                        }
                                        SocialPillButton(Icons.Default.Block, s.socialBlockUser) {
                                            if (!busy) {
                                                busy = true
                                                scope.launch {
                                                    repo.sendFriendAction("BLOCK", p.id)
                                                    busy = false
                                                    onDismiss()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // User Library
                    if (p.library.isNotEmpty()) {
                        item(key = "lib_hdr") {
                            Text(
                                "${s.tabLibrary} (${p.library.size})",
                                color = HydraColors.Muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        item(key = "lib_grid") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                p.library.take(18).forEach { g ->
                                    Column(
                                        modifier = Modifier
                                            .width(128.dp)
                                            .hydraFocusable(
                                                shape = RoundedCornerShape(8.dp),
                                                cornerRadius = 8.dp,
                                                onClick = {
                                                    onOpenGame(
                                                        GameSummary(
                                                            shop = g.shop,
                                                            objectId = g.objectId,
                                                            title = g.title,
                                                            coverImageUrl = g.coverImageUrl,
                                                        ),
                                                    )
                                                },
                                            )
                                            .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                                            .border(1.dp, HydraColors.Border, RoundedCornerShape(8.dp))
                                            .padding(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        AsyncImage(
                                            model = g.coverImageUrl,
                                            contentDescription = g.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(HydraColors.SurfaceElevated),
                                        )
                                        Text(
                                            g.title,
                                            color = HydraColors.Muted,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Mutual / User's Friends
                    if (p.friends.isNotEmpty()) {
                        item(key = "fr_hdr") {
                            Text(
                                "${s.socialFriends} (${p.friends.size})",
                                color = HydraColors.Muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        item(key = "fr_row") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                p.friends.forEach { f ->
                                    Row(
                                        modifier = Modifier
                                            .hydraFocusable(
                                                shape = RoundedCornerShape(8.dp),
                                                cornerRadius = 8.dp,
                                                onClick = { onOpenUser(f.id) },
                                            )
                                            .background(HydraColors.Surface, RoundedCornerShape(8.dp))
                                            .border(1.dp, HydraColors.Border, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        SocialAvatar(url = f.profileImageUrl, name = f.displayName, sizeDp = 24, online = f.isOnline)
                                        Text(f.displayName, color = HydraColors.Muted, fontSize = 11.sp, maxLines = 1)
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
private fun StatBadge(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(HydraColors.DarkBackground.copy(alpha = 0.78f))
            .border(1.dp, HydraColors.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, color = HydraColors.TealBright, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(label, color = HydraColors.Subtle, fontSize = 10.sp)
    }
}

@Composable
private fun SocialAvatar(
    url: String?,
    name: String,
    sizeDp: Int,
    online: Boolean,
) {
    Box(modifier = Modifier.size(sizeDp.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(HydraColors.SurfaceElevated)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (!url.isNullOrBlank()) {
                AsyncImage(
                    model = url,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    name.take(1).uppercase(),
                    color = HydraColors.TealBright,
                    fontSize = (sizeDp * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (online) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF22C55E))
                    .border(1.5.dp, HydraColors.DarkBackground, CircleShape),
            )
        }
    }
}

@Composable
private fun SocialPillButton(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(7.dp),
                cornerRadius = 7.dp,
                onClick = onClick,
            )
            .background(
                if (accent) HydraColors.TealSoft else HydraColors.SurfaceElevated,
                RoundedCornerShape(7.dp),
            )
            .border(
                1.dp,
                if (accent) HydraColors.Teal.copy(alpha = 0.65f) else HydraColors.BorderStrong,
                RoundedCornerShape(7.dp),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (accent) HydraColors.TealBright else HydraColors.Muted,
                modifier = Modifier.size(14.dp),
            )
            Text(
                label,
                color = if (accent) HydraColors.TealBright else HydraColors.Muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun SocialIconBtn(
    icon: ImageVector,
    label: String?,
    focusRequester: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(7.dp),
                cornerRadius = 7.dp,
                focusRequester = focusRequester,
                downFocus = downFocus,
                onClick = onClick,
            )
            .background(HydraColors.SurfaceElevated, RoundedCornerShape(7.dp))
            .border(1.dp, HydraColors.Border, RoundedCornerShape(7.dp))
            .padding(horizontal = if (label != null) 9.dp else 7.dp, vertical = 6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = HydraColors.Muted, modifier = Modifier.size(14.dp))
            if (label != null) {
                Text(label, color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}
