package com.hydralauncher.android.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.HydraLocale
import com.hydralauncher.android.ui.input.HydraAudioFeedback
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class HydraRepository private constructor() {
    companion object {
        val instance: HydraRepository by lazy { HydraRepository() }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var appContext: Context? = null
    private val initialized = AtomicBoolean(false)
    private val networkCallbackRegistered = AtomicBoolean(false)
    private val logSeq = AtomicLong(0L)

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _initError = MutableStateFlow<String?>(null)
    val initError: StateFlow<String?> = _initError.asStateFlow()

    private val _downloads = MutableStateFlow(DownloadsState())
    val downloads: StateFlow<DownloadsState> = _downloads.asStateFlow()

    private val _speedHistory = MutableStateFlow<List<Double>>(emptyList())
    val speedHistory: StateFlow<List<Double>> = _speedHistory.asStateFlow()

    private val _library = MutableStateFlow<List<LibraryGame>>(emptyList())
    val library: StateFlow<List<LibraryGame>> = _library.asStateFlow()

    private val _collections = MutableStateFlow<List<GameCollection>>(emptyList())
    val collections: StateFlow<List<GameCollection>> = _collections.asStateFlow()

    private val _sources = MutableStateFlow<List<DownloadSource>>(emptyList())
    val sources: StateFlow<List<DownloadSource>> = _sources.asStateFlow()

    private val _installingSource = MutableStateFlow<String?>(null)
    val installingSource: StateFlow<String?> = _installingSource.asStateFlow()

    private val _hydraLibrarySources = MutableStateFlow<List<HydraLibrarySource>>(emptyList())
    val hydraLibrarySources: StateFlow<List<HydraLibrarySource>> = _hydraLibrarySources.asStateFlow()

    private val sourceAddMutex = Mutex()

    private val _prefs = MutableStateFlow<JsonObject>(JsonObject(emptyMap()))
    val prefs: StateFlow<JsonObject> = _prefs.asStateFlow()

    private val _auth = MutableStateFlow(AuthState())
    val auth: StateFlow<AuthState> = _auth.asStateFlow()

    private val _notifications = MutableStateFlow(NotificationsState())
    val notifications: StateFlow<NotificationsState> = _notifications.asStateFlow()

    private val _social = MutableStateFlow(SocialSnapshot())
    val social: StateFlow<SocialSnapshot> = _social.asStateFlow()

    private val _chatConversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    val chatConversations: StateFlow<List<ChatConversation>> = _chatConversations.asStateFlow()

    private val _toast = MutableSharedFlow<String>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private val _catalogueFilters = MutableStateFlow(CatalogueFilterState())
    val catalogueFilters: StateFlow<CatalogueFilterState> = _catalogueFilters.asStateFlow()

    private val _archiveDeletionPrompt = MutableStateFlow<List<String>>(emptyList())
    val archiveDeletionPrompt: StateFlow<List<String>> = _archiveDeletionPrompt.asStateFlow()

    private data class PendingInstaller(
        val shop: String,
        val objectId: String,
        val title: String,
        val installerPath: String,
        val installerKind: String,
        val installRoot: String,
        val snapshotFolders: List<String>,
    )

    @Volatile
    private var pendingInstaller: PendingInstaller? = null

    private val _postInstallState = MutableStateFlow<PostInstallState?>(null)
    val postInstallState: StateFlow<PostInstallState?> = _postInstallState.asStateFlow()

    fun dismissPostInstallState() {
        _postInstallState.value = null
    }

    private fun snapshotDirFolders(root: String): List<String> = runCatching {
        java.io.File(root).listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()
    }.getOrDefault(emptyList())

    fun launchOneTapInstaller(
        context: Context,
        shop: String,
        objectId: String,
        title: String,
        installerPath: String,
        installerKind: String? = null,
        mode: String? = null,
    ): Boolean {
        val installRoot = _prefs.value["installPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: _prefs.value["downloadsPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: StorageHelper.defaultDownloadDir()
        val langCode = preferredLanguage()
        if (installerKind == null || mode == null) {
            scope.launch {
                val info = fetchInstallerInfo(shop, objectId).getOrNull()
                val resolvedKind = installerKind ?: info?.installerKind ?: "repack_inno"
                val resolvedMode = mode ?: info?.defaultMode ?: "guided"
                launchOneTapInstaller(context, shop, objectId, title, installerPath, resolvedKind, resolvedMode)
            }
            return true
        }
        val snapshot = snapshotDirFolders(installRoot)
        pendingInstaller = PendingInstaller(shop, objectId, title, installerPath, installerKind, installRoot, snapshot)
        scope.launch { markInstallerLaunched(shop, objectId, installerPath) }
        val ok = StorageHelper.launchInstallerInDroidDeck(
            context = context,
            setupExePath = installerPath,
            installRoot = installRoot,
            gameTitle = title,
            installerKind = installerKind,
            mode = mode,
            shop = shop,
            objectId = objectId,
            langCode = langCode,
        )
        if (ok) {
            val modeLabel = if (mode == "silent") tr("silent", "silencioso") else tr("guided", "guiado")
            showToast(
                tr(
                    "Launching setup ($modeLabel) in DroidDeck",
                    "Iniciando setup ($modeLabel) en DroidDeck",
                ),
            )
        } else {
            pendingInstaller = null
            showToast(HydraLocale.strings().toastDroidDeckNotInstalled)
        }
        return ok
    }

    fun onDroidDeckSessionEnded(
        shop: String?,
        objectId: String?,
        kind: String,
        exitCode: Int,
        elapsedMs: Long,
        programPath: String?,
        logPath: String?,
    ) {
        if (kind == "installer") {
            val pending = pendingInstaller
            val targetShop = pending?.shop ?: shop?.takeIf { it.isNotBlank() } ?: return
            val targetOid = pending?.objectId ?: objectId?.takeIf { it.isNotBlank() } ?: return
            val title = pending?.title ?: _library.value.firstOrNull { it.shop == targetShop && it.objectId == targetOid }?.title ?: targetOid
            val setupPath = pending?.installerPath ?: programPath
            val snapshot = pending?.snapshotFolders.orEmpty()
            pendingInstaller = null
            handleInstallerFinished(targetShop, targetOid, title, setupPath, snapshot, exitCode, logPath)
            return
        }
        val sessionGame = if (!shop.isNullOrBlank() && !objectId.isNullOrBlank()) shop to objectId else consumeActiveLaunchSession()
        if (sessionGame != null) {
            clearActiveLaunchSession()
            val (gShop, gOid) = sessionGame
            commitPlaytimeDelta(gShop, gOid, elapsedMs)
            val lib = _library.value.firstOrNull { it.shop == gShop && it.objectId == gOid }
            val gameFolder = lib?.executablePath?.let { java.io.File(it).parent } ?: lib?.installedPath
            if (!gameFolder.isNullOrBlank()) {
                scope.launch {
                    val staged = appContext?.let { ctx ->
                        DroidDeckBridge.stagePrefixSaves(ctx, gameFolder, gShop, gOid)?.second
                    }
                    scanLocalAchievements(gShop, gOid, gameFolder, staged?.absolutePath)
                }
            }
        }
    }

    private fun launchPrefs() = appContext?.getSharedPreferences("hydra_active_session", Context.MODE_PRIVATE)

    private fun saveActiveLaunchSession(shop: String, objectId: String, title: String) {
        launchPrefs()?.edit()
            ?.putString("shop", shop)
            ?.putString("objectId", objectId)
            ?.putString("title", title)
            ?.putLong("startedAtMs", System.currentTimeMillis())
            ?.apply()
    }

    private fun consumeActiveLaunchSession(): Pair<String, String>? {
        val p = launchPrefs() ?: return null
        val shop = p.getString("shop", null)?.takeIf { it.isNotBlank() } ?: return null
        val oid = p.getString("objectId", null)?.takeIf { it.isNotBlank() } ?: return null
        return shop to oid
    }

    private fun clearActiveLaunchSession() {
        launchPrefs()?.edit()?.clear()?.apply()
    }

    private fun commitPlaytimeDelta(shop: String, objectId: String, elapsedMs: Long) {
        val clamped = elapsedMs.takeIf { it in 15_000L..(16L * 3600_000L) } ?: return
        val title = _library.value.firstOrNull { it.shop == shop && it.objectId == objectId }?.title ?: objectId
        scope.launch {
            HydraNative.call("game_record_launch", buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("deltaMs", clamped)
            }).onSuccess {
                refreshLibrary()
                val mins = (clamped / 60_000L).coerceAtLeast(1L)
                val fmt = if (mins >= 60L) "${mins / 60L}h ${mins % 60L}m" else "${mins}m"
                showToast(tr("+$fmt played • $title", "+$fmt jugado • $title"))
            }
        }
    }

    suspend fun scanLocalAchievements(
        shop: String,
        objectId: String,
        gameFolder: String?,
        prefixPath: String?,
    ): Result<Int> =
        HydraNative.call(
            "game_scan_achievements",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                if (!gameFolder.isNullOrBlank()) put("gameFolder", gameFolder)
                if (!prefixPath.isNullOrBlank()) {
                    put("prefixPaths", kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive(prefixPath))))
                }
            },
        ).map { el ->
            (el as? JsonObject)?.get("unlockedCount")?.jsonPrimitive?.intOrNull ?: 0
        }

    suspend fun cloudSaveOverview(
        shop: String,
        objectId: String,
        stagedPrefix: String?,
    ): Result<JsonObject> =
        HydraNative.call(
            "cloud_save_overview",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                if (!stagedPrefix.isNullOrBlank()) put("stagedPrefix", stagedPrefix)
            },
        ).map { it.jsonObject }

    suspend fun cloudSaveSync(
        shop: String,
        objectId: String,
        stagedPrefix: String?,
    ): Result<JsonObject> =
        HydraNative.call(
            "cloud_save_sync",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                if (!stagedPrefix.isNullOrBlank()) put("stagedPrefix", stagedPrefix)
            },
        ).map { it.jsonObject }

    suspend fun syncAllInstalledToDroidDeck(context: Context): Int {
        var count = 0
        val games = _library.value.filter { !it.executablePath.isNullOrBlank() }
        for (g in games) {
            val ok = DroidDeckSyncHelper.syncGameFolder(
                context = context,
                shop = g.shop,
                objectId = g.objectId,
                title = g.title,
                executablePath = g.executablePath,
                coverUrl = g.coverImageUrl,
                headerUrl = g.iconUrl,
                refreshDroidDeck = false,
            )
            if (ok) count++
        }
        if (count > 0) DroidDeckBridge.refreshLibrary(context)
        return count
    }

    private fun readLogTailHint(logPath: String?): String? = runCatching {
        if (logPath.isNullOrBlank()) return null
        val f = java.io.File(logPath)
        if (!f.isFile || !f.canRead()) return null
        val lines = f.readLines().filter { it.isNotBlank() }
        lines.lastOrNull { l ->
            l.contains("error", ignoreCase = true) ||
                l.contains("fail", ignoreCase = true) ||
                l.contains("unarc", ignoreCase = true) ||
                l.contains("isdone", ignoreCase = true)
        }?.take(220) ?: lines.lastOrNull()?.take(220)
    }.getOrNull()

    private fun handleInstallerFinished(
        shop: String,
        objectId: String,
        title: String,
        installerPath: String?,
        snapshotFolders: List<String>,
        exitCode: Int?,
        logPath: String?,
    ) {
        scope.launch {
            val scanRes = scanInstalledExecutables(shop, objectId, snapshotFolders).getOrNull()
            val bound = scanRes?.autoBound
            val info = fetchInstallerInfo(shop, objectId).getOrNull()
            val resolvedExe = bound ?: info?.executablePath?.takeIf { java.io.File(it).isFile }
            if (!resolvedExe.isNullOrBlank() && (exitCode == null || exitCode == 0 || bound != null)) {
                val exeName = java.io.File(resolvedExe).name
                showToast(HydraLocale.strings().toastFoundAndBound(exeName))
                appContext?.let { ctx ->
                    if (DroidDeckSyncHelper.isAutoSyncEnabled(ctx)) {
                        val libGame = _library.value.firstOrNull { it.shop == shop && it.objectId == objectId }
                        DroidDeckSyncHelper.syncGameFolder(
                            context = ctx,
                            shop = shop,
                            objectId = objectId,
                            title = title,
                            executablePath = resolvedExe,
                            coverUrl = libGame?.coverImageUrl,
                            headerUrl = libGame?.iconUrl,
                        )
                    }
                }
                val dlDir = info?.downloadFolder
                val canClean = !dlDir.isNullOrBlank() &&
                    (info?.folderSizeBytes ?: 0L) > 0L &&
                    !java.io.File(resolvedExe).absolutePath.startsWith(java.io.File(dlDir).absolutePath.trimEnd('/') + "/")
                _postInstallState.value = PostInstallState.Success(
                    shop = shop,
                    objectId = objectId,
                    title = title,
                    boundExe = resolvedExe,
                    info = info,
                    canCleanup = canClean,
                )
            } else if (exitCode != null && exitCode != 0) {
                _postInstallState.value = PostInstallState.Failure(
                    shop = shop,
                    objectId = objectId,
                    title = title,
                    installerPath = installerPath ?: info?.installerPath,
                    exitCode = exitCode,
                    logHint = readLogTailHint(logPath),
                    info = info,
                )
            }
        }
    }

    fun onAppResumed() {
        val pending = pendingInstaller
        if (pending != null) {
            pendingInstaller = null
            handleInstallerFinished(
                shop = pending.shop,
                objectId = pending.objectId,
                title = pending.title,
                installerPath = pending.installerPath,
                snapshotFolders = pending.snapshotFolders,
                exitCode = null,
                logPath = null,
            )
            return
        }
        val p = launchPrefs() ?: return
        val startedAt = p.getLong("startedAtMs", 0L)
        if (startedAt <= 0L) return
        val shop = p.getString("shop", null)?.takeIf { it.isNotBlank() } ?: return
        val oid = p.getString("objectId", null)?.takeIf { it.isNotBlank() } ?: return
        val elapsed = System.currentTimeMillis() - startedAt
        clearActiveLaunchSession()
        commitPlaytimeDelta(shop, oid, elapsed)
    }

    fun dismissArchiveDeletionPrompt() {
        _archiveDeletionPrompt.value = emptyList()
    }

    fun updateCatalogueFilters(transform: (CatalogueFilterState) -> CatalogueFilterState) {
        _catalogueFilters.value = transform(_catalogueFilters.value)
    }

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    fun addLog(line: String) {
        val entry = LogEntry(id = logSeq.incrementAndGet(), message = line)
        _logs.update { (it + entry).takeLast(120) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    private fun preferredLanguage(): String {
        val pref = _prefs.value["language"]?.jsonPrimitive?.contentOrNull
        val code = HydraLocale.resolveLangCode(pref)
        HydraLocale.currentCode = code
        HydraLocale.current = if (code.startsWith("es", ignoreCase = true)) AppLang.ES else AppLang.EN
        return code
    }

    private fun tr(en: String, es: String): String =
        if (HydraLocale.current == AppLang.ES) es else en

    fun showNsfwContent(): Boolean =
        _prefs.value["showNsfwContent"]?.jsonPrimitive?.booleanOrNull == true

    suspend fun setShowNsfw(show: Boolean): Result<Unit> =
        updatePrefs(buildJsonObject { put("showNsfwContent", show) })

    suspend fun setSpeedLimit(bytesPerSec: Long?) {
        HydraNative.call(
            "download_set_speed_limit",
            buildJsonObject {
                if (bytesPerSec != null && bytesPerSec > 0L) {
                    put("bytesPerSecond", bytesPerSec)
                }
            },
        ).onFailure { showToast(tr("Speed limit failed: ${it.message}", "Error al ajustar límite: ${it.message}")) }
        updatePrefs(
            buildJsonObject {
                if (bytesPerSec != null && bytesPerSec > 0L) {
                    put("maxDownloadSpeedBytesPerSecond", bytesPerSec)
                } else {
                    put("maxDownloadSpeedBytesPerSecond", JsonNull)
                }
            },
        )
    }

    fun showToast(message: String, log: Boolean = true) {
        _toast.tryEmit(message)
        if (log) addLog(message)
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!initialized.compareAndSet(false, true)) return
        scope.launch {
            val defaultDir = StorageHelper.defaultDownloadDir()
            val filesDir = context.filesDir.absolutePath
            val cacheDir = context.cacheDir.absolutePath
            addLog("Init native core: downloads=$defaultDir")
            val res = runCatching {
                val raw = HydraNative.nativeInit(context.applicationContext, filesDir, cacheDir, defaultDir)
                val obj = HydraNative.json.parseToJsonElement(raw).jsonObject
                if (obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                    throw IllegalStateException(obj["error"]?.jsonPrimitive?.content ?: "init failed")
                }
                obj
            }
            res.onSuccess {
                _ready.value = true
                _initError.value = null
                addLog("Rust core ready")
                registerNetworkCallback()
                refreshPrefs()
                coroutineScope {
                    launch { refreshSources() }
                    launch { refreshLibrary() }
                    launch { refreshCollections() }
                    launch { refreshDownloads() }
                    launch { refreshAuth() }
                    launch { refreshNotifications() }
                }
                startEventPolling()
            }.onFailure { err ->
                initialized.set(false)
                _initError.value = err.message ?: err.toString()
                addLog("Rust core init FAILED: ${err.message}")
            }
        }
    }

    private fun registerNetworkCallback() {
        val ctx = appContext ?: return
        if (!networkCallbackRegistered.compareAndSet(false, true)) return
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onLost(network: Network) {
                        maybeAutoPauseForMetered()
                    }

                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        maybeAutoPauseForMetered()
                    }
                },
            )
        }.onFailure {
            networkCallbackRegistered.set(false)
        }
    }

    private fun maybeAutoPauseForMetered() {
        val wifiOnly = _prefs.value["wifiOnlyDownloads"]?.jsonPrimitive?.booleanOrNull ?: false
        if (!wifiOnly || isOnWifi()) return
        val active = _downloads.value.active ?: return
        scope.launch {
            showToast(tr("Wi-Fi lost — pausing ${active.title}", "Sin Wi-Fi — pausando ${active.title}"))
            pauseDownload(active.shop, active.objectId)
        }
    }

    private fun startEventPolling() {
        scope.launch {
            var tick = 0
            while (isActive) {
                try {
                    val dlSnap = _downloads.value
                    val isBusy = dlSnap.active != null ||
                        dlSnap.completed.any { it.extracting } ||
                        dlSnap.seeding.isNotEmpty() ||
                        _installingSource.value != null
                    delay(if (isBusy) 1000L else 2500L)
                    val raw = runCatching { HydraNative.nativePollEvents() }.getOrNull() ?: "[]"
                    val events = runCatching { HydraNative.json.parseToJsonElement(raw).jsonArray }.getOrNull()
                    var needDlRefresh = false
                    var needSourcesRefresh = false
                    events?.forEach { elem ->
                        val obj = elem as? JsonObject ?: return@forEach
                        when (obj.str("type")) {
                            "progress" -> {
                                val data = obj["data"] as? JsonObject
                                val lp = data?.let(::parseLiveProgress)
                                _downloads.update { it.copy(liveProgress = lp) }
                                if (lp != null && lp.downloadSpeed.isFinite()) {
                                    _speedHistory.update { (it + lp.downloadSpeed.coerceAtLeast(0.0)).takeLast(40) }
                                }
                                val active = _downloads.value.active
                                if (lp != null && active != null && (lp.gameId.isEmpty() || lp.gameId == active.key)) {
                                    val pct = (lp.progress * 100.0).toInt().coerceIn(0, 100)
                                    val s = HydraLocale.strings()
                                    val label = when {
                                        lp.isDownloadingMetadata -> s.metadataStatus
                                        lp.isCheckingFiles -> s.checkingFilesStatus
                                        lp.isReconnecting -> s.reconnectingStatus
                                        else -> "$pct% • ${formatSpeed(lp.downloadSpeed)} • ETA ${formatEta(lp.timeRemainingMs)}"
                                    }
                                    val title = lp.title.ifEmpty { active.title }
                                    val parts = lp.gameId.split(":", limit = 2)
                                    appContext?.let { ctx ->
                                        DownloadForegroundService.updateProgress(
                                            ctx,
                                            title,
                                            label,
                                            pct,
                                            parts.getOrElse(0) { active.shop },
                                            parts.getOrElse(1) { active.objectId },
                                        )
                                    }
                                } else {
                                    needDlRefresh = true
                                }
                            }
                            "seeding" -> {
                                val list = (obj["data"] as? JsonArray)
                                    ?.mapNotNull { (it as? JsonObject)?.let(::parseSeedingEntry) }
                                    ?: emptyList()
                                _downloads.update { it.copy(seeding = list) }
                            }
                            "updated" -> needDlRefresh = true
                            "completed" -> {
                                val title = obj.str("title").ifEmpty { "Game" }
                                val isEs = HydraLocale.current == AppLang.ES
                                showToast(if (isEs) "Completada: $title" else "Completed: $title")
                                val notifyEnabled = _prefs.value["downloadNotificationsEnabled"]?.jsonPrimitive?.booleanOrNull != false
                                if (notifyEnabled) {
                                    appContext?.let { ctx ->
                                        val cShop = obj.str("shop").ifEmpty { "steam" }
                                        val cOid = obj.str("objectId")
                                        val match = if (cOid.isNotEmpty()) {
                                            _downloads.value.completed.firstOrNull { it.shop == cShop && it.objectId == cOid }
                                                ?: _downloads.value.active?.takeIf { it.shop == cShop && it.objectId == cOid }
                                        } else {
                                            _downloads.value.completed.firstOrNull { it.title == title }
                                        }
                                        DownloadForegroundService.notifyComplete(
                                            context = ctx,
                                            title = title,
                                            shop = match?.shop ?: cShop,
                                            objectId = match?.objectId ?: cOid,
                                            installerPath = match?.installerPath,
                                            executablePath = match?.executablePath,
                                        )
                                    }
                                }
                                needDlRefresh = true
                                refreshLibrary()
                                refreshNotifications()
                            }
                            "extractionProgress" -> {
                                needDlRefresh = true
                                val gameId = obj.str("gameId")
                                val prog = obj["progress"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                                val pct = (prog * 100.0).toInt().coerceIn(0, 100)
                                val parts = gameId.split(":", limit = 2)
                                val matchTitle = _downloads.value.completed.firstOrNull { it.key == gameId }?.title
                                    ?: _downloads.value.active?.takeIf { it.key == gameId }?.title
                                    ?: gameId.ifEmpty { "Hydra" }
                                val s = HydraLocale.strings()
                                appContext?.let { ctx ->
                                    DownloadForegroundService.updateProgress(
                                        ctx,
                                        matchTitle,
                                        "${s.extractingStatus} $pct%",
                                        pct,
                                        parts.getOrElse(0) { "steam" },
                                        parts.getOrElse(1) { "" },
                                    )
                                }
                            }
                            "extractionComplete" -> {
                                val isEs = HydraLocale.current == AppLang.ES
                                showToast(if (isEs) "Extracción completada" else "Extraction finished")
                                needDlRefresh = true
                                refreshLibrary()
                                refreshNotifications()
                            }
                            "extractionFailed" -> {
                                val isEs = HydraLocale.current == AppLang.ES
                                showToast(if (isEs) "Error al extraer: ${obj.str("reason")}" else "Extraction failed: ${obj.str("reason")}")
                                needDlRefresh = true
                            }
                            "failed" -> {
                                val isEs = HydraLocale.current == AppLang.ES
                                showToast(if (isEs) "Error en descarga: ${obj.str("error")}" else "Download failed: ${obj.str("error")}")
                                needDlRefresh = true
                            }
                            "halted" -> {
                                val isEs = HydraLocale.current == AppLang.ES
                                showToast(if (isEs) "Almacenamiento lleno — en pausa: ${obj.str("title")}" else "Storage full — paused ${obj.str("title")}")
                                needDlRefresh = true
                            }
                            "archiveDeletionPrompt" -> {
                                val paths = (obj["paths"] as? JsonArray)
                                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                                    ?.filter { it.isNotBlank() }
                                    ?: emptyList()
                                if (paths.isNotEmpty()) {
                                    _archiveDeletionPrompt.value = paths
                                }
                            }
                            "sourceSynced", "sourcesUpdated" -> {
                                needSourcesRefresh = true
                                refreshLibrary()
                            }
                        }
                    }
                    val periodicRefresh = if (isBusy) tick % 4 == 0 else tick % 12 == 0
                    if (needDlRefresh || periodicRefresh) {
                        refreshDownloads()
                    }
                    if (needSourcesRefresh) {
                        refreshSources()
                    }
                    tick++
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    addLog("Event poll error: ${t.message}")
                    delay(1000)
                }
            }
        }
    }

    suspend fun fetchFeatured(language: String? = null): Result<List<GameSummary>> =
        HydraNative.call("home_featured", buildJsonObject { put("language", language ?: preferredLanguage()) })
            .map { el -> (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseGameSummary) } ?: emptyList() }

    suspend fun fetchHomeSection(category: String, take: Int = 12): Result<List<GameSummary>> =
        HydraNative.call(
            "home_section",
            buildJsonObject {
                put("category", category)
                put("take", take)
            },
        ).map { el -> (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseGameSummary) } ?: emptyList() }

    suspend fun searchCatalogue(
        title: String = "",
        sortBy: String = "popularity",
        sortOrder: String = "desc",
        genres: List<String> = emptyList(),
        tags: List<Int> = emptyList(),
        sourceIds: List<String> = emptyList(),
        developers: List<String> = emptyList(),
        publishers: List<String> = emptyList(),
        protondbSupportBadges: List<String> = emptyList(),
        deckCompatibility: List<String> = emptyList(),
        yearMin: Int? = null,
        yearMax: Int? = null,
        showNsfw: Boolean? = null,
        take: Int = 24,
        skip: Int = 0,
    ): Result<CatalogueSearchPage> = HydraNative.call(
        "catalogue_search",
        buildJsonObject {
            put("title", title)
            put("sortBy", sortBy)
            put("sortOrder", sortOrder)
            put("genres", buildJsonArray { genres.forEach { add(JsonPrimitive(it)) } })
            put("tags", buildJsonArray { tags.forEach { add(JsonPrimitive(it)) } })
            put("downloadSourceIds", buildJsonArray { sourceIds.forEach { add(JsonPrimitive(it)) } })
            put("developers", buildJsonArray { developers.forEach { add(JsonPrimitive(it)) } })
            put("publishers", buildJsonArray { publishers.forEach { add(JsonPrimitive(it)) } })
            put("protondbSupportBadges", buildJsonArray { protondbSupportBadges.forEach { add(JsonPrimitive(it)) } })
            put("deckCompatibility", buildJsonArray { deckCompatibility.forEach { add(JsonPrimitive(it)) } })
            if (yearMin != null || yearMax != null) {
                put(
                    "releaseYear",
                    buildJsonObject {
                        if (yearMin != null) put("gte", yearMin)
                        if (yearMax != null) put("lte", yearMax)
                    },
                )
            }
            put("showNsfw", showNsfw ?: showNsfwContent())
            put("take", take)
            put("skip", skip)
        },
    ).map { el ->
        val obj = el.jsonObject
        val list = (obj["edges"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseGameSummary) } ?: emptyList()
        val count = obj["count"]?.jsonPrimitive?.longOrNull ?: list.size.toLong()
        val nextSkip = obj["nextSkip"]?.jsonPrimitive?.intOrNull ?: (skip + list.size)
        val hasMore = obj["hasMore"]?.jsonPrimitive?.booleanOrNull ?: (list.size >= take && (count == 0L || nextSkip < count))
        CatalogueSearchPage(list, count, nextSkip, hasMore)
    }

    suspend fun fetchCatalogueNames(list: String): Result<List<String>> =
        HydraNative.call("catalogue_names", buildJsonObject { put("list", list) })
            .map { el -> (el as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList() }

    suspend fun fetchSearchSuggestions(query: String, limit: Int = 6): Result<List<SearchSuggestion>> =
        HydraNative.call(
            "catalogue_suggestions",
            buildJsonObject {
                put("query", query)
                put("limit", limit)
                put("showNsfw", showNsfwContent())
            },
        ).map { el ->
            (el as? JsonArray)?.mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                val title = o.str("title")
                val objectId = o.str("objectId")
                if (title.isEmpty() || objectId.isEmpty()) return@mapNotNull null
                SearchSuggestion(
                    shop = o.str("shop").ifEmpty { "steam" },
                    objectId = objectId,
                    title = title,
                    iconUrl = o.optStr("iconUrl"),
                )
            } ?: emptyList()
        }

    suspend fun getSearchHistory(): List<String> =
        HydraNative.call("search_history_get").getOrNull()?.let { el ->
            (el as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
        } ?: emptyList()

    suspend fun addSearchHistory(query: String): List<String> =
        HydraNative.call("search_history_add", buildJsonObject { put("query", query) }).getOrNull()?.let { el ->
            (el as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }
        } ?: emptyList()

    suspend fun clearSearchHistory(): List<String> {
        HydraNative.call("search_history_clear")
        return emptyList()
    }

    suspend fun fetchRandomGame(): Result<GameSummary> =
        HydraNative.call("random_game", buildJsonObject { put("showNsfw", showNsfwContent()) })
            .map { el -> parseGameSummary(el.jsonObject) }

    suspend fun fetchGameExtras(shop: String, objectId: String): Result<GameExtras> =
        HydraNative.call(
            "game_extras",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("showNsfw", showNsfwContent())
            },
        ).map { el ->
            val obj = el.jsonObject
            val pObj = obj["protondb"] as? JsonObject
            val protonDb = pObj?.let {
                ProtonDbInfo(
                    tier = it.optStr("tier"),
                    deckCompatibility = it.optStr("deckCompatibility"),
                    score = it["score"]?.jsonPrimitive?.doubleOrNull,
                )
            }
            val hltb = (obj["hltb"] as? JsonArray)?.mapNotNull { item ->
                val ho = item as? JsonObject ?: return@mapNotNull null
                val title = ho.str("title")
                val duration = ho.str("duration")
                if (title.isEmpty() || duration.isEmpty()) null else HltbEntry(
                    title = title,
                    duration = duration,
                    accuracy = ho.str("accuracy").takeUnless { it == "00" }.orEmpty(),
                )
            } ?: emptyList()
            val similar = (obj["similar"] as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let(::parseGameSummary) }
                ?: emptyList()
            GameExtras(protonDb = protonDb, hltb = hltb, similar = similar)
        }

    suspend fun fetchGameReviews(shop: String, objectId: String, sortBy: String = "newest", skip: Int = 0): Result<ReviewsPage> =
        HydraNative.call(
            "game_reviews",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("sortBy", sortBy)
                put("skip", skip)
            },
        ).map { el ->
            val obj = el.jsonObject
            val list = (obj["reviews"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseGameReview) } ?: emptyList()
            val total = obj["totalCount"]?.jsonPrimitive?.longOrNull ?: list.size.toLong()
            val hasReviewed = obj["hasReviewed"]?.jsonPrimitive?.booleanOrNull == true
            ReviewsPage(list, total, hasReviewed)
        }

    suspend fun voteGameReview(shop: String, objectId: String, reviewId: String, up: Boolean): Result<Unit> =
        HydraNative.call(
            "game_review_vote",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("reviewId", reviewId)
                put("up", up)
            },
        ).map { Unit }

    suspend fun submitGameReview(shop: String, objectId: String, text: String, score: Int): Result<Unit> =
        HydraNative.call(
            "game_review_submit",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("text", text)
                put("score", score)
            },
        ).map { Unit }

    suspend fun deleteGameReview(shop: String, objectId: String, reviewId: String): Result<Unit> =
        HydraNative.call(
            "game_review_delete",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("reviewId", reviewId)
            },
        ).map { Unit }

    suspend fun fetchReviewReplies(shop: String, objectId: String, reviewId: String, skip: Int = 0): Result<List<ReviewReply>> =
        HydraNative.call(
            "game_review_replies",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("reviewId", reviewId)
                put("skip", skip)
            },
        ).map { el ->
            val obj = el.jsonObject
            (obj["answers"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseReviewReply) } ?: emptyList()
        }

    suspend fun fetchFilters(language: String? = null, showNsfw: Boolean? = null): Result<RawFilters> =
        HydraNative.call(
            "catalogue_filters",
            buildJsonObject {
                put("language", language ?: preferredLanguage())
                put("showNsfw", showNsfw ?: showNsfwContent())
            },
        ).map { el ->
            val obj = el.jsonObject
            val genres = (obj["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            val tags = when (val rawTags = obj["tags"]) {
                is JsonArray -> rawTags.mapNotNull { item ->
                    val t = item as? JsonObject ?: return@mapNotNull null
                    val id = t["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                    val name = t.str("name").ifEmpty { return@mapNotNull null }
                    Pair(id, name)
                }
                is JsonObject -> rawTags.entries.mapNotNull { (name, v) ->
                    val id = (v as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
                    if (name.isBlank()) null else Pair(id, name)
                }.sortedBy { it.second }
                else -> emptyList()
            }
            val sources = (obj["sources"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseSource) } ?: emptyList()
            RawFilters(genres, tags, sources)
        }

    suspend fun fetchGameDetails(shop: String, objectId: String, language: String? = null): Result<GameDetails> =
        HydraNative.call(
            "game_details",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("language", language ?: preferredLanguage())
            },
        ).map { el -> parseGameDetails(el.jsonObject) }

    suspend fun fetchGameRepacks(shop: String, objectId: String): Result<List<RepackOption>> =
        HydraNative.call(
            "game_repacks",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
            },
        ).map { el ->
            (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseRepack) } ?: emptyList()
        }

    suspend fun inspectDownloadFiles(magnetUri: String, downloaderId: Int): Result<TorrentFilesResponse> =
        HydraNative.call(
            "download_debrid_files",
            buildJsonObject {
                put("uri", magnetUri)
                put("downloader", downloaderId)
            },
        ).map { el ->
            val obj = el.jsonObject
            TorrentFilesResponse(
                name = obj.str("name"),
                totalSize = obj["totalSize"]?.jsonPrimitive?.longOrNull ?: 0L,
                archiveOnly = obj["archiveOnly"]?.jsonPrimitive?.booleanOrNull ?: false,
                files = (obj["files"] as? JsonArray)?.mapNotNull { f ->
                    val fo = f as? JsonObject ?: return@mapNotNull null
                    TorrentFileEntry(
                        index = fo["index"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null,
                        path = fo.str("path"),
                        size = fo["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                    )
                } ?: emptyList(),
            )
        }

    suspend fun checkHosterAvailability(urls: List<String>): Result<Map<String, Boolean>> =
        HydraNative.call(
            "download_check_hosters",
            buildJsonObject {
                put("urls", buildJsonArray { urls.take(50).forEach { add(JsonPrimitive(it)) } })
            },
        ).map { el ->
            val out = mutableMapOf<String, Boolean>()
            when (el) {
                is JsonArray -> el.forEach { item ->
                    val o = item as? JsonObject ?: return@forEach
                    val u = o.str("url").ifEmpty { o.str("uri") }
                    val ok = o["available"]?.jsonPrimitive?.booleanOrNull
                        ?: o["online"]?.jsonPrimitive?.booleanOrNull
                        ?: (o.str("status").lowercase() == "online")
                    if (u.isNotEmpty()) out[u] = ok
                }
                is JsonObject -> el.entries.forEach { (k, v) ->
                    if (v is JsonPrimitive && v.booleanOrNull != null) {
                        out[k] = v.booleanOrNull == true
                    } else if (v is JsonArray) {
                        v.forEach { item ->
                            val o = item as? JsonObject ?: return@forEach
                            val u = o.str("url").ifEmpty { o.str("uri") }
                            val ok = o["available"]?.jsonPrimitive?.booleanOrNull
                                ?: o["online"]?.jsonPrimitive?.booleanOrNull
                                ?: false
                            if (u.isNotEmpty()) out[u] = ok
                        }
                    }
                }
                else -> {}
            }
            out
        }

    suspend fun moveQueueItem(shop: String, objectId: String, up: Boolean) {
        HydraNative.call(
            "download_move_queue",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("direction", if (up) "up" else "down")
            },
        ).onFailure {
            showToast(tr("Queue move failed: ${it.message}", "Error al mover cola: ${it.message}"))
        }
        refreshDownloads()
    }

    suspend fun setPreferredDownloader(downloaderId: Int?) {
        updatePrefs(
            buildJsonObject {
                if (downloaderId != null) {
                    put("preferredDownloader", downloaderId)
                } else {
                    put("preferredDownloader", JsonNull)
                }
            },
        )
    }

    suspend fun setDisabledSources(sourceIds: List<String>) {
        updatePrefs(
            buildJsonObject {
                put("disabledDownloadSources", buildJsonArray { sourceIds.distinct().forEach { add(JsonPrimitive(it)) } })
            },
        )
    }

    suspend fun setPinnedSources(sourceIds: List<String>) {
        updatePrefs(
            buildJsonObject {
                put("pinnedDownloadSources", buildJsonArray { sourceIds.distinct().forEach { add(JsonPrimitive(it)) } })
            },
        )
    }

    suspend fun setGameExecutable(shop: String, objectId: String, executablePath: String?, title: String? = null): Result<Unit> =
        HydraNative.call(
            "game_set_executable",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("executablePath", executablePath.orEmpty())
                if (!title.isNullOrBlank()) put("title", title)
            },
        ).map {
            refreshLibrary()
            refreshDownloads()
            showToast(
                if (executablePath.isNullOrBlank()) tr("Cleared bound executable", "Ejecutable desvinculado")
                else tr("Executable saved for DroidDeck", "Ejecutable guardado para DroidDeck"),
            )
            if (!executablePath.isNullOrBlank()) {
                appContext?.let { ctx ->
                    if (DroidDeckSyncHelper.isAutoSyncEnabled(ctx)) {
                        val libGame = _library.value.firstOrNull { it.shop == shop && it.objectId == objectId }
                        scope.launch {
                            DroidDeckSyncHelper.syncGameFolder(
                                context = ctx,
                                shop = shop,
                                objectId = objectId,
                                title = libGame?.title ?: objectId,
                                executablePath = executablePath,
                                coverUrl = libGame?.coverImageUrl,
                                headerUrl = libGame?.iconUrl,
                            )
                        }
                    }
                }
            }
        }.onFailure {
            showToast(tr("Failed to save executable: ${it.message}", "Error al guardar ejecutable: ${it.message}"))
        }

    suspend fun fetchInstallerInfo(shop: String, objectId: String): Result<InstallerInfo> =
        HydraNative.call(
            "game_installer_info",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
            },
        ).map { el ->
            val o = el.jsonObject
            val exes = (o["playableExes"] as? JsonArray)?.mapNotNull { item ->
                val e = item as? JsonObject ?: return@mapNotNull null
                ExecutableCandidate(
                    name = e.str("name"),
                    relativePath = e.str("relativePath"),
                    absolutePath = e.str("absolutePath"),
                    sizeBytes = e["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                    recommended = e["recommended"]?.jsonPrimitive?.booleanOrNull == true,
                )
            } ?: emptyList()
            val missingParts = (o["missingParts"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull
            } ?: emptyList()
            InstallerInfo(
                shop = o.str("shop").ifEmpty { shop },
                objectId = o.str("objectId").ifEmpty { objectId },
                finishedStep = o.str("finishedStep").ifEmpty { "select_executable" },
                downloadFolder = o.optStr("downloadFolder"),
                installerPath = o.optStr("installerPath"),
                installerType = o.str("installerType").ifEmpty { "Windows Installer" },
                installerKind = o.str("installerKind").ifEmpty { "unknown" },
                defaultMode = o.str("defaultMode").ifEmpty { "guided" },
                hasMd5 = o["hasMd5"]?.jsonPrimitive?.booleanOrNull == true,
                missingParts = missingParts,
                executablePath = o.optStr("executablePath"),
                binCount = o["binCount"]?.jsonPrimitive?.intOrNull ?: 0,
                folderSizeBytes = o["folderSizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                freeBytes = o["freeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                installerLaunched = o["installerLaunched"]?.jsonPrimitive?.booleanOrNull == true,
                playableExes = exes,
            )
        }

    suspend fun verifyRepack(shop: String, objectId: String, verifyMd5: Boolean = true): Result<RepackVerifyResult> =
        HydraNative.call(
            "game_verify_repack",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("verifyMd5", verifyMd5)
            },
        ).map { el ->
            val o = el.jsonObject
            fun strList(key: String) = (o[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
            RepackVerifyResult(
                md5Available = o["md5Available"]?.jsonPrimitive?.booleanOrNull == true,
                missingParts = strList("missingParts"),
                totalFiles = o["totalFiles"]?.jsonPrimitive?.intOrNull ?: 0,
                checkedFiles = o["checkedFiles"]?.jsonPrimitive?.intOrNull ?: 0,
                mismatchedFiles = strList("mismatchedFiles"),
                skippedOptional = strList("skippedOptional"),
                passed = o["passed"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }

    suspend fun markInstallerLaunched(shop: String, objectId: String, installerPath: String?) {
        HydraNative.call(
            "game_mark_installer_launched",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                if (!installerPath.isNullOrEmpty()) put("installerPath", installerPath)
            },
        )
        refreshDownloads()
    }

    suspend fun scanInstalledExecutables(
        shop: String,
        objectId: String,
        snapshotFolders: List<String> = emptyList(),
    ): Result<ScanInstalledResult> =
        HydraNative.call(
            "game_scan_installed",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                if (snapshotFolders.isNotEmpty()) {
                    put("snapshotFolders", kotlinx.serialization.json.JsonArray(snapshotFolders.map { JsonPrimitive(it) }))
                }
            },
        ).map { el ->
            val o = el.jsonObject
            val list = (o["candidates"] as? JsonArray)?.mapNotNull { item ->
                val e = item as? JsonObject ?: return@mapNotNull null
                ExecutableCandidate(
                    name = e.str("name"),
                    relativePath = e.str("relativePath"),
                    absolutePath = e.str("absolutePath"),
                    sizeBytes = e["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                    recommended = e["recommended"]?.jsonPrimitive?.booleanOrNull == true,
                )
            } ?: emptyList()
            val autoBound = o.optStr("autoBound")
            if (autoBound != null) {
                refreshLibrary()
                refreshDownloads()
            }
            ScanInstalledResult(list, autoBound)
        }

    suspend fun deleteInstallerFiles(shop: String, objectId: String): Result<Long> =
        HydraNative.call(
            "game_delete_installer_files",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
            },
        ).map { el ->
            val freed = (el as? JsonObject)?.get("freedBytes")?.jsonPrimitive?.longOrNull ?: 0L
            refreshDownloads()
            refreshLibrary()
            showToast(tr("Freed ${formatBytes(freed)} of repack files", "Liberados ${formatBytes(freed)} del repack"))
            freed
        }.onFailure {
            showToast(tr("Cleanup failed: ${it.message}", "Error al limpiar: ${it.message}"))
        }

    suspend fun startDownload(
        shop: String,
        objectId: String,
        title: String,
        uri: String,
        downloaderId: Int,
        downloadPath: String? = null,
        fileSize: String? = null,
        coverImageUrl: String? = null,
        iconUrl: String? = null,
        heroUrl: String? = null,
        fileIndices: List<Long>? = null,
        selectedFilesSize: Long? = null,
        parts: List<String>? = null,
        autoExtract: Boolean? = null,
        deleteArchive: Boolean? = null,
        queueOnly: Boolean = false,
        downloadSourceName: String? = null,
    ): Result<Unit> {
        val wifiOnly = _prefs.value["wifiOnlyDownloads"]?.jsonPrimitive?.booleanOrNull ?: false
        if (wifiOnly && !isOnWifi()) {
            val err = tr(
                "Wi-Fi only mode enabled — connect to unmetered Wi-Fi or toggle in Settings.",
                "Solo Wi-Fi activo — conéctate a Wi-Fi o desactívalo en Ajustes.",
            )
            showToast(err)
            return Result.failure(IllegalStateException(err))
        }
        return HydraNative.call(
            "download_start",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("title", title)
                put("uri", uri)
                put("downloader", downloaderId)
                if (!downloadPath.isNullOrEmpty()) put("downloadPath", downloadPath)
                if (!fileSize.isNullOrEmpty()) put("fileSize", fileSize)
                if (!coverImageUrl.isNullOrEmpty()) put("coverImageUrl", coverImageUrl)
                if (!iconUrl.isNullOrEmpty()) put("iconUrl", iconUrl)
                if (!heroUrl.isNullOrEmpty()) put("libraryHeroImageUrl", heroUrl)
                if (!downloadSourceName.isNullOrEmpty()) put("downloadSourceName", downloadSourceName)
                if (!parts.isNullOrEmpty()) {
                    put("parts", buildJsonArray { parts.forEach { add(JsonPrimitive(it)) } })
                }
                if (autoExtract != null) put("automaticallyExtract", autoExtract)
                if (deleteArchive != null) put("automaticallyDeleteArchiveFiles", deleteArchive)
                if (!fileIndices.isNullOrEmpty()) {
                    put("fileIndices", buildJsonArray { fileIndices.forEach { add(JsonPrimitive(it)) } })
                }
                if (selectedFilesSize != null) put("selectedFilesSize", selectedFilesSize)
                if (queueOnly) put("queueOnly", true)
            },
        ).map {
            if (queueOnly) {
                showToast(tr("Added $title to queue", "Añadido a la cola: $title"))
            } else {
                showToast(tr("Started downloading $title", "Descargando $title"))
                appContext?.let { ctx ->
                    DownloadForegroundService.start(ctx, title, tr("Starting download...", "Iniciando descarga..."), 0, shop, objectId)
                }
            }
            refreshDownloads()
            refreshLibrary()
        }.onFailure {
            showToast(tr("Start failed: ${it.message}", "Error al iniciar: ${it.message}"))
        }
    }

    fun pauseDownloadAsync(shop: String, objectId: String) {
        scope.launch { pauseDownload(shop, objectId) }
    }

    fun cancelDownloadAsync(shop: String, objectId: String) {
        scope.launch { cancelDownload(shop, objectId) }
    }

    suspend fun pauseDownload(shop: String, objectId: String) {
        HydraNative.call("download_pause", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        }).onFailure {
            showToast(tr("Pause failed: ${it.message}", "Error al pausar: ${it.message}"))
        }
        refreshDownloads()
    }

    suspend fun resumeDownload(shop: String, objectId: String) {
        val wifiOnly = _prefs.value["wifiOnlyDownloads"]?.jsonPrimitive?.booleanOrNull ?: false
        if (wifiOnly && !isOnWifi()) {
            showToast(tr("Wi-Fi only mode enabled — connect to unmetered Wi-Fi to resume.", "Solo Wi-Fi activo — conéctate a Wi-Fi para reanudar."))
            return
        }
        HydraNative.call("download_resume", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        }).onSuccess {
            val title = _downloads.value.paused.firstOrNull { it.shop == shop && it.objectId == objectId }?.title
                ?: _downloads.value.queue.firstOrNull { it.shop == shop && it.objectId == objectId }?.title
                ?: "Hydra"
            appContext?.let { ctx ->
                DownloadForegroundService.start(ctx, title, tr("Resuming download...", "Reanudando descarga..."), 0, shop, objectId)
            }
        }.onFailure {
            showToast(tr("Resume failed: ${it.message}", "Error al reanudar: ${it.message}"))
        }
        refreshDownloads()
    }

    suspend fun cancelDownload(shop: String, objectId: String) {
        HydraNative.call("download_cancel", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        }).onFailure {
            showToast(tr("Cancel failed: ${it.message}", "Error al cancelar: ${it.message}"))
        }
        refreshDownloads()
    }

    suspend fun removeDownload(shop: String, objectId: String) {
        HydraNative.call("download_remove", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        }).onFailure {
            showToast(tr("Remove failed: ${it.message}", "Error al quitar: ${it.message}"))
        }
        refreshDownloads()
    }

    suspend fun pauseSeed(shop: String, objectId: String) {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("download_pause_seed", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        }).onSuccess {
            showToast(if (isEs) "Compartir en pausa" else "Seeding paused")
        }.onFailure {
            showToast("${it.message}")
        }
        refreshDownloads()
    }

    suspend fun resumeSeed(shop: String, objectId: String) {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("download_resume_seed", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        }).onSuccess {
            showToast(if (isEs) "Compartiendo torrent" else "Seeding resumed")
        }.onFailure {
            showToast("${it.message}")
        }
        refreshDownloads()
    }

    suspend fun setUploadSpeedLimit(bytesPerSecond: Long?) {
        HydraNative.call("download_set_upload_limit", buildJsonObject {
            if (bytesPerSecond != null && bytesPerSecond > 0L) put("bytesPerSecond", bytesPerSecond)
            else put("bytesPerSecond", kotlinx.serialization.json.JsonNull)
        })
        refreshPrefs()
    }

    suspend fun pauseAllDownloads() {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("download_pause_all").onSuccess {
            showToast(if (isEs) "Descargas pausadas" else "Downloads paused")
        }
        refreshDownloads()
    }

    suspend fun resumeAllDownloads() {
        val isEs = HydraLocale.current == AppLang.ES
        val wifiOnly = _prefs.value["wifiOnlyDownloads"]?.jsonPrimitive?.booleanOrNull ?: false
        if (wifiOnly && !isOnWifi()) {
            showToast(if (isEs) "Solo Wi-Fi activo — conéctate a una red Wi-Fi" else "Wi-Fi only enabled — connect to Wi-Fi")
            return
        }
        HydraNative.call("download_resume_all").onSuccess {
            showToast(if (isEs) "Descargas reanudadas" else "Downloads resumed")
        }
        refreshDownloads()
    }

    suspend fun clearCompletedDownloads() {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("download_clear_completed").onSuccess {
            showToast(if (isEs) "Lista de completadas limpiada (archivos conservados)" else "Cleared completed list (files kept)")
        }
        refreshDownloads()
    }

    suspend fun deleteArchivePaths(paths: List<String>) {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("download_delete_archives", buildJsonObject {
            put("paths", buildJsonArray { paths.forEach { add(JsonPrimitive(it)) } })
        }).onSuccess { el ->
            val n = (el as? JsonObject)?.get("deleted")?.jsonPrimitive?.longOrNull ?: 0L
            showToast(if (isEs) "$n archivo(s) comprimido(s) borrado(s)" else "Deleted $n archive file(s)")
        }
        _archiveDeletionPrompt.value = emptyList()
    }

    suspend fun clearNewDownloadOptions(shop: String, objectId: String) {
        HydraNative.call("game_clear_new_options", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        })
        refreshLibrary()
    }

    suspend fun refreshTrackers(url: String): Result<Int> =
        HydraNative.call("trackers_refresh", buildJsonObject { put("url", url) })
            .map { el -> (el as? JsonObject)?.get("count")?.jsonPrimitive?.intOrNull ?: 0 }

    suspend fun rememberSavedDownloadPath(path: String) {
        val clean = path.trim()
        if (clean.isEmpty()) return
        val existing = (_prefs.value["savedDownloadPaths"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        val updated = (listOf(clean) + existing.filterNot { it == clean }).take(4)
        updatePrefs(buildJsonObject {
            put("savedDownloadPaths", buildJsonArray { updated.forEach { add(JsonPrimitive(it)) } })
        })
    }

    fun savedDownloadPaths(roots: List<StorageRoot>): List<String> {
        val dl = _prefs.value["downloadsPath"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: StorageHelper.defaultDownloadDir()
        val saved = (_prefs.value["savedDownloadPaths"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        return (listOf(dl) + saved + roots.map { it.path }).distinct().take(4)
    }

    suspend fun extractDownload(shop: String, objectId: String) {
        HydraNative.call("download_extract", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
        }).onSuccess { el ->
            val started = (el as? JsonObject)?.get("started")?.jsonPrimitive?.booleanOrNull == true
            if (started) {
                showToast(tr("Extraction started", "Extracción iniciada"))
                val title = _downloads.value.completed.firstOrNull { it.shop == shop && it.objectId == objectId }?.title
                    ?: "Hydra"
                appContext?.let { ctx ->
                    DownloadForegroundService.start(ctx, title, HydraLocale.strings().extractingStatus, 0, shop, objectId)
                }
            } else {
                showToast(tr("No supported archive found to extract", "No se encontró ningún archivo compatible para extraer"))
            }
        }.onFailure {
            showToast(tr("Extraction failed: ${it.message}", "Error al extraer: ${it.message}"))
        }
        refreshDownloads()
    }

    suspend fun refreshDownloads() {
        HydraNative.call("downloads_state").onSuccess { el ->
            val obj = el as? JsonObject ?: return@onSuccess
            val active = (obj["active"] as? JsonObject)?.let(::parseDownloadRecord)
            val queue = (obj["queue"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseDownloadRecord) } ?: emptyList()
            val paused = (obj["paused"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseDownloadRecord) } ?: emptyList()
            val completed = (obj["completed"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseDownloadRecord) } ?: emptyList()
            val seeding = (obj["seeding"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseSeedingEntry) } ?: emptyList()
            val live = (obj["liveProgress"] as? JsonObject)?.let(::parseLiveProgress)
            val dlPath = obj.str("downloadsPath").ifEmpty { StorageHelper.defaultDownloadDir() }
            val disk = (obj["diskSpace"] as? JsonObject)?.let { d ->
                DiskSpaceInfo(
                    totalBytes = d["totalBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                    freeBytes = d["freeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                )
            }
            _downloads.update {
                DownloadsState(active, queue, paused, completed, seeding, live, dlPath, disk)
            }
            if (active == null && _speedHistory.value.isNotEmpty()) {
                _speedHistory.value = emptyList()
            }
            val hasExtracting = (active?.extracting == true) || completed.any { it.extracting }
            if (active == null && !hasExtracting) {
                appContext?.let { DownloadForegroundService.stop(it) }
            }
        }
    }

    suspend fun refreshLibrary() {
        HydraNative.call("library_list").onSuccess { el ->
            _library.value = (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseLibraryGame) } ?: emptyList()
        }
    }

    suspend fun addToLibrary(game: GameDetails): Result<Unit> =
        HydraNative.call(
            "library_add",
            buildJsonObject {
                put("shop", game.shop)
                put("objectId", game.objectId)
                put("title", game.title)
                game.iconUrl?.let { put("iconUrl", it) }
                (game.libraryImageUrl ?: game.coverImageUrl)?.let { put("coverImageUrl", it) }
                game.libraryHeroImageUrl?.let { put("libraryHeroImageUrl", it) }
            },
        ).map {
            refreshLibrary()
            showToast(tr("Added ${game.title} to Library", "Añadido a la biblioteca: ${game.title}"))
        }.onFailure {
            showToast(tr("Add failed: ${it.message}", "Error al añadir: ${it.message}"))
        }

    suspend fun removeFromLibrary(shop: String, objectId: String, deleteFiles: Boolean) {
        HydraNative.call(
            "library_remove",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("deleteFiles", deleteFiles)
            },
        ).onSuccess {
            showToast(
                if (deleteFiles) tr("Removed game and files", "Juego y archivos borrados")
                else tr("Removed from Library", "Quitado de la biblioteca"),
            )
            refreshLibrary()
            refreshDownloads()
        }.onFailure {
            showToast(tr("Remove failed: ${it.message}", "Error al quitar: ${it.message}"))
        }
    }

    suspend fun toggleFavorite(shop: String, objectId: String) {
        HydraNative.call(
            "library_toggle_favorite",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
            },
        ).onSuccess {
            refreshLibrary()
        }.onFailure {
            showToast(tr("Favorite update failed: ${it.message}", "Error al actualizar favorito: ${it.message}"))
        }
    }

    suspend fun toggleConceal(shop: String, objectId: String) {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call(
            "library_toggle_conceal",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
            },
        ).onSuccess { el ->
            val hidden = (el as? JsonObject)?.get("isConcealed")?.jsonPrimitive?.booleanOrNull == true
            refreshLibrary()
            showToast(
                if (hidden) (if (isEs) "Juego ocultado de la biblioteca" else "Hidden from Library")
                else (if (isEs) "Juego visible en la biblioteca" else "Restored to Library"),
            )
        }
    }

    suspend fun addCustomGame(title: String, executablePath: String, coverImageUrl: String? = null): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call(
            "library_add_custom",
            buildJsonObject {
                put("title", title.trim())
                put("executablePath", executablePath.trim())
                if (!coverImageUrl.isNullOrBlank()) put("coverImageUrl", coverImageUrl.trim())
            },
        ).map {
            refreshLibrary()
            showToast(if (isEs) "Añadido a la biblioteca: $title" else "Added to Library: $title")
        }.onFailure { showToast("${it.message}") }
    }

    suspend fun scanInstalledGames(paths: List<String> = emptyList()): Result<List<ScannedGameCandidate>> =
        HydraNative.call(
            "library_scan_installed_games",
            buildJsonObject {
                if (paths.isNotEmpty()) {
                    put("paths", buildJsonArray { paths.forEach { add(JsonPrimitive(it)) } })
                }
            },
        ).map { el ->
            (el as? JsonArray)?.mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                ScannedGameCandidate(
                    folderPath = o.str("folderPath"),
                    folderName = o.str("folderName"),
                    executablePath = o.str("executablePath"),
                    sizeBytes = o["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                    matchedShop = o.str("matchedShop").ifEmpty { "custom" },
                    matchedObjectId = o.str("matchedObjectId"),
                    matchedTitle = o.str("matchedTitle").ifEmpty { o.str("folderName") },
                    coverImageUrl = o.optStr("coverImageUrl"),
                )
            } ?: emptyList()
        }

    suspend fun importScannedGames(items: List<ScannedGameCandidate>): Result<Int> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call(
            "library_import_scanned",
            buildJsonObject {
                put(
                    "items",
                    buildJsonArray {
                        items.forEach { c ->
                            add(
                                buildJsonObject {
                                    put("folderPath", c.folderPath)
                                    put("folderName", c.folderName)
                                    put("executablePath", c.executablePath)
                                    put("matchedShop", c.matchedShop)
                                    put("matchedObjectId", c.matchedObjectId)
                                    put("matchedTitle", c.matchedTitle)
                                    c.coverImageUrl?.let { put("coverImageUrl", it) }
                                },
                            )
                        }
                    },
                )
            },
        ).map { el ->
            val n = (el as? JsonObject)?.get("imported")?.jsonPrimitive?.intOrNull ?: items.size
            refreshLibrary()
            showToast(if (isEs) "$n juego(s) importado(s) a la biblioteca" else "Imported $n game(s) to Library")
            n
        }.onFailure { showToast("${it.message}") }
    }

    private fun parseCollections(el: JsonElement): List<GameCollection> =
        (el as? JsonArray)?.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            val id = o.str("id")
            val name = o.str("name")
            if (id.isEmpty() || name.isEmpty()) return@mapNotNull null
            val ids = (o["gameIds"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            GameCollection(id = id, name = name, gameIds = ids)
        } ?: emptyList()

    suspend fun refreshCollections() {
        HydraNative.call("collections_list").onSuccess { _collections.value = parseCollections(it) }
    }

    suspend fun createCollection(name: String): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call("collections_create", buildJsonObject { put("name", name.trim()) })
            .map {
                _collections.value = parseCollections(it)
                showToast(if (isEs) "Colección creada: $name" else "Collection created: $name")
            }.onFailure { showToast("${it.message}") }
    }

    suspend fun renameCollection(id: String, name: String): Result<Unit> =
        HydraNative.call("collections_rename", buildJsonObject {
            put("id", id)
            put("name", name.trim())
        }).map { _collections.value = parseCollections(it) }

    suspend fun deleteCollection(id: String): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call("collections_delete", buildJsonObject { put("id", id) })
            .map {
                _collections.value = parseCollections(it)
                showToast(if (isEs) "Colección eliminada" else "Collection deleted")
            }
    }

    suspend fun toggleGameInCollection(collectionId: String, gameKey: String): Result<Unit> =
        HydraNative.call("collections_toggle_game", buildJsonObject {
            put("collectionId", collectionId)
            put("gameKey", gameKey)
        }).map { _collections.value = parseCollections(it) }

    suspend fun renameGame(shop: String, objectId: String, newTitle: String): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call("game_rename", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
            put("title", newTitle.trim())
        }).map {
            refreshLibrary()
            showToast(if (isEs) "Nombre actualizado" else "Game renamed")
        }.onFailure { showToast("${it.message}") }
    }

    suspend fun setGamePlaytime(shop: String, objectId: String, playTimeMs: Long): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call("game_set_playtime", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
            put("playTimeMs", playTimeMs.coerceAtLeast(0L))
        }).map {
            refreshLibrary()
            showToast(if (isEs) "Tiempo de juego actualizado" else "Playtime updated")
        }
    }

    fun recordGameLaunch(shop: String, objectId: String) {
        val title = _library.value.firstOrNull { it.shop == shop && it.objectId == objectId }?.title ?: objectId
        saveActiveLaunchSession(shop, objectId, title)
        scope.launch {
            HydraNative.call("game_record_launch", buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
            })
        }
    }

    suspend fun searchGameArtwork(shop: String, objectId: String, assetType: String, page: Int = 0): Result<List<ArtworkOption>> =
        HydraNative.call("game_artwork_search", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
            put("assetType", assetType)
            put("page", page)
        }).map { el ->
            val arr = (el as? JsonObject)?.get("items") as? JsonArray ?: return@map emptyList()
            arr.mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                val url = o.str("url")
                if (url.isEmpty()) return@mapNotNull null
                ArtworkOption(
                    id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    url = url,
                    thumb = o.str("thumb").ifEmpty { url },
                )
            }
        }

    suspend fun setGameArtwork(shop: String, objectId: String, assetType: String, url: String?): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call("game_set_artwork", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
            put("assetType", assetType)
            if (url != null) put("url", url) else put("url", kotlinx.serialization.json.JsonNull)
        }).map {
            refreshLibrary()
            showToast(if (isEs) "Arte actualizado" else "Artwork updated")
        }.onFailure { showToast("${it.message}") }
    }

    suspend fun transferGame(shop: String, objectId: String, destRoot: String): Result<String> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call("game_transfer", buildJsonObject {
            put("shop", shop)
            put("objectId", objectId)
            put("destRoot", destRoot)
        }).map { el ->
            val newPath = (el as? JsonObject)?.str("newPath").orEmpty()
            refreshLibrary()
            refreshDownloads()
            showToast(if (isEs) "Juego movido a $newPath" else "Moved game to $newPath")
            newPath
        }.onFailure { showToast("${it.message}") }
    }

    suspend fun scanExecutables(path: String): Result<List<ExecutableCandidate>> =
        HydraNative.call("library_scan_executables", buildJsonObject { put("path", path) }).map { el ->
            val raw = (el as? JsonArray)?.mapNotNull { item ->
                val o = item as? JsonObject ?: return@mapNotNull null
                ExecutableCandidate(
                    name = o.str("name"),
                    relativePath = o.str("relativePath"),
                    absolutePath = o.str("absolutePath"),
                    sizeBytes = o["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
                    recommended = o["recommended"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            } ?: emptyList()
            val utilityRegex = Regex("(quicksfv|unins\\d*|crashhandler|vc_redist|vcredist|dxsetup|dxwebsetup|dotnetty|unitycrash|^md5/)", RegexOption.IGNORE_CASE)
            val setupRegex = Regex("^setup\\.exe$", RegexOption.IGNORE_CASE)
            val ranked = raw.sortedWith(
                compareByDescending<ExecutableCandidate> { !utilityRegex.containsMatchIn(it.relativePath) }
                    .thenByDescending { it.recommended && !utilityRegex.containsMatchIn(it.relativePath) }
                    .thenByDescending { setupRegex.matches(it.relativePath) }
                    .thenBy { it.relativePath.count { ch -> ch == '/' } }
                    .thenByDescending { it.sizeBytes },
            )
            ranked.mapIndexed { idx, c ->
                c.copy(recommended = idx == 0 && !utilityRegex.containsMatchIn(c.relativePath))
            }
        }

    suspend fun refreshSources() {
        HydraNative.call("sources_list").onSuccess { el ->
            _sources.value = (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseSource) } ?: emptyList()
        }
    }

    fun formatSourceError(raw: String): String {
        val isEs = HydraLocale.current == AppLang.ES
        val lower = raw.lowercase()
        return when {
            lower.contains("source_already_added") ->
                if (isEs) "Esta fuente ya está instalada" else "Source is already installed"
            lower.contains("status 522") || lower.contains("status 521") || lower.contains("status 523") ->
                if (isEs) "Servidor de la fuente caído (Cloudflare 522)" else "Source host is currently offline (HTTP 522)"
            lower.contains("status 500") || lower.contains("status 502") || lower.contains("status 503") || lower.contains("status 504") ->
                if (isEs) "Servidor de la fuente temporalmente no disponible (HTTP 5xx)" else "Source server temporarily unavailable (HTTP 5xx)"
            lower.contains("status 451") ->
                if (isEs) "Bloqueado por región/operador (HTTP 451)" else "Blocked in your region/ISP (HTTP 451)"
            lower.contains("status 404") ->
                if (isEs) "Archivo de fuente no encontrado (HTTP 404)" else "Source JSON not found (HTTP 404)"
            lower.contains("error sending request") || lower.contains("timed out") || lower.contains("dns") ->
                if (isEs) "El servidor de esta fuente no responde (caído o bloqueado)" else "Source server did not respond (host offline or blocked)"
            else ->
                if (isEs) "Error de fuente: $raw" else "Source error: $raw"
        }
    }

    suspend fun addSource(url: String): Result<Unit> = sourceAddMutex.withLock {
        val clean = url.trim()
        _installingSource.value = clean
        try {
            HydraNative.call("sources_add", buildJsonObject { put("url", clean) }).map { el ->
                val updated = (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseSource) } ?: emptyList()
                _sources.value = updated
                val added = updated.firstOrNull { it.url == clean } ?: updated.lastOrNull()
                val label = added?.name?.takeIf { it.isNotBlank() && it != clean }
                    ?: clean.substringAfterLast('/').ifBlank { clean }
                val count = added?.downloadCount ?: 0L
                val isEs = HydraLocale.current == AppLang.ES
                showToast(
                    if (isEs) "Fuente instalada: $label ($count juegos)"
                    else "Source installed: $label ($count games)",
                )
            }.onFailure { err ->
                showToast(formatSourceError(err.message.orEmpty()))
            }
        } finally {
            _installingSource.value = null
        }
    }

    suspend fun fetchHydraLibrarySources(forceRefresh: Boolean = false): Result<List<HydraLibrarySource>> {
        if (!forceRefresh && _hydraLibrarySources.value.isNotEmpty()) {
            return Result.success(_hydraLibrarySources.value)
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(HydraEndpoints.HYDRA_LIBRARY_API_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 12_000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "HydraAndroid/1.0")
                }
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val root = Json.parseToJsonElement(body).jsonObject
                val arr = root["sources"] as? JsonArray ?: JsonArray(emptyList())
                val parsed = arr.mapNotNull { item ->
                    val o = item as? JsonObject ?: return@mapNotNull null
                    val url = o.str("url")
                    val title = o.str("title")
                    if (url.isEmpty() || title.isEmpty()) return@mapNotNull null
                    val statuses = (o["status"] as? JsonArray)
                        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        ?: emptyList()
                    val stats = o["stats"] as? JsonObject
                    val rating = o["rating"] as? JsonObject
                    val hosters = (o["topDownloadOption"] as? JsonArray)
                        ?.mapNotNull { (it as? JsonObject)?.optStr("name") }
                        ?.take(4)
                        ?: emptyList()
                    HydraLibrarySource(
                        id = (o["id"] as? JsonPrimitive)?.intOrNull ?: url.hashCode(),
                        title = title,
                        description = o.str("description"),
                        url = url,
                        gamesCount = (o["gamesCount"] as? JsonPrimitive)?.longOrNull ?: 0L,
                        statuses = statuses,
                        installs = (stats?.get("installs") as? JsonPrimitive)?.longOrNull ?: 0L,
                        ratingAvg = (rating?.get("avg") as? JsonPrimitive)?.doubleOrNull ?: 0.0,
                        topHosters = hosters,
                    )
                }
                _hydraLibrarySources.value = parsed
                parsed
            }
        }
    }

    /**
     * Parses and installs one or more source URLs from a hydralauncher://install-source?... URI
     * (such as links triggered by https://library.hydra.wiki/sources/).
     * Returns (isError, statusMessage) for inline UI banners.
     */
    suspend fun installSourcesFromUri(uri: android.net.Uri): Pair<Boolean, String> {
        val isEs = HydraLocale.current == AppLang.ES
        val rawParams = buildList {
            addAll(uri.getQueryParameters("urls"))
            addAll(uri.getQueryParameters("urls[]"))
            uri.getQueryParameter("url")?.let { add(it) }
        }
        val targets = rawParams
            .flatMap { raw ->
                // Split comma-joined URLs without breaking URLs that might contain commas inside paths.
                raw.split(Regex(",(?=https?://|file://|/)"))
            }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        if (targets.isEmpty()) {
            val msg = if (isEs) "No se encontró ninguna URL de fuente en el enlace" else "No source URL found in link"
            showToast(msg)
            return true to msg
        }

        var installedCount = 0
        var alreadyCount = 0
        var lastError: String? = null
        var lastInstalledName: String? = null

        for (srcUrl in targets) {
            val beforeUrls = _sources.value.map { it.url }.toSet()
            showToast(
                if (isEs) "Instalando fuente: ${srcUrl.substringAfterLast('/')}"
                else "Installing source: ${srcUrl.substringAfterLast('/')}",
            )
            val res = addSource(srcUrl)
            if (res.isSuccess) {
                installedCount++
                val added = _sources.value.firstOrNull { it.url !in beforeUrls }
                    ?: _sources.value.firstOrNull { it.url == srcUrl }
                lastInstalledName = added?.name?.takeIf { it.isNotBlank() && it != srcUrl }
                    ?: srcUrl.substringAfterLast('/')
            } else {
                val msg = res.exceptionOrNull()?.message.orEmpty()
                if (msg.contains("source_already_added")) {
                    alreadyCount++
                } else {
                    lastError = msg
                }
            }
        }

        return when {
            installedCount > 0 -> {
                val label = if (installedCount == 1 && !lastInstalledName.isNullOrBlank()) {
                    if (isEs) "Fuente instalada: $lastInstalledName" else "Installed: $lastInstalledName"
                } else {
                    if (isEs) "$installedCount fuente(s) instalada(s)" else "$installedCount source(s) installed"
                }
                false to label
            }
            alreadyCount > 0 && lastError == null -> {
                false to (if (isEs) "Esta fuente ya estaba instalada" else "Source already installed")
            }
            else -> {
                true to (lastError ?: if (isEs) "No se pudo instalar la fuente" else "Failed to install source")
            }
        }
    }

    suspend fun removeSource(id: String) {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("sources_remove", buildJsonObject { put("id", id) }).onSuccess { el ->
            _sources.value = (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseSource) } ?: emptyList()
            showToast(if (isEs) "Fuente eliminada" else "Source removed")
        }.onFailure {
            showToast("${it.message}")
        }
    }

    suspend fun removeAllSources() {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("sources_remove_all").onSuccess {
            _sources.value = emptyList()
            showToast(if (isEs) "Todas las fuentes eliminadas" else "All sources removed")
        }.onFailure {
            showToast("${it.message}")
        }
    }

    suspend fun syncSources() {
        val isEs = HydraLocale.current == AppLang.ES
        showToast(if (isEs) "Sincronizando fuentes..." else "Syncing download sources...")
        HydraNative.call("sources_sync").onSuccess { el ->
            _sources.value = (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseSource) } ?: emptyList()
            refreshLibrary()
            showToast(if (isEs) "Fuentes sincronizadas" else "Sources synced")
        }.onFailure {
            showToast("${it.message}")
        }
    }

    suspend fun syncSource(id: String, name: String) {
        val isEs = HydraLocale.current == AppLang.ES
        showToast(if (isEs) "Sincronizando $name..." else "Syncing $name...")
        HydraNative.call("sources_sync_one", buildJsonObject { put("id", id) }).onSuccess { el ->
            _sources.value = (el as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseSource) } ?: emptyList()
            refreshLibrary()
            showToast(if (isEs) "$name sincronizada" else "$name synced")
        }.onFailure {
            showToast("${it.message}")
        }
    }

    private fun applyPrefsSideEffects(el: JsonObject) {
        val code = HydraLocale.resolveLangCode(el["language"]?.jsonPrimitive?.contentOrNull)
        HydraLocale.currentCode = code
        HydraLocale.current = if (code.startsWith("es", ignoreCase = true)) AppLang.ES else AppLang.EN
        HydraFormatting.useBitsPerSec = el["speedUnit"]?.jsonPrimitive?.contentOrNull == "mbps"
        HydraAudioFeedback.navSoundsEnabled = el["navSoundsEnabled"]?.jsonPrimitive?.booleanOrNull == true
        HydraColors.applyPreset(el["themePreset"]?.jsonPrimitive?.contentOrNull)
    }

    suspend fun refreshPrefs() {
        HydraNative.call("prefs_get").onSuccess { el ->
            if (el is JsonObject) {
                _prefs.value = el
                applyPrefsSideEffects(el)
            }
        }
    }

    suspend fun updatePrefs(patch: JsonObject): Result<Unit> =
        HydraNative.call("prefs_update", patch).map { el ->
            if (el is JsonObject) {
                _prefs.value = el
                applyPrefsSideEffects(el)
            }
            refreshDownloads()
        }.onFailure {
            showToast(tr("Settings update failed: ${it.message}", "Error al guardar ajustes: ${it.message}"))
        }

    suspend fun checkLatestRelease(currentVersion: String): Result<ReleaseUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(HydraEndpoints.GITHUB_LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "HydraAndroidFork/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val obj = HydraNative.json.parseToJsonElement(text).jsonObject
                val tag = obj.str("tag_name")
                val cleanTag = tag.removePrefix("v").substringBefore("-")
                val cleanCur = currentVersion.removePrefix("v").substringBefore("-")
                val isNewer = compareSemver(cleanTag, cleanCur) > 0
                ReleaseUpdateInfo(
                    tagName = tag.ifEmpty { "v5.0.4" },
                    name = obj.str("name").ifEmpty { tag },
                    publishedAt = obj.str("published_at").take(10),
                    body = obj.str("body").take(600),
                    htmlUrl = obj.str("html_url"),
                    isNewer = isNewer,
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun compareSemver(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        val max = maxOf(pa.size, pb.size)
        for (i in 0 until max) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    suspend fun setInstallPath(path: String): Result<Unit> =
        updatePrefs(buildJsonObject { put("installPath", path) }).onSuccess {
            showToast(HydraLocale.strings().toastInstallFolderUpdated)
        }

    suspend fun testDebrid(provider: String, apiKey: String): Result<String> =
        HydraNative.call(
            "debrid_test",
            buildJsonObject {
                put("provider", provider)
                put("apiKey", apiKey)
            },
        ).map { el ->
            showToast(tr("$provider connected", "$provider conectado"))
            el.toString()
        }.onFailure {
            showToast(tr("$provider failed: ${it.message}", "Error de $provider: ${it.message}"))
        }

    suspend fun refreshAuth() {
        HydraNative.call("auth_status").onSuccess { el ->
            val o = el as? JsonObject ?: return@onSuccess
            val user = o["user"] as? JsonObject
            val loggedIn = o["loggedIn"]?.jsonPrimitive?.booleanOrNull == true
            _auth.value = AuthState(
                loggedIn = loggedIn,
                authUrl = o.str("authUrl").ifEmpty { HydraEndpoints.AUTH_BASE_URL },
                displayName = user?.str("displayName")?.ifEmpty { null },
                username = user?.str("username")?.ifEmpty { null },
                profileImageUrl = user?.str("profileImageUrl")?.ifEmpty { null },
            )
            if (loggedIn) {
                scope.launch { refreshSocial() }
            } else {
                _social.value = SocialSnapshot()
                _chatConversations.value = emptyList()
            }
        }
    }

    suspend fun applyAuthCallback(url: String): Result<Unit> =
        HydraNative.call("auth_apply_callback", buildJsonObject { put("url", url) }).map {
            refreshAuth()
            refreshNotifications()
            scope.launch { refreshSocial(); refreshChats() }
            val isEs = HydraLocale.current == AppLang.ES
            showToast(if (isEs) "Sesión iniciada en Hydra Cloud" else "Signed in to Hydra Cloud")
            scope.launch { syncCloudLibrary() }
            Unit
        }.onFailure {
            showToast(tr("Sign-in failed: ${it.message}", "Error al iniciar sesión: ${it.message}"))
        }

    suspend fun logout() {
        HydraNative.call("auth_logout").onSuccess {
            _social.value = SocialSnapshot()
            _chatConversations.value = emptyList()
            refreshAuth()
            refreshNotifications()
            showToast(tr("Signed out", "Sesión cerrada"))
        }.onFailure {
            showToast(tr("Sign-out failed: ${it.message}", "Error al cerrar sesión: ${it.message}"))
        }
    }

    suspend fun fetchGameAchievements(shop: String, objectId: String): Result<AchievementsPage> =
        HydraNative.call(
            "game_achievements",
            buildJsonObject {
                put("shop", shop)
                put("objectId", objectId)
                put("language", preferredLanguage())
            },
        ).map { el ->
            val o = el.jsonObject
            val items = (o["items"] as? JsonArray)?.mapNotNull { item ->
                val a = item as? JsonObject ?: return@mapNotNull null
                GameAchievement(
                    name = a.str("name"),
                    displayName = a.str("displayName").ifEmpty { a.str("name") },
                    description = a.str("description"),
                    icon = a.str("icon"),
                    iconGray = a.str("iconGray").ifEmpty { a.str("icon") },
                    hidden = a["hidden"]?.jsonPrimitive?.booleanOrNull == true,
                    unlocked = a["unlocked"]?.jsonPrimitive?.booleanOrNull == true,
                    unlockTime = a["unlockTime"]?.jsonPrimitive?.longOrNull,
                    globalUnlockPercentage = a["globalUnlockPercentage"]?.jsonPrimitive?.doubleOrNull,
                    points = a["points"]?.jsonPrimitive?.longOrNull ?: 0L,
                )
            } ?: emptyList()
            AchievementsPage(
                items = items,
                totalCount = o["totalCount"]?.jsonPrimitive?.intOrNull ?: items.size,
                unlockedCount = o["unlockedCount"]?.jsonPrimitive?.intOrNull ?: items.count { it.unlocked },
                totalPoints = o["totalPoints"]?.jsonPrimitive?.longOrNull ?: 0L,
                earnedPoints = o["earnedPoints"]?.jsonPrimitive?.longOrNull ?: 0L,
                requiresLogin = o["requiresLogin"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }

    suspend fun syncCloudLibrary(): Result<Pair<Int, Int>> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call("cloud_sync_library").map { el ->
            val o = el as? JsonObject
            val uploaded = o?.get("uploaded")?.jsonPrimitive?.intOrNull ?: 0
            val merged = o?.get("merged")?.jsonPrimitive?.intOrNull ?: 0
            refreshLibrary()
            refreshCollections()
            showToast(
                if (isEs) "Hydra Cloud sincronizado ($uploaded subidos, $merged actualizados)"
                else "Hydra Cloud synced ($uploaded uploaded, $merged updated)",
            )
            uploaded to merged
        }.onFailure {
            showToast(if (isEs) "Error al sincronizar: ${it.message}" else "Sync failed: ${it.message}")
        }
    }

    private fun JsonObject?.statLong(key: String): Long {
        val el = this?.get(key) ?: return 0L
        return when (el) {
            is JsonPrimitive -> el.longOrNull ?: el.doubleOrNull?.toLong() ?: 0L
            is JsonObject -> {
                val v = el["value"] as? JsonPrimitive
                v?.longOrNull ?: v?.doubleOrNull?.toLong() ?: 0L
            }
            else -> 0L
        }
    }

    suspend fun fetchProfile(): Result<UserProfileInfo> =
        HydraNative.call("profile_get").map { el ->
            val o = el.jsonObject
            val u = (o["user"] as? JsonObject) ?: JsonObject(emptyMap())
            val st = o["stats"] as? JsonObject
            val sub = u["subscription"] as? JsonObject
            val badges = (o["badges"] as? JsonArray)?.mapNotNull { item ->
                val b = item as? JsonObject ?: return@mapNotNull null
                val title = b.str("title").ifEmpty { b.str("name") }
                if (title.isEmpty()) return@mapNotNull null
                UserBadge(
                    name = b.str("name"),
                    title = title,
                    description = b.str("description"),
                    url = (b["badge"] as? JsonObject)?.optStr("url") ?: b.optStr("url"),
                )
            } ?: emptyList()
            val blocked = (o["blockedUsers"] as? JsonArray)?.mapNotNull { item ->
                val b = item as? JsonObject ?: return@mapNotNull null
                val target = (b["blockedUser"] as? JsonObject) ?: (b["user"] as? JsonObject) ?: b
                val id = target.str("id").ifEmpty { b.str("id") }
                if (id.isEmpty()) return@mapNotNull null
                BlockedUser(
                    id = id,
                    displayName = target.str("displayName").ifEmpty { target.str("username").ifEmpty { id } },
                    profileImageUrl = target.optStr("profileImageUrl"),
                )
            } ?: emptyList()
            val achCount = st.statLong("achievementsCount")
                .takeIf { it > 0L }
                ?: st.statLong("completedAchievementCount")
            val achPoints = st.statLong("unlockedAchievementSum")
                .takeIf { it > 0L }
                ?: st.statLong("unlockedAchievementPoints")
            UserProfileInfo(
                id = u.str("id"),
                displayName = u.str("displayName").ifEmpty { u.str("username").ifEmpty { "Hydra" } },
                username = u.optStr("username"),
                profileImageUrl = u.optStr("profileImageUrl"),
                bio = u.optStr("bio"),
                profileVisibility = u.str("profileVisibility").ifEmpty { "PUBLIC" },
                subscriptionStatus = sub?.optStr("status"),
                libraryCount = st.statLong("libraryCount"),
                friendsCount = st.statLong("friendsCount"),
                totalPlayTimeInSeconds = st.statLong("totalPlayTimeInSeconds"),
                achievementsCount = achCount,
                unlockedAchievementSum = achPoints,
                karma = u.statLong("karma").takeIf { it > 0L } ?: st.statLong("karma"),
                badges = badges,
                blockedUsers = blocked,
            )
        }

    suspend fun updateProfilePrivacy(visibility: String): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call(
            "profile_update_privacy",
            buildJsonObject { put("profileVisibility", visibility) },
        ).map {
            showToast(if (isEs) "Privacidad actualizada: $visibility" else "Privacy updated: $visibility")
        }.onFailure { showToast("${it.message}") }
    }

    suspend fun unblockUser(userId: String): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call(
            "profile_unblock_user",
            buildJsonObject { put("userId", userId) },
        ).map {
            showToast(if (isEs) "Usuario desbloqueado" else "User unblocked")
        }.onFailure { showToast("${it.message}") }
    }

    private fun parseNotifications(el: JsonElement): NotificationsState {
        val o = el as? JsonObject ?: return NotificationsState()
        val items = (o["items"] as? JsonArray)?.mapNotNull { item ->
            val n = item as? JsonObject ?: return@mapNotNull null
            val id = n.str("id")
            if (id.isEmpty()) return@mapNotNull null
            HydraNotification(
                id = id,
                title = n.str("title").ifEmpty { "Hydra" },
                body = n.str("body"),
                kind = n.str("kind").ifEmpty { "info" },
                isRead = n["isRead"]?.jsonPrimitive?.booleanOrNull == true,
                isLocal = n["isLocal"]?.jsonPrimitive?.booleanOrNull != false,
                createdAt = n.str("createdAt"),
            )
        } ?: emptyList()
        val unread = o["unreadCount"]?.jsonPrimitive?.intOrNull ?: items.count { !it.isRead }
        return NotificationsState(items = items, unreadCount = unread)
    }

    suspend fun refreshNotifications() {
        HydraNative.call("notifications_list").onSuccess { _notifications.value = parseNotifications(it) }
    }

    suspend fun markNotificationRead(id: String, isLocal: Boolean) {
        HydraNative.call(
            "notifications_mark_read",
            buildJsonObject {
                put("id", id)
                put("isLocal", isLocal)
            },
        ).onSuccess { _notifications.value = parseNotifications(it) }
    }

    suspend fun deleteNotification(id: String, isLocal: Boolean) {
        HydraNative.call(
            "notifications_delete",
            buildJsonObject {
                put("id", id)
                put("isLocal", isLocal)
            },
        ).onSuccess { _notifications.value = parseNotifications(it) }
    }

    suspend fun clearAllNotifications() {
        val isEs = HydraLocale.current == AppLang.ES
        HydraNative.call("notifications_clear_all").onSuccess {
            _notifications.value = parseNotifications(it)
            showToast(if (isEs) "Notificaciones locales limpiadas" else "Local notifications cleared")
        }
    }

    // ---- Social (Friends, Requests, User Profiles, Chat) ----

    private fun parseFriend(f: JsonObject, unreadMap: Map<String, Long> = emptyMap()): SocialFriend? {
        val id = f.str("id")
        if (id.isEmpty()) return null
        val cg = f["currentGame"] as? JsonObject
        val currentGame = if (cg != null && cg.str("title").isNotEmpty()) {
            FriendGameInfo(
                objectId = cg.str("objectId"),
                shop = cg.str("shop").ifEmpty { "steam" },
                title = cg.str("title"),
                iconUrl = cg.optStr("iconUrl"),
            )
        } else {
            null
        }
        return SocialFriend(
            id = id,
            displayName = f.str("displayName").ifEmpty { id },
            profileImageUrl = f.optStr("profileImageUrl"),
            backgroundImageUrl = f.optStr("backgroundImageUrl"),
            isOnline = f["isOnline"]?.jsonPrimitive?.booleanOrNull == true,
            isOfficial = f["isOfficial"]?.jsonPrimitive?.booleanOrNull == true,
            currentGame = currentGame,
            unreadCount = unreadMap[id] ?: 0L,
        )
    }

    suspend fun refreshSocial(): Result<SocialSnapshot> {
        if (!_auth.value.loggedIn) {
            _social.value = SocialSnapshot()
            return Result.success(_social.value)
        }
        return HydraNative.call(
            "social_friends_list",
            buildJsonObject { put("language", preferredLanguage()) },
        ).map { el ->
            val o = el.jsonObject
            val unreadMap = buildMap<String, Long> {
                (o["unreadByFriend"] as? JsonArray)?.forEach { item ->
                    val u = item as? JsonObject ?: return@forEach
                    val fid = u.str("friendId")
                    val cnt = u["unreadCount"]?.jsonPrimitive?.longOrNull ?: 0L
                    if (fid.isNotEmpty() && cnt > 0L) put(fid, cnt)
                }
            }
            val friends = (o["friends"] as? JsonArray)?.mapNotNull { item ->
                (item as? JsonObject)?.let { parseFriend(it, unreadMap) }
            } ?: emptyList()
            val requests = (o["requests"] as? JsonArray)?.mapNotNull { item ->
                val r = item as? JsonObject ?: return@mapNotNull null
                val id = r.str("id")
                if (id.isEmpty()) return@mapNotNull null
                FriendRequestItem(
                    id = id,
                    displayName = r.str("displayName").ifEmpty { id },
                    profileImageUrl = r.optStr("profileImageUrl"),
                    type = r.str("type").uppercase().ifEmpty { "RECEIVED" },
                )
            } ?: emptyList()
            val snap = SocialSnapshot(
                myId = o.str("myId"),
                totalFriends = o["totalFriends"]?.jsonPrimitive?.longOrNull ?: friends.size.toLong(),
                onlineFriends = o["onlineFriends"]?.jsonPrimitive?.longOrNull ?: friends.count { it.isOnline }.toLong(),
                friends = friends,
                requests = requests,
                chatUnreadTotal = o["chatUnreadTotal"]?.jsonPrimitive?.longOrNull ?: 0L,
                officialUnread = o["officialUnread"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
            _social.value = snap
            snap
        }
    }

    suspend fun searchFriends(query: String): Result<List<SocialFriend>> =
        HydraNative.call(
            "social_friends_search",
            buildJsonObject { put("query", query) },
        ).map { el ->
            val arr = (el as? JsonObject)?.get("friends") as? JsonArray ?: return@map emptyList()
            arr.mapNotNull { (it as? JsonObject)?.let { o -> parseFriend(o) } }
        }

    suspend fun sendFriendAction(action: String, target: String): Result<Unit> {
        val isEs = HydraLocale.current == AppLang.ES
        return HydraNative.call(
            "social_friend_action",
            buildJsonObject {
                put("action", action)
                put("target", target)
            },
        ).map {
            refreshSocial()
            val msg = when (action) {
                "SEND" -> if (isEs) "Solicitud de amistad enviada" else "Friend request sent"
                "ACCEPTED" -> if (isEs) "Solicitud aceptada" else "Friend request accepted"
                "REFUSED" -> if (isEs) "Solicitud rechazada" else "Friend request declined"
                "CANCEL" -> if (isEs) "Solicitud cancelada" else "Friend request cancelled"
                "UNDO_FRIENDSHIP" -> if (isEs) "Amigo eliminado" else "Friend removed"
                "BLOCK" -> if (isEs) "Usuario bloqueado" else "User blocked"
                "UNBLOCK" -> if (isEs) "Usuario desbloqueado" else "User unblocked"
                else -> if (isEs) "Acción completada" else "Action completed"
            }
            showToast(msg)
        }.onFailure { err ->
            val raw = err.message.orEmpty()
            val msg = when {
                raw.contains("friend_code_length_error") ->
                    if (isEs) "El código de amigo debe tener 8 caracteres" else "Friend code must be 8 characters"
                raw.contains("already_friends") ->
                    if (isEs) "Ya sois amigos" else "Already friends"
                raw.contains("friend_request_pending") ->
                    if (isEs) "Ya hay una solicitud pendiente" else "Friend request already pending"
                raw.contains("friend_code_not_found") ->
                    if (isEs) "Código de amigo no encontrado" else "Friend code not found"
                else -> raw
            }
            showToast(msg)
        }
    }

    suspend fun fetchUserProfile(userId: String): Result<PublicUserProfile> =
        HydraNative.call(
            "social_user_profile",
            buildJsonObject { put("userId", userId) },
        ).map { el ->
            val o = el.jsonObject
            val u = (o["user"] as? JsonObject) ?: JsonObject(emptyMap())
            val st = o["stats"] as? JsonObject
            val rel = u["relation"] as? JsonObject
            val badges = (o["badges"] as? JsonArray)?.mapNotNull { item ->
                val b = item as? JsonObject ?: return@mapNotNull null
                val title = b.str("title").ifEmpty { b.str("name") }
                if (title.isEmpty()) return@mapNotNull null
                UserBadge(
                    name = b.str("name"),
                    title = title,
                    description = b.str("description"),
                    url = (b["badge"] as? JsonObject)?.optStr("url") ?: b.optStr("url"),
                )
            } ?: emptyList()
            val library = (o["library"] as? JsonArray)?.mapNotNull { item ->
                val g = item as? JsonObject ?: return@mapNotNull null
                val oid = g.str("objectId")
                val title = g.str("title")
                if (oid.isEmpty() || title.isEmpty()) return@mapNotNull null
                PublicUserGame(
                    shop = g.str("shop").ifEmpty { "steam" },
                    objectId = oid,
                    title = title,
                    coverImageUrl = g.optStr("coverImageUrl")
                        ?: g.optStr("libraryImageUrl")
                        ?: g.optStr("iconUrl"),
                    playTimeInSeconds = g["playTimeInSeconds"]?.jsonPrimitive?.longOrNull ?: 0L,
                )
            } ?: emptyList()
            val friends = (o["friends"] as? JsonArray)?.mapNotNull { item ->
                (item as? JsonObject)?.let { parseFriend(it) }
            } ?: emptyList()
            PublicUserProfile(
                id = u.str("id").ifEmpty { userId },
                displayName = u.str("displayName").ifEmpty { u.str("username").ifEmpty { userId } },
                username = u.optStr("username"),
                profileImageUrl = u.optStr("profileImageUrl"),
                backgroundImageUrl = u.optStr("backgroundImageUrl"),
                bio = u.optStr("bio"),
                relationStatus = rel?.optStr("status"),
                relationAId = rel?.optStr("AId"),
                relationBId = rel?.optStr("BId"),
                libraryCount = st.statLong("libraryCount").takeIf { it > 0L } ?: library.size.toLong(),
                friendsCount = st.statLong("friendsCount").takeIf { it > 0L } ?: friends.size.toLong(),
                totalPlayTimeInSeconds = st.statLong("totalPlayTimeInSeconds"),
                achievementsCount = st.statLong("achievementsCount")
                    .takeIf { it > 0L }
                    ?: st.statLong("completedAchievementCount"),
                badges = badges,
                library = library,
                friends = friends,
            )
        }

    suspend fun refreshChats(): Result<List<ChatConversation>> {
        if (!_auth.value.loggedIn) {
            _chatConversations.value = emptyList()
            return Result.success(emptyList())
        }
        return HydraNative.call(
            "social_chats_list",
            buildJsonObject { put("language", preferredLanguage()) },
        ).map { el ->
            val arr = (el as? JsonObject)?.get("conversations") as? JsonArray ?: return@map emptyList()
            val list = arr.mapNotNull { item ->
                val c = item as? JsonObject ?: return@mapNotNull null
                val fid = c.str("friendId")
                if (fid.isEmpty()) return@mapNotNull null
                val f = c["friend"] as? JsonObject
                val lm = c["lastMessage"] as? JsonObject
                val senderId = lm?.str("senderId").orEmpty()
                ChatConversation(
                    friendId = fid,
                    displayName = f?.str("displayName")?.ifEmpty { fid } ?: fid,
                    profileImageUrl = f?.optStr("profileImageUrl"),
                    isOfficial = f?.get("isOfficial")?.jsonPrimitive?.booleanOrNull == true || fid == "HYDRAOFC",
                    lastMessageBody = lm?.str("body").orEmpty(),
                    lastMessageFromMe = senderId.isNotEmpty() && senderId != fid,
                    lastMessageAt = c.str("lastMessageAt"),
                    lastMessageSeq = lm?.get("seq")?.jsonPrimitive?.longOrNull ?: 0L,
                    unreadCount = c["unreadCount"]?.jsonPrimitive?.longOrNull ?: 0L,
                    canSend = c["canSend"]?.jsonPrimitive?.booleanOrNull != false,
                )
            }
            _chatConversations.value = list
            list
        }
    }

    suspend fun fetchChatMessages(friendId: String, beforeSeq: Long? = null): Result<ChatMessagesPage> =
        HydraNative.call(
            "social_chat_messages",
            buildJsonObject {
                put("friendId", friendId)
                put("language", preferredLanguage())
                if (beforeSeq != null) put("beforeSeq", beforeSeq)
            },
        ).map { el ->
            val o = el.jsonObject
            val msgs = (o["messages"] as? JsonArray)?.mapNotNull { item ->
                val m = item as? JsonObject ?: return@mapNotNull null
                val replyObj = m["replyTo"] as? JsonObject
                val reply = replyObj?.let { r ->
                    ChatReplyInfo(
                        seq = r["seq"]?.jsonPrimitive?.longOrNull ?: 0L,
                        fromMe = r["fromMe"]?.jsonPrimitive?.booleanOrNull == true,
                        body = r.str("body"),
                        hidden = r["hidden"]?.jsonPrimitive?.booleanOrNull == true,
                    )
                }
                val reactions = (m["reactions"] as? JsonArray)?.mapNotNull { ri ->
                    val r = ri as? JsonObject ?: return@mapNotNull null
                    val emoji = r.str("emoji")
                    if (emoji.isEmpty()) return@mapNotNull null
                    ChatReactionItem(
                        userId = r.str("userId"),
                        fromMe = r["fromMe"]?.jsonPrimitive?.booleanOrNull == true,
                        emoji = emoji,
                    )
                } ?: emptyList()
                val attachments = (m["attachments"] as? JsonArray)?.mapNotNull { ai ->
                    (ai as? JsonObject)?.optStr("url")
                } ?: emptyList()
                ChatMessageItem(
                    seq = m["seq"]?.jsonPrimitive?.longOrNull ?: 0L,
                    senderId = m.str("senderId"),
                    fromMe = m["fromMe"]?.jsonPrimitive?.booleanOrNull == true,
                    body = m.str("body"),
                    hidden = m["hidden"]?.jsonPrimitive?.booleanOrNull == true,
                    clientNonce = m.str("clientNonce"),
                    createdAt = m.str("createdAt"),
                    replyTo = reply,
                    reactions = reactions,
                    attachmentUrls = attachments,
                )
            } ?: emptyList()
            ChatMessagesPage(
                messages = msgs,
                hasMore = o["hasMore"]?.jsonPrimitive?.booleanOrNull == true,
                canSend = o["canSend"]?.jsonPrimitive?.booleanOrNull != false,
                unreadCount = o["unreadCount"]?.jsonPrimitive?.longOrNull ?: 0L,
                isOfficial = o["isOfficial"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }

    suspend fun sendChatMessage(friendId: String, body: String, replyToSeq: Long? = null): Result<Unit> =
        HydraNative.call(
            "social_chat_send",
            buildJsonObject {
                put("friendId", friendId)
                put("body", body)
                if (replyToSeq != null) put("replyToSeq", replyToSeq)
            },
        ).map { Unit }.onFailure { showToast("${it.message}") }

    suspend fun markChatRead(friendId: String, seq: Long) {
        if (seq <= 0L) return
        HydraNative.call(
            "social_chat_mark_read",
            buildJsonObject {
                put("friendId", friendId)
                put("seq", seq)
            },
        ).onSuccess {
            scope.launch { refreshSocial(); refreshChats() }
        }
    }

    suspend fun reactChatMessage(friendId: String, seq: Long, emoji: String?): Result<Unit> =
        HydraNative.call(
            "social_chat_react",
            buildJsonObject {
                put("friendId", friendId)
                put("seq", seq)
                if (!emoji.isNullOrBlank()) put("emoji", emoji)
            },
        ).map { Unit }.onFailure { showToast("${it.message}") }

    fun shutdown() {
        runCatching { HydraNative.nativeShutdown() }
    }

    private fun isOnWifi(): Boolean {
        val ctx = appContext ?: return false
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val isWifiOrEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        return isUnmetered && isWifiOrEth
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: ""

    private fun JsonObject.optStr(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }

    private fun parseGameSummary(o: JsonObject): GameSummary = GameSummary(
        shop = o.str("shop").ifEmpty { "steam" },
        objectId = o.str("objectId"),
        title = o.str("title"),
        description = o.str("description"),
        coverImageUrl = o.optStr("coverImageUrl"),
        libraryImageUrl = o.optStr("libraryImageUrl"),
        libraryHeroImageUrl = o.optStr("libraryHeroImageUrl"),
        logoImageUrl = o.optStr("logoImageUrl"),
        iconUrl = o.optStr("iconUrl"),
        downloadSources = (o["downloadSources"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
    )

    private fun parseGameDetails(o: JsonObject): GameDetails {
        val stats = o["stats"] as? JsonObject
        val dl = o["download"] as? JsonObject
        val installed = dl?.let {
            val base = it.str("downloadPath")
            val folder = it.str("folderName")
            if (base.isNotEmpty() && folder.isNotEmpty()) "$base/$folder" else base.takeIf { p -> p.isNotEmpty() }
        }
        return GameDetails(
            shop = o.str("shop").ifEmpty { "steam" },
            objectId = o.str("objectId"),
            title = o.str("title"),
            shortDescription = o.str("shortDescription"),
            description = o.str("description"),
            releaseDate = o.optStr("releaseDate"),
            developers = (o["developers"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
            publishers = (o["publishers"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
            genres = (o["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
            screenshots = (o["screenshots"] as? JsonArray)?.mapNotNull { item ->
                val so = item as? JsonObject ?: return@mapNotNull null
                val full = so.str("full").ifEmpty { so.str("thumbnail") }
                if (full.isEmpty()) null else ScreenshotItem(so.str("thumbnail").ifEmpty { full }, full)
            } ?: emptyList(),
            iconUrl = o.optStr("iconUrl"),
            coverImageUrl = o.optStr("coverImageUrl"),
            libraryImageUrl = o.optStr("libraryImageUrl"),
            libraryHeroImageUrl = o.optStr("libraryHeroImageUrl"),
            logoImageUrl = o.optStr("logoImageUrl"),
            inLibrary = o["inLibrary"]?.jsonPrimitive?.booleanOrNull == true,
            repacksCount = o["repacksCount"]?.jsonPrimitive?.intOrNull ?: 0,
            downloadSources = (o["downloadSources"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
            playerCount = stats?.get("playerCount")?.jsonPrimitive?.longOrNull,
            downloadCount = stats?.get("downloadCount")?.jsonPrimitive?.longOrNull,
            averageScore = stats?.get("averageScore")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 },
            controllerSupport = o.str("controllerSupport").ifEmpty { "none" },
            supportedLanguages = o.optStr("supportedLanguages"),
            pcRequirements = (o["pcRequirements"] as? JsonObject)?.let {
                PcRequirements(
                    minimum = it.optStr("minimum"),
                    recommended = it.optStr("recommended"),
                )
            } ?: PcRequirements(),
            movies = (o["movies"] as? JsonArray)?.mapNotNull { item ->
                val mo = item as? JsonObject ?: return@mapNotNull null
                val url = mo.str("url")
                if (url.isEmpty()) return@mapNotNull null
                MovieItem(
                    id = mo["id"]?.jsonPrimitive?.longOrNull ?: 0L,
                    name = mo.str("name"),
                    thumbnail = mo.str("thumbnail"),
                    url = url,
                    sdUrl = mo.optStr("sdUrl"),
                )
            } ?: emptyList(),
            installedPath = installed,
            downloadStatus = dl?.optStr("status"),
            executablePath = o.optStr("executablePath"),
            finishedStep = o.optStr("finishedStep"),
            installerPath = o.optStr("installerPath"),
            isNsfw = o["isNsfw"]?.jsonPrimitive?.booleanOrNull == true,
        )
    }

    private fun parseReviewAuthor(o: JsonObject?): ReviewAuthor = ReviewAuthor(
        id = o?.str("id").orEmpty(),
        displayName = o?.str("displayName").orEmpty().ifEmpty { "Hydra User" },
        profileImageUrl = o?.optStr("profileImageUrl"),
    )

    private fun parseTranslations(o: JsonObject): Map<String, String> =
        (o["translations"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
            val s = v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            k to s
        }?.toMap() ?: emptyMap()

    private fun parseReviewReply(o: JsonObject): ReviewReply = ReviewReply(
        id = o.str("id"),
        text = o.str("text"),
        createdAt = o.str("createdAt"),
        upvotes = o["upvotes"]?.jsonPrimitive?.longOrNull ?: 0L,
        downvotes = o["downvotes"]?.jsonPrimitive?.longOrNull ?: 0L,
        hasUpvoted = o["hasUpvoted"]?.jsonPrimitive?.booleanOrNull == true,
        hasDownvoted = o["hasDownvoted"]?.jsonPrimitive?.booleanOrNull == true,
        user = parseReviewAuthor(o["user"] as? JsonObject),
        translations = parseTranslations(o),
        detectedLanguage = o.optStr("detectedLanguage"),
    )

    private fun parseGameReview(o: JsonObject): GameReview = GameReview(
        id = o.str("id"),
        text = o.str("text"),
        score = o["score"]?.jsonPrimitive?.intOrNull ?: 0,
        createdAt = o.str("createdAt"),
        upvotes = o["upvotes"]?.jsonPrimitive?.longOrNull ?: 0L,
        downvotes = o["downvotes"]?.jsonPrimitive?.longOrNull ?: 0L,
        hasUpvoted = o["hasUpvoted"]?.jsonPrimitive?.booleanOrNull == true,
        hasDownvoted = o["hasDownvoted"]?.jsonPrimitive?.booleanOrNull == true,
        answerCount = o["answerCount"]?.jsonPrimitive?.longOrNull ?: 0L,
        answers = (o["answers"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::parseReviewReply) } ?: emptyList(),
        playTimeInSeconds = o["playTimeInSeconds"]?.jsonPrimitive?.doubleOrNull,
        user = parseReviewAuthor(o["user"] as? JsonObject),
        translations = parseTranslations(o),
        detectedLanguage = o.optStr("detectedLanguage"),
    )

    private fun parseRepack(o: JsonObject): RepackOption = RepackOption(
        id = o.str("id"),
        title = o.str("title"),
        uploadDate = o.str("uploadDate"),
        fileSize = o.str("fileSize").trim(),
        uris = (o["uris"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
        sourceName = o.str("downloadSourceName")
            .ifEmpty { o.str("sourceName") }
            .ifEmpty { o.str("repacker") },
        sourceId = o.str("downloadSourceId"),
        availability = o.str("availability").ifEmpty { "online" },
        isNew = o["isNew"]?.jsonPrimitive?.booleanOrNull == true,
        isLastDownloaded = o["isLastDownloaded"]?.jsonPrimitive?.booleanOrNull == true,
        fileSizeBytes = o["fileSizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
        repackKind = o.str("repackKind").ifEmpty { "unknown" },
        downloaders = (o["downloaders"] as? JsonArray)?.mapNotNull { item ->
            val d = item as? JsonObject ?: return@mapNotNull null
            DownloaderOption(
                id = d["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                name = d.str("name"),
                uri = d.str("uri"),
                parts = (d["parts"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                linked = d["linked"]?.jsonPrimitive?.booleanOrNull == true,
                available = d["available"]?.jsonPrimitive?.booleanOrNull ?: true,
                notConfigured = d["notConfigured"]?.jsonPrimitive?.booleanOrNull == true,
            )
        } ?: emptyList(),
    )

    private fun parseSource(o: JsonObject): DownloadSource = DownloadSource(
        id = o.str("id"),
        name = o.str("name").ifEmpty { o.str("url") },
        url = o.str("url"),
        status = o.str("status").ifEmpty { "UNKNOWN" },
        downloadCount = o["downloadCount"]?.jsonPrimitive?.intOrNull ?: 0,
        fingerprint = o.str("fingerprint"),
    )

    private fun parseDownloadRecord(o: JsonObject): DownloadRecord = DownloadRecord(
        shop = o.str("shop").ifEmpty { "steam" },
        objectId = o.str("objectId"),
        title = o.str("title").ifEmpty { o.str("folderName").ifEmpty { o.str("objectId") } },
        status = o.str("status"),
        progress = o["progress"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        bytesDownloaded = o["bytesDownloaded"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        fileSize = o["fileSize"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        downloadPath = o.str("downloadPath"),
        folderName = o.str("folderName"),
        downloaderId = o["downloader"]?.jsonPrimitive?.intOrNull ?: -1,
        downloaderName = o.str("downloaderName"),
        sourceName = o.str("downloadSourceName"),
        coverImageUrl = o.optStr("coverImageUrl"),
        extracting = o["extracting"]?.jsonPrimitive?.booleanOrNull == true,
        extractionProgress = o["extractionProgress"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        executablePath = o.optStr("executablePath"),
        finishedStep = o.optStr("finishedStep"),
        installerPath = o.optStr("installerPath"),
    )

    private fun parseSeedingEntry(o: JsonObject): SeedingEntry = SeedingEntry(
        gameId = o.str("gameId"),
        folderName = o.str("folderName"),
        fileSize = o["fileSize"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        progress = o["progress"]?.jsonPrimitive?.doubleOrNull ?: 1.0,
        uploadSpeed = o["uploadSpeed"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        numPeers = o["numPeers"]?.jsonPrimitive?.longOrNull ?: 0L,
        numSeeds = o["numSeeds"]?.jsonPrimitive?.longOrNull ?: 0L,
        status = o.str("status"),
    )

    private fun parseLiveProgress(o: JsonObject): LiveProgress = LiveProgress(
        gameId = o.str("gameId"),
        progress = o["progress"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        downloadSpeed = o["downloadSpeed"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        timeRemainingMs = o["timeRemaining"]?.jsonPrimitive?.doubleOrNull ?: -1.0,
        numPeers = o["numPeers"]?.jsonPrimitive?.longOrNull ?: 0L,
        numSeeds = o["numSeeds"]?.jsonPrimitive?.longOrNull ?: 0L,
        isDownloadingMetadata = o["isDownloadingMetadata"]?.jsonPrimitive?.booleanOrNull == true,
        isCheckingFiles = o["isCheckingFiles"]?.jsonPrimitive?.booleanOrNull == true,
        isReconnecting = o["isReconnecting"]?.jsonPrimitive?.booleanOrNull == true,
        bytesDownloaded = o["bytesDownloaded"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        fileSize = o["fileSize"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
        folderName = o.str("folderName"),
        title = o.str("title"),
        downloader = o["downloader"]?.jsonPrimitive?.intOrNull ?: -1,
    )

    private fun parseLibraryGame(o: JsonObject): LibraryGame {
        val dl = o["download"] as? JsonObject
        return LibraryGame(
            id = o.str("id"),
            shop = o.str("shop").ifEmpty { "steam" },
            objectId = o.str("objectId"),
            title = o.str("title"),
            favorite = o["favorite"]?.jsonPrimitive?.booleanOrNull == true,
            isConcealed = o["isConcealed"]?.jsonPrimitive?.booleanOrNull == true,
            coverImageUrl = o.optStr("coverImageUrl") ?: o.optStr("libraryImageUrl"),
            iconUrl = o.optStr("iconUrl"),
            installedPath = o.optStr("installedPath"),
            downloadStatus = dl?.optStr("status"),
            progress = dl?.get("progress")?.jsonPrimitive?.doubleOrNull ?: 0.0,
            fileSize = dl?.get("fileSize")?.jsonPrimitive?.doubleOrNull ?: 0.0,
            playTimeMs = o["playTimeInMilliseconds"]?.jsonPrimitive?.longOrNull ?: 0L,
            lastTimePlayed = o.optStr("lastTimePlayed"),
            createdAt = o.optStr("createdAt"),
            executablePath = o.optStr("executablePath"),
            finishedStep = o.optStr("finishedStep"),
            installerPath = o.optStr("installerPath"),
            newDownloadOptionsCount = o["newDownloadOptionsCount"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }
}
