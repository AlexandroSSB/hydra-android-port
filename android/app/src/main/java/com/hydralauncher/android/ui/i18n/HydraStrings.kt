package com.hydralauncher.android.ui.i18n

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class AppLang(val code: String) {
    EN("en"),
    ES("es"),
}

object HydraLocale {
    @Volatile
    var currentCode: String = resolveLangCode("auto")

    @Volatile
    var current: AppLang = resolveAppLang("auto")

    fun init(context: Context) {
        DesktopLocaleLoader.init(context)
    }

    fun resolveLangCode(pref: String?, locale: Locale = Locale.getDefault()): String {
        val raw = pref?.trim().orEmpty()
        if (raw.isNotEmpty() && !raw.equals("auto", ignoreCase = true)) {
            val norm = raw.replace('_', '-')
            HydraSupportedLanguages.firstOrNull { it.code.equals(norm, ignoreCase = true) }?.let { return it.code }
            val base = norm.substringBefore('-').lowercase(Locale.ROOT)
            HydraSupportedLanguages.firstOrNull { it.code.substringBefore('-').equals(base, ignoreCase = true) }?.let { return it.code }
        }
        val tag = locale.toLanguageTag().replace('_', '-')
        HydraSupportedLanguages.firstOrNull { it.code.equals(tag, ignoreCase = true) }?.let { return it.code }
        val lang = locale.language.lowercase(Locale.ROOT)
        val country = locale.country.uppercase(Locale.ROOT)
        return when {
            lang == "pt" -> if (country == "PT") "pt-PT" else "pt-BR"
            lang == "no" -> "nb"
            lang == "zh" -> "zh"
            else -> HydraSupportedLanguages.firstOrNull {
                it.code.substringBefore('-').equals(lang, ignoreCase = true)
            }?.code ?: "en"
        }
    }

    fun languageInfo(code: String): HydraLanguageInfo =
        HydraSupportedLanguages.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: HydraSupportedLanguages.first()

    fun resolveAppLang(pref: String?, locale: Locale = Locale.getDefault()): AppLang {
        val code = resolveLangCode(pref, locale)
        return if (code.startsWith("es", ignoreCase = true)) AppLang.ES else AppLang.EN
    }

    fun stringsForCode(code: String = currentCode): HydraStrings =
        DesktopLocaleLoader.stringsFor(code)

    fun strings(lang: AppLang = current): HydraStrings =
        if (lang == AppLang.ES && currentCode.startsWith("es", ignoreCase = true)) SpanishStrings
        else stringsForCode(currentCode)
}

val LocalStrings = staticCompositionLocalOf<HydraStrings> { EnglishStrings }

val S: HydraStrings
    @Composable
    @ReadOnlyComposable
    get() = LocalStrings.current

interface HydraStrings {

    val lang: AppLang
    val langCode: String get() = lang.code

    fun dt(key: String, fallbackEn: String, fallbackEs: String = fallbackEn): String =
        if (lang == AppLang.ES) fallbackEs else fallbackEn

    // Tabs & Navigation
    val tabHome: String
    val tabCatalogue: String
    val tabLibrary: String
    val tabDownloads: String
    val tabSources: String
    val tabSocial: String
    val tabSettings: String
    val openInBrowser: String
    val socialFriends: String
    val socialChat: String
    val socialRequests: String
    val socialOnline: String
    val socialOffline: String
    val socialAddFriend: String
    val socialFriendCode: String
    val socialSendRequest: String
    val socialViewProfile: String
    val socialAccept: String
    val socialRefuse: String
    val socialCancelRequest: String
    val socialRemoveFriend: String
    val socialBlockUser: String
    val socialMessage: String
    val socialSearchFriends: String
    val socialNoFriends: String
    val socialNoRequests: String
    val socialNoChats: String
    val socialReceived: String
    val socialSent: String
    val socialPlaying: (String) -> String
    val socialOfficialChannel: String
    val socialTypeMessage: String
    val socialSend: String
    val socialReply: String
    val socialReact: String
    val socialSignInTitle: String
    val socialSignInDesc: String
    val socialReadOnlyChannel: String
    val tabPrefix: String

    // Common Actions & Hints
    val open: String
    val download: String
    val search: String
    val select: String
    val close: String
    val back: String
    val backB: String
    val cancel: String
    val cancelB: String
    val retry: String
    val reload: String
    val clear: String
    val remove: String
    val delete: String
    val confirm: String
    val allow: String
    val pause: String
    val resume: String
    val pauseResume: String
    val options: String
    val actions: String
    val action: String
    val scroll: String
    val tabs: String
    val rail: String
    val sortFilter: String
    val section: String
    val editToggle: String
    val syncAll: String
    val sync: String
    val paste: String
    val done: String
    val on: String
    val off: String
    val free: String
    val unlimited: String
    val all: String
    val none: String

    // Home
    val loadingCatalogue: String
    val couldNotReachApi: String
    val failedLoadCatalogue: String
    val grantStorageTitle: String
    val grantStorageDesc: String
    val featuredBadge: String
    val hotNow: String
    val weeklyTop: String
    val browseAll: String
    val topGamesWeek: String
    val gamesToBeat: String
    val cardHintWithSources: String
    val cardHintNoSources: String
    val heroHintSuffix: String

    // Catalogue
    val sortPopular: String
    val sortNewest: String
    val sortAZ: String
    val sortTopRated: String
    val searchGamesPlaceholder: String
    val nsfwHiddenChip: String
    val nsfwVisibleChip: String
    val clearSearch: String
    val resetFilters: String
    val searchFailedPrefix: String
    val noGamesForQuery: (String) -> String
    val noGamesMatchedFilters: String
    val noGamesLoaded: String
    val sortToast: (String) -> String
    val nsfwToastOn: String
    val nsfwToastOff: String

    // Library
    val libraryTitle: (Int) -> String
    val filterAll: String
    val filterDownloaded: String
    val filterFavorites: String
    val emptyLibrary: String
    val emptyDownloaded: String
    val emptyFavorites: String
    val badgeReady: String
    val badgeSetup: String
    val badgeExtract: String
    val badgePickExe: String
    val libraryCardHint: String
    val removeConfirmTitle: String
    val deleteFilesConfirmTitle: String
    val removeConfirmBody: (String) -> String
    val deleteFilesConfirmBody: (String) -> String
    val confirmRemoveLibrary: String
    val confirmDeleteFiles: String
    val launchInDroidDeck: String
    val installRepackSetup: String
    val selectExecutableExe: String
    val extractArchive: String
    val openGameDetails: String
    val downloadOptions: String
    val addToFavorites: String
    val removeFromFavorites: String
    val removeFromLibrary: String
    val deleteGameFiles: String

    // Downloads
    val downloadsTitle: String
    val limitPrefix: String
    val activeDownloading: String
    val queueTitle: (Int) -> String
    val pausedTitle: (Int) -> String
    val seedingTitle: (Int) -> String
    val completedTitle: (Int) -> String
    val noDownloadsTitle: String
    val noDownloadsDesc: String
    val metadataStatus: String
    val checkingFilesStatus: String
    val reconnectingStatus: String
    val extractingStatus: String
    val peersSeedsFmt: (Long, Long) -> String
    val moveUp: String
    val moveDown: String
    val cancelDownloadTitle: String
    val cancelDownloadBody: (String) -> String
    val keepDownloading: String
    val confirmCancelDownload: String
    val removeDownloadTitle: String
    val removeDownloadBody: (String) -> String
    val removeKeepFiles: String
    val removeDeleteFiles: String
    val downloadOptionsTitle: String
    val installSetupBtn: String
    val extractBtn: String
    val openZArchiverBtn: String
    val selectExeBtn: String
    val stopSeeding: String

    // Sources
    val downloadSourcesTitle: String
    val addSource: String
    val defaultDownloadProvider: String
    val sourcesStatsFmt: (Int, Int, Int) -> String
    val noSourcesTitle: String
    val noSourcesDesc: String
    val pin: String
    val pinned: String
    val hide: String
    val hidden: String
    val enable: String
    val addSourceModalTitle: String
    val sourceUrlPlaceholder: String
    val addAndSync: String
    val adding: String
    val removeSourceTitle: String
    val removeSourceBody: (String) -> String
    val downloadsCountFmt: (Int) -> String
    val autoDebridFirst: String
    val sourceMatched: String
    val sourcePending: String
    val sourceError: String

    // Settings
    val secGeneral: String
    val secDebrid: String
    val secDroidDeck: String
    val secAccount: String
    val secLogs: String
    val downloadFolder: String
    val browseFolder: String
    val allFilesPermission: String
    val downloadsAndBehavior: String
    val preferredInDownloadModal: String
    val maxDownloadSpeed: String
    val dpadOrAHint: String
    val languageLabel: String
    val showNsfwCatalogue: String
    val autoExtractArchives: String
    val deleteArchivesAfterExtract: String
    val seedAfterDownload: String
    val wifiOnlyDownloads: String
    val disableBatteryOptimization: String
    val connectedSuffix: String
    val apiTokenSaved: String
    val replaceApiToken: String
    val pasteOrTypeToken: String
    val connectAndTest: String
    val testing: String
    val disconnect: String
    val disconnectProviderTitle: (String) -> String
    val disconnectProviderBody: (String) -> String
    val confirmDisconnect: String
    val droidDeckAndRunners: String
    val detectedPrefix: String
    val droidDeckNotDetected: String
    val droidDeckGuideFmt: (String, Int, String) -> String
    val openDroidDeck: String
    val scanGames: String
    val scanning: String
    val installedGamesFolder: String
    val aLaunch: String
    val aCopy: String
    val exesFoundFmt: (Int) -> String
    val hydraCloudAccount: String
    val signedInAs: (String) -> String
    val signOut: String
    val signInOptionalDesc: String
    val signIn: String
    val copyLogs: String
    val chooseFolderTitle: String
    val newFolderPlaceholder: String
    val createFolder: String
    val useThisFolder: String
    val parentFolder: String
    val noSubfolders: String
    val signInWebViewTitle: String

    // Game Details & Download Options Modal
    val nsfwWarningTitle: String
    val nsfwWarningBody: (String) -> String
    val showAnyway: String
    val goBack: String
    val inLibrary: String
    val addToLibrary: String
    val removeFromLibraryConfirm: (String) -> String
    val changeExe: String
    val boundPrefix: String
    val droidDeckFolderTitle: String
    val detectedExesHint: String
    val aBind: String
    val aboutGame: String
    val screenshots: String
    val developerLabel: String
    val publisherLabel: String
    val downloadSettingsTitle: String
    val selectFilesTitle: String
    val defaultPrefix: String
    val sortDateNewest: String
    val sortSizeLarge: String
    val sortSizeSmall: String
    val filterLinkedDebrid: String
    val filterHosters: String
    val filterSourcesPlaceholder: String
    val noRepacksTitle: String
    val noRepacksDesc: String
    val badgeNew: String
    val badgeLast: String
    val badgeSetupRepack: String
    val badgePortable: String
    val aChoose: String
    val providerDownloaderLabel: String
    val setDefault: String
    val badgeDefault: String
    val badgeNotLinked: String
    val loadingFilesOn: (String) -> String
    val selectFilesOn: (String) -> String
    val destinationFolder: String
    val switchFolder: String
    val needsApproxFmt: (String) -> String
    val notEnoughDiskSpaceShort: String
    val notEnoughSpaceFooter: (String, String) -> String
    val autoExtractCheck: String
    val deleteArchivesCheck: String
    val addToQueue: String
    val downloadNow: String
    val startDownload: String
    val starting: String
    val filesSelectedSummary: (Int, Int, String, String) -> String
    val skipOptional: String
    val selectFilesFirst: String
    val startSelected: String
    val queueSelected: String
    val partsSuffix: (Int) -> String

    // Installer & Executable Picker Overlays
    val selectGameExeTitle: String
    val currentlyBoundPrefix: String
    val detectedTab: (Int) -> String
    val browseFoldersTab: String
    val gamesFolderBtn: String
    val clearBinding: String
    val scanningForExes: String
    val noExesAutoFound: String
    val browseStorage: String
    val useThisFolderFindExe: String
    val installRepackTitle: String
    val deleteRepackFilesTitle: String
    val inspectingInstaller: String
    val deleteRepackConfirmBody: (String, String, String) -> String
    val confirmDeleteRepackFiles: String
    val installerPrefix: String
    val installerStatsFmt: (String, Int, String) -> String
    val lowSpaceWarning: (String) -> String
    val installTargetFolderPrefix: String
    val repackTipDirect: (String) -> String
    val repackTipDesktop: (String) -> String
    val runSetupOneTap: String
    val openDroidDeckForSetup: String
    val openInRunner: (String) -> String
    val openFolderZArchiver: String
    val scanningInstalledGame: String
    val installedScanExe: String
    val selectInstalledFolderExe: String
    val cleanUpRepackFiles: (String) -> String
    val typeFitGirl: String
    val typeDodi: String
    val typeInno: String
    val typeNsis: String
    val typeWinInstaller: String

    // Common Toasts / Status
    val toastNoPlayableExeInFolder: String
    val toastFoundAndBound: (String) -> String
    val toastNoInstalledExeYet: String
    val toastDroidDeckNotInstalled: String
    val toastLaunchingInDroidDeck: String
    val toastClipboardEmpty: String
    val toastPasted: String
    val toastEnterTokenFirst: String
    val toastInstallFolderUpdated: String
    val toastDownloadsSetTo: (String) -> String
    val toastScannedFolders: (Int) -> String
    val toastSpeedLimitSet: (String) -> String
    val toastDefaultProviderSet: (String) -> String
    val toastLanguageSet: (String) -> String
    val toastCopied: (String) -> String
    val toastLogsCopied: String
    val toastLogsCleared: String
    val toastNotConfigured: (String) -> String
    val toastSingleArchiveOnly: (String) -> String
    val toastFolderCreated: (String) -> String
    val toastCouldNotCreateFolder: String

    fun localizeGenre(raw: String): String {
        if (lang == AppLang.EN) return raw
        return when (raw.lowercase(Locale.ROOT)) {
            "action" -> "Acción"
            "adventure" -> "Aventura"
            "strategy" -> "Estrategia"
            "simulation" -> "Simulación"
            "sports" -> "Deportes"
            "racing" -> "Carreras"
            "horror" -> "Terror"
            "platform" -> "Plataformas"
            "puzzle" -> "Puzles"
            "fighting" -> "Lucha"
            "stealth" -> "Sigilo"
            "visual novel" -> "Novela visual"
            "role-playing" -> "Rol"
            "early access" -> "Acceso anticipado"
            "massively multiplayer" -> "Multijugador masivo"
            "board game" -> "Juegos de mesa"
            "card game" -> "Cartas"
            "music" -> "Música"
            "party" -> "Fiesta"
            "flight simulator" -> "Simulador de vuelo"
            "life simulation" -> "Simulación de vida"
            "vehicle simulation" -> "Simulación de vehículos"
            "violent" -> "Violento"
            "sexual content" -> "Contenido sexual"
            "nudity" -> "Desnudos"
            "education" -> "Educación"
            "utilities" -> "Utilidades"
            else -> raw
        }
    }

    fun localizeInstallerType(raw: String): String = when (raw) {
        "FitGirl Repack" -> typeFitGirl
        "DODI Repack" -> typeDodi
        "Inno Setup" -> typeInno
        "NSIS Installer" -> typeNsis
        "Windows Installer" -> typeWinInstaller
        else -> raw
    }

    fun localizeSourceStatus(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
        "matched" -> sourceMatched
        "pending" -> sourcePending
        "error" -> sourceError
        else -> raw.uppercase(Locale.ROOT)
    }
}

object EnglishStrings : HydraStrings {

    override val lang = AppLang.EN

    override val tabHome = "Home"
    override val tabCatalogue = "Catalogue"
    override val tabLibrary = "Library"
    override val tabDownloads = "Downloads"
    override val tabSources = "Sources"
    override val tabSocial = "Social"
    override val tabSettings = "Settings"
    override val openInBrowser = "Open in Browser"
    override val socialFriends = "Friends"
    override val socialChat = "Chat"
    override val socialRequests = "Requests"
    override val socialOnline = "Online"
    override val socialOffline = "Offline"
    override val socialAddFriend = "Add Friend"
    override val socialFriendCode = "Friend Code"
    override val socialSendRequest = "Send Request"
    override val socialViewProfile = "View Profile"
    override val socialAccept = "Accept"
    override val socialRefuse = "Refuse"
    override val socialCancelRequest = "Cancel"
    override val socialRemoveFriend = "Remove Friend"
    override val socialBlockUser = "Block"
    override val socialMessage = "Message"
    override val socialSearchFriends = "Search friends..."
    override val socialNoFriends = "No friends yet — add friends with their 8-character Friend Code."
    override val socialNoRequests = "No pending friend requests."
    override val socialNoChats = "No conversations yet. Start a chat from your Friends list."
    override val socialReceived = "Received"
    override val socialSent = "Sent"
    override val socialPlaying: (String) -> String = { g -> "Playing $g" }
    override val socialOfficialChannel = "Official Hydra Announcements"
    override val socialTypeMessage = "Type a message..."
    override val socialSend = "Send"
    override val socialReply = "Reply"
    override val socialReact = "React"
    override val socialSignInTitle = "Connect with Hydra Social"
    override val socialSignInDesc = "Sign in to Hydra Cloud to see online friends, send messages, manage friend requests, view profiles, and sync your library."
    override val socialReadOnlyChannel = "Read-only official channel"
    override val tabPrefix = "Tab:"

    override val open = "Open"
    override val download = "Download"
    override val search = "Search"
    override val select = "Select"
    override val close = "Close"
    override val back = "Back"
    override val backB = "Back (B)"
    override val cancel = "Cancel"
    override val cancelB = "Cancel (B)"
    override val retry = "Retry"
    override val reload = "Reload"
    override val clear = "Clear"
    override val remove = "Remove"
    override val delete = "Delete"
    override val confirm = "Confirm"
    override val allow = "Allow"
    override val pause = "Pause"
    override val resume = "Resume"
    override val pauseResume = "Pause/Resume"
    override val options = "Options"
    override val actions = "Actions"
    override val action = "Action"
    override val scroll = "Scroll"
    override val tabs = "Tabs"
    override val rail = "Rail"
    override val sortFilter = "Sort/Filter"
    override val section = "Section"
    override val editToggle = "Edit/Toggle"
    override val syncAll = "Sync All"
    override val sync = "Sync"
    override val paste = "Paste"
    override val done = "Done"
    override val on = "ON"
    override val off = "OFF"
    override val free = "free"
    override val unlimited = "Unlimited"
    override val all = "All"
    override val none = "None"

    override val loadingCatalogue = "Loading Hydra catalogue..."
    override val couldNotReachApi = "Could not reach Hydra API"
    override val failedLoadCatalogue = "Failed to load catalogue"
    override val grantStorageTitle = "Grant Storage Access"
    override val grantStorageDesc = "Needed to download and manage games in shared storage for DroidDeck."
    override val featuredBadge = "FEATURED"
    override val hotNow = "Hot now"
    override val weeklyTop = "Weekly top"
    override val browseAll = "Browse all"
    override val topGamesWeek = "Top games of the week"
    override val gamesToBeat = "Games to beat"
    override val cardHintWithSources = "A Open  •  X Download"
    override val cardHintNoSources = "A Open details"
    override val heroHintSuffix = "A Open  •  X Download"

    override val sortPopular = "Popular"
    override val sortNewest = "Newest"
    override val sortAZ = "A-Z"
    override val sortTopRated = "Top Rated"
    override val searchGamesPlaceholder = "Search games (Y)..."
    override val nsfwHiddenChip = "NSFW: Off"
    override val nsfwVisibleChip = "NSFW: On"
    override val clearSearch = "Clear Search"
    override val resetFilters = "Reset Filters"
    override val searchFailedPrefix = "Search failed:"
    override val noGamesForQuery: (String) -> String = { q -> "No games found for \"$q\"." }
    override val noGamesMatchedFilters = "No games matched your active filters."
    override val noGamesLoaded = "No games loaded."
    override val sortToast: (String) -> String = { label -> "Sort: $label" }
    override val nsfwToastOn = "NSFW games in catalogue: ON"
    override val nsfwToastOff = "NSFW games in catalogue: OFF"

    override val libraryTitle: (Int) -> String = { n -> "Library ($n)" }
    override val filterAll = "All"
    override val filterDownloaded = "Downloaded"
    override val filterFavorites = "Favorites"
    override val emptyLibrary = "Your library is empty. Add games from the Catalogue."
    override val emptyDownloaded = "No downloaded games yet."
    override val emptyFavorites = "No favorite games yet."
    override val badgeReady = "READY"
    override val badgeSetup = "SETUP"
    override val badgeExtract = "EXTRACT"
    override val badgePickExe = "PICK .EXE"
    override val libraryCardHint = "A Open  •  Y Actions  •  X Download"
    override val removeConfirmTitle = "Remove from Library?"
    override val deleteFilesConfirmTitle = "Delete Game Files?"
    override val removeConfirmBody: (String) -> String = { t -> "Remove \"$t\" from your library? Downloaded files on disk will be kept." }
    override val deleteFilesConfirmBody: (String) -> String = { t -> "Permanently delete downloaded files for \"$t\" and remove from library?" }
    override val confirmRemoveLibrary = "Confirm Remove"
    override val confirmDeleteFiles = "Confirm Delete Files"
    override val launchInDroidDeck = "Launch in DroidDeck"
    override val installRepackSetup = "Install Repack (setup.exe)"
    override val selectExecutableExe = "Select Executable (.exe)"
    override val extractArchive = "Extract Archive"
    override val openGameDetails = "Open Game Details"
    override val downloadOptions = "Download Options"
    override val addToFavorites = "Add to Favorites"
    override val removeFromFavorites = "Remove from Favorites"
    override val removeFromLibrary = "Remove from Library"
    override val deleteGameFiles = "Delete Game Files..."

    override val downloadsTitle = "Downloads"
    override val limitPrefix = "Limit:"
    override val activeDownloading = "Downloading"
    override val queueTitle: (Int) -> String = { n -> "Queue ($n)" }
    override val pausedTitle: (Int) -> String = { n -> "Paused ($n)" }
    override val seedingTitle: (Int) -> String = { n -> "Seeding ($n)" }
    override val completedTitle: (Int) -> String = { n -> "Completed ($n)" }
    override val noDownloadsTitle = "No downloads yet"
    override val noDownloadsDesc = "Pick a game from Home or Catalogue and choose a source."
    override val metadataStatus = "Fetching metadata..."
    override val checkingFilesStatus = "Checking files..."
    override val reconnectingStatus = "Reconnecting..."
    override val extractingStatus = "Extracting..."
    override val peersSeedsFmt: (Long, Long) -> String = { peers, seeds -> "$peers peers • $seeds seeds" }
    override val moveUp = "Up"
    override val moveDown = "Down"
    override val cancelDownloadTitle = "Cancel Download?"
    override val cancelDownloadBody: (String) -> String = { t -> "Stop downloading \"$t\" and discard partial files?" }
    override val keepDownloading = "Keep Downloading"
    override val confirmCancelDownload = "Cancel Download"
    override val removeDownloadTitle = "Remove Download?"
    override val removeDownloadBody: (String) -> String = { t -> "Choose whether to keep or delete downloaded files for \"$t\"." }
    override val removeKeepFiles = "Remove (Keep Files)"
    override val removeDeleteFiles = "Remove & Delete Files"
    override val downloadOptionsTitle = "Download Options"
    override val installSetupBtn = "Install (setup.exe)"
    override val extractBtn = "Extract"
    override val openZArchiverBtn = "ZArchiver"
    override val selectExeBtn = "Select .exe"
    override val stopSeeding = "Stop Seeding"

    override val downloadSourcesTitle = "Download Sources"
    override val addSource = "+ Add Source"
    override val defaultDownloadProvider = "Default Download Provider"
    override val sourcesStatsFmt: (Int, Int, Int) -> String = { active, total, dls -> "$active/$total source(s) active  •  $dls downloads" }
    override val noSourcesTitle = "No download sources added"
    override val noSourcesDesc = "Add a Hydra JSON source URL or local file:// JSON to browse downloads."
    override val pin = "Pin"
    override val pinned = "Pinned"
    override val hide = "Hide"
    override val hidden = "Hidden"
    override val enable = "Enable"
    override val addSourceModalTitle = "Add Download Source"
    override val sourceUrlPlaceholder = "https://... or file:///sdcard/..."
    override val addAndSync = "Add & Sync"
    override val adding = "Adding..."
    override val removeSourceTitle = "Remove Source?"
    override val removeSourceBody: (String) -> String = { n -> "Remove \"$n\" from your download sources?" }
    override val downloadsCountFmt: (Int) -> String = { n -> "$n downloads" }
    override val autoDebridFirst = "Auto (Debrid First)"
    override val sourceMatched = "MATCHED"
    override val sourcePending = "PENDING"
    override val sourceError = "ERROR"

    override val secGeneral = "General"
    override val secDebrid = "Debrid"
    override val secDroidDeck = "DroidDeck"
    override val secAccount = "Account"
    override val secLogs = "Logs"
    override val downloadFolder = "Download Folder"
    override val browseFolder = "Browse Folder..."
    override val allFilesPermission = "All Files Permission"
    override val downloadsAndBehavior = "Downloads & Behavior"
    override val preferredInDownloadModal = "Preferred option in Download modal"
    override val maxDownloadSpeed = "Max Download Speed"
    override val dpadOrAHint = "D-pad / Stick Left-Right or A"
    override val languageLabel = "Language"
    override val showNsfwCatalogue = "Show NSFW games in Catalogue"
    override val autoExtractArchives = "Auto-extract ZIP / 7z archives"
    override val deleteArchivesAfterExtract = "Delete archives after extraction"
    override val seedAfterDownload = "Seed torrents after download"
    override val wifiOnlyDownloads = "Wi-Fi only downloads"
    override val disableBatteryOptimization = "Disable Battery Optimization"
    override val connectedSuffix = "Connected"
    override val apiTokenSaved = "API token saved in Hydra preferences."
    override val replaceApiToken = "Replace API token"
    override val pasteOrTypeToken = "Paste or type API token"
    override val connectAndTest = "Connect & Test"
    override val testing = "Testing..."
    override val disconnect = "Disconnect"
    override val disconnectProviderTitle: (String) -> String = { n -> "Disconnect $n?" }
    override val disconnectProviderBody: (String) -> String = { n -> "Clear saved $n API token from Hydra?" }
    override val confirmDisconnect = "Disconnect"
    override val droidDeckAndRunners = "DroidDeck & Windows Runners"
    override val detectedPrefix = "Detected:"
    override val droidDeckNotDetected = "DroidDeck not detected on this device"
    override val droidDeckGuideFmt: (String, Int, String) -> String = { installPath, count, dlPath ->
        "Install folder: $installPath ($count game folder(s) found)\n" +
            "1. Download games/repacks to $dlPath.\n" +
            "2. Install repacks (setup.exe) into $installPath/<GameName>.\n" +
            "3. Playable .exe games open directly in DroidDeck via FileProvider."
    }
    override val openDroidDeck = "Open DroidDeck"
    override val scanGames = "Scan Games"
    override val scanning = "Scanning..."
    override val installedGamesFolder = "Installed Games Folder (After setup.exe)"
    override val aLaunch = "A Launch"
    override val aCopy = "A Copy"
    override val exesFoundFmt: (Int) -> String = { n -> "$n .exe found" }
    override val hydraCloudAccount = "Hydra Cloud Account"
    override val signedInAs: (String) -> String = { u -> "Signed in as $u" }
    override val signOut = "Sign Out"
    override val signInOptionalDesc = "Optional: sign in to sync your Hydra Cloud library."
    override val signIn = "Sign In"
    override val copyLogs = "Copy Logs"
    override val chooseFolderTitle = "Choose Folder"
    override val newFolderPlaceholder = "New folder name"
    override val createFolder = "Create"
    override val useThisFolder = "Use This Folder"
    override val parentFolder = ".. (Parent folder)"
    override val noSubfolders = "No subfolders here."
    override val signInWebViewTitle = "Sign in to Hydra Cloud"

    override val nsfwWarningTitle = "NSFW Content Warning"
    override val nsfwWarningBody: (String) -> String = { t -> "\"$t\" is flagged as Adult Only (18+) content. Show this game page?" }
    override val showAnyway = "Show Anyway"
    override val goBack = "Go Back"
    override val inLibrary = "In Library"
    override val addToLibrary = "Add to Library"
    override val removeFromLibraryConfirm: (String) -> String = { t -> "Remove \"$t\" from your library?" }
    override val changeExe = "Change .exe"
    override val boundPrefix = "BOUND:"
    override val droidDeckFolderTitle = "DroidDeck Folder"
    override val detectedExesHint = "Detected .exe files (A binds for DroidDeck):"
    override val aBind = "A Bind"
    override val aboutGame = "About"
    override val screenshots = "Screenshots"
    override val developerLabel = "Developer"
    override val publisherLabel = "Publisher"
    override val downloadSettingsTitle = "Download Settings"
    override val selectFilesTitle = "Select Files to Download"
    override val defaultPrefix = "Default:"
    override val sortDateNewest = "Sort: Newest"
    override val sortSizeLarge = "Sort: Largest"
    override val sortSizeSmall = "Sort: Smallest"
    override val filterLinkedDebrid = "Linked Debrid"
    override val filterHosters = "Hosters"
    override val filterSourcesPlaceholder = "Filter releases..."
    override val noRepacksTitle = "No download sources matched"
    override val noRepacksDesc = "Add or sync a JSON source in Sources to see available releases."
    override val badgeNew = "NEW"
    override val badgeLast = "LAST"
    override val badgeSetupRepack = "SETUP REPACK"
    override val badgePortable = "PORTABLE"
    override val aChoose = "A Choose →"
    override val providerDownloaderLabel = "Provider / Downloader"
    override val setDefault = "Set Default"
    override val badgeDefault = "DEFAULT"
    override val badgeNotLinked = "Not Linked"
    override val loadingFilesOn: (String) -> String = { n -> "Loading files on $n..." }
    override val selectFilesOn: (String) -> String = { n -> "Select Files to Download ($n)" }
    override val destinationFolder = "Destination Folder"
    override val switchFolder = "Switch Folder"
    override val needsApproxFmt: (String) -> String = { sz -> "Needs ~$sz" }
    override val notEnoughDiskSpaceShort = "Not enough disk space in selected folder."
    override val notEnoughSpaceFooter: (String, String) -> String = { need, freeStr -> "Not enough space: needs $need, $freeStr free" }
    override val autoExtractCheck = "Automatically extract downloaded archives"
    override val deleteArchivesCheck = "Delete archive files after extraction"
    override val addToQueue = "Add to Queue"
    override val downloadNow = "Download Now"
    override val startDownload = "Start Download"
    override val starting = "Starting..."
    override val filesSelectedSummary: (Int, Int, String, String) -> String = { sel, tot, selSz, freeStr -> "$sel/$tot selected  •  $selSz  /  $freeStr free" }
    override val skipOptional = "Skip Optional"
    override val selectFilesFirst = "Select files first"
    override val startSelected = "Start Selected"
    override val queueSelected = "Queue Selected"
    override val partsSuffix: (Int) -> String = { n -> "($n parts)" }

    override val selectGameExeTitle = "Select Game Executable (.exe)"
    override val currentlyBoundPrefix = "Currently bound:"
    override val detectedTab: (Int) -> String = { n -> "Detected ($n)" }
    override val browseFoldersTab = "Browse Folders"
    override val gamesFolderBtn = "Games Folder"
    override val clearBinding = "Clear Binding"
    override val scanningForExes = "Scanning for .exe files..."
    override val noExesAutoFound = "No game executables found automatically."
    override val browseStorage = "Browse Storage"
    override val useThisFolderFindExe = "Use This Folder (Find .exe)"
    override val installRepackTitle = "Install Repack"
    override val deleteRepackFilesTitle = "Delete Repack Installer Files?"
    override val inspectingInstaller = "Inspecting installer files..."
    override val deleteRepackConfirmBody: (String, String, String) -> String = { sz, dlDir, exe ->
        "Permanently deletes $sz from:\n$dlDir\n\nYour installed game at:\n$exe\nwill NOT be touched."
    }
    override val confirmDeleteRepackFiles = "Confirm Delete Repack Files"
    override val installerPrefix = "Installer:"
    override val installerStatsFmt: (String, Int, String) -> String = { sz, bins, freeStr -> "Size: $sz  •  $bins .bin/.arc file(s)  •  Free: $freeStr" }
    override val lowSpaceWarning: (String) -> String = { need -> "Low free space — repacks typically need ~2x size ($need) while installing." }
    override val installTargetFolderPrefix = "Install target folder:"
    override val repackTipDirect: (String) -> String = { root -> "Direct 1-tap mode active: DroidDeck runs setup.exe with destination auto-filled to $root/<GameName>." }
    override val repackTipDesktop: (String) -> String = { root -> "Tip: Install to $root/<GameName> so DroidDeck & Hydra find it automatically. On Android, PC pre-install + copy is also faster for large FitGirl repacks." }
    override val runSetupOneTap = "Run setup.exe in DroidDeck (1-Tap)"
    override val openDroidDeckForSetup = "Open DroidDeck to Run setup.exe"
    override val openInRunner: (String) -> String = { label -> "Open in $label" }
    override val openFolderZArchiver = "Open Folder in ZArchiver / Files"
    override val scanningInstalledGame = "Scanning for installed game..."
    override val installedScanExe = "I Installed It — Scan for Game .exe"
    override val selectInstalledFolderExe = "Select Installed Folder & .exe"
    override val cleanUpRepackFiles: (String) -> String = { sz -> "Clean Up Repack Files ($sz)..." }
    override val typeFitGirl = "FitGirl Repack"
    override val typeDodi = "DODI Repack"
    override val typeInno = "Inno Setup"
    override val typeNsis = "NSIS Installer"
    override val typeWinInstaller = "Windows Installer"

    override val toastNoPlayableExeInFolder = "No playable .exe found in this folder"
    override val toastFoundAndBound: (String) -> String = { name -> "Found & bound: $name" }
    override val toastNoInstalledExeYet = "No installed .exe found yet — pick manually"
    override val toastDroidDeckNotInstalled = "DroidDeck is not installed"
    override val toastLaunchingInDroidDeck = "Launching in DroidDeck..."
    override val toastClipboardEmpty = "Clipboard empty"
    override val toastPasted = "Pasted"
    override val toastEnterTokenFirst = "Paste or enter an API token first"
    override val toastInstallFolderUpdated = "Install folder updated"
    override val toastDownloadsSetTo: (String) -> String = { p -> "Downloads set to $p" }
    override val toastScannedFolders: (Int) -> String = { n -> "Scanned $n folder(s)" }
    override val toastSpeedLimitSet: (String) -> String = { v -> "Speed limit: $v" }
    override val toastDefaultProviderSet: (String) -> String = { v -> "Default provider: $v" }
    override val toastLanguageSet: (String) -> String = { v -> "Language: $v" }
    override val toastCopied: (String) -> String = { v -> "Copied: $v" }
    override val toastLogsCopied = "Logs copied"
    override val toastLogsCleared = "Logs cleared"
    override val toastNotConfigured: (String) -> String = { n -> "Configure $n API token in Settings > Debrid" }
    override val toastSingleArchiveOnly: (String) -> String = { n -> "$n serves this torrent as a single archive" }
    override val toastFolderCreated: (String) -> String = { n -> "Created $n" }
    override val toastCouldNotCreateFolder = "Could not create folder"
}

object SpanishStrings : HydraStrings {

    override val lang = AppLang.ES

    override val tabHome = "Inicio"
    override val tabCatalogue = "Catálogo"
    override val tabLibrary = "Biblioteca"
    override val tabDownloads = "Descargas"
    override val tabSources = "Fuentes"
    override val tabSocial = "Social"
    override val tabSettings = "Ajustes"
    override val openInBrowser = "Abrir en navegador"
    override val socialFriends = "Amigos"
    override val socialChat = "Chat"
    override val socialRequests = "Solicitudes"
    override val socialOnline = "En línea"
    override val socialOffline = "Desconectados"
    override val socialAddFriend = "Añadir amigo"
    override val socialFriendCode = "Código de amigo"
    override val socialSendRequest = "Enviar solicitud"
    override val socialViewProfile = "Ver perfil"
    override val socialAccept = "Aceptar"
    override val socialRefuse = "Rechazar"
    override val socialCancelRequest = "Cancelar"
    override val socialRemoveFriend = "Eliminar amigo"
    override val socialBlockUser = "Bloquear"
    override val socialMessage = "Mensaje"
    override val socialSearchFriends = "Buscar amigos..."
    override val socialNoFriends = "Sin amigos todavía — añade amigos con su código de 8 caracteres."
    override val socialNoRequests = "No hay solicitudes de amistad pendientes."
    override val socialNoChats = "Sin conversaciones todavía. Inicia un chat desde tu lista de amigos."
    override val socialReceived = "Recibidas"
    override val socialSent = "Enviadas"
    override val socialPlaying: (String) -> String = { g -> "Jugando a $g" }
    override val socialOfficialChannel = "Anuncios oficiales de Hydra"
    override val socialTypeMessage = "Escribe un mensaje..."
    override val socialSend = "Enviar"
    override val socialReply = "Responder"
    override val socialReact = "Reaccionar"
    override val socialSignInTitle = "Conecta con Hydra Social"
    override val socialSignInDesc = "Inicia sesión en Hydra Cloud para ver amigos en línea, enviar mensajes, gestionar solicitudes, ver perfiles y sincronizar tu biblioteca."
    override val socialReadOnlyChannel = "Canal oficial de solo lectura"
    override val tabPrefix = "Pestaña:"

    override val open = "Abrir"
    override val download = "Descargar"
    override val search = "Buscar"
    override val select = "Seleccionar"
    override val close = "Cerrar"
    override val back = "Atrás"
    override val backB = "Atrás (B)"
    override val cancel = "Cancelar"
    override val cancelB = "Cancelar (B)"
    override val retry = "Reintentar"
    override val reload = "Recargar"
    override val clear = "Limpiar"
    override val remove = "Quitar"
    override val delete = "Borrar"
    override val confirm = "Confirmar"
    override val allow = "Permitir"
    override val pause = "Pausar"
    override val resume = "Reanudar"
    override val pauseResume = "Pausar/Reanudar"
    override val options = "Opciones"
    override val actions = "Acciones"
    override val action = "Acción"
    override val scroll = "Desplazar"
    override val tabs = "Pestañas"
    override val rail = "Menú"
    override val sortFilter = "Orden/Filtro"
    override val section = "Sección"
    override val editToggle = "Editar/Alternar"
    override val syncAll = "Sincronizar todo"
    override val sync = "Sincronizar"
    override val paste = "Pegar"
    override val done = "Listo"
    override val on = "Sí"
    override val off = "No"
    override val free = "libres"
    override val unlimited = "Sin límite"
    override val all = "Todos"
    override val none = "Ninguno"

    override val loadingCatalogue = "Cargando el catálogo de Hydra..."
    override val couldNotReachApi = "No se pudo conectar con la API de Hydra"
    override val failedLoadCatalogue = "Error al cargar el catálogo"
    override val grantStorageTitle = "Conceder acceso al almacenamiento"
    override val grantStorageDesc = "Necesario para descargar y gestionar juegos en el almacenamiento compartido para DroidDeck."
    override val featuredBadge = "DESTACADO"
    override val hotNow = "Tendencias"
    override val weeklyTop = "Top semanal"
    override val browseAll = "Explorar todo"
    override val topGamesWeek = "Lo más jugado de la semana"
    override val gamesToBeat = "Juegos recomendados"
    override val cardHintWithSources = "A Abrir  •  X Descargar"
    override val cardHintNoSources = "A Ver detalles"
    override val heroHintSuffix = "A Abrir  •  X Descargar"

    override val sortPopular = "Populares"
    override val sortNewest = "Más recientes"
    override val sortAZ = "A-Z"
    override val sortTopRated = "Mejor valorados"
    override val searchGamesPlaceholder = "Buscar juegos (Y)..."
    override val nsfwHiddenChip = "NSFW: Oculto"
    override val nsfwVisibleChip = "NSFW: Visible"
    override val clearSearch = "Borrar búsqueda"
    override val resetFilters = "Restablecer filtros"
    override val searchFailedPrefix = "Error de búsqueda:"
    override val noGamesForQuery: (String) -> String = { q -> "No se encontraron juegos para \"$q\"." }
    override val noGamesMatchedFilters = "Ningún juego coincide con los filtros activos."
    override val noGamesLoaded = "No se cargaron juegos."
    override val sortToast: (String) -> String = { label -> "Orden: $label" }
    override val nsfwToastOn = "Juegos NSFW en el catálogo: visibles"
    override val nsfwToastOff = "Juegos NSFW en el catálogo: ocultos"

    override val libraryTitle: (Int) -> String = { n -> "Biblioteca ($n)" }
    override val filterAll = "Todos"
    override val filterDownloaded = "Descargados"
    override val filterFavorites = "Favoritos"
    override val emptyLibrary = "Tu biblioteca está vacía. Añade juegos desde el Catálogo."
    override val emptyDownloaded = "Aún no tienes juegos descargados."
    override val emptyFavorites = "Aún no tienes juegos favoritos."
    override val badgeReady = "LISTO"
    override val badgeSetup = "SETUP"
    override val badgeExtract = "EXTRAER"
    override val badgePickExe = "ELEGIR .EXE"
    override val libraryCardHint = "A Abrir  •  Y Acciones  •  X Descargar"
    override val removeConfirmTitle = "¿Quitar de la biblioteca?"
    override val deleteFilesConfirmTitle = "¿Borrar archivos del juego?"
    override val removeConfirmBody: (String) -> String = { t -> "¿Quitar \"$t\" de tu biblioteca? Los archivos descargados se conservarán." }
    override val deleteFilesConfirmBody: (String) -> String = { t -> "¿Borrar permanentemente los archivos de \"$t\" y quitarlo de la biblioteca?" }
    override val confirmRemoveLibrary = "Confirmar eliminación"
    override val confirmDeleteFiles = "Confirmar borrado de archivos"
    override val launchInDroidDeck = "Abrir en DroidDeck"
    override val installRepackSetup = "Instalar repack (setup.exe)"
    override val selectExecutableExe = "Seleccionar ejecutable (.exe)"
    override val extractArchive = "Extraer archivo"
    override val openGameDetails = "Ver detalles del juego"
    override val downloadOptions = "Opciones de descarga"
    override val addToFavorites = "Añadir a favoritos"
    override val removeFromFavorites = "Quitar de favoritos"
    override val removeFromLibrary = "Quitar de la biblioteca"
    override val deleteGameFiles = "Borrar archivos del juego..."

    override val downloadsTitle = "Descargas"
    override val limitPrefix = "Límite:"
    override val activeDownloading = "Descargando"
    override val queueTitle: (Int) -> String = { n -> "En cola ($n)" }
    override val pausedTitle: (Int) -> String = { n -> "En pausa ($n)" }
    override val seedingTitle: (Int) -> String = { n -> "Compartiendo ($n)" }
    override val completedTitle: (Int) -> String = { n -> "Completadas ($n)" }
    override val noDownloadsTitle = "No hay descargas"
    override val noDownloadsDesc = "Elige un juego en Inicio o Catálogo y selecciona una fuente."
    override val metadataStatus = "Obteniendo metadatos..."
    override val checkingFilesStatus = "Comprobando archivos..."
    override val reconnectingStatus = "Reconectando..."
    override val extractingStatus = "Extrayendo..."
    override val peersSeedsFmt: (Long, Long) -> String = { peers, seeds -> "$peers pares • $seeds semillas" }
    override val moveUp = "Subir"
    override val moveDown = "Bajar"
    override val cancelDownloadTitle = "¿Cancelar descarga?"
    override val cancelDownloadBody: (String) -> String = { t -> "¿Detener la descarga de \"$t\" y descartar los archivos parciales?" }
    override val keepDownloading = "Seguir descargando"
    override val confirmCancelDownload = "Cancelar descarga"
    override val removeDownloadTitle = "¿Quitar descarga?"
    override val removeDownloadBody: (String) -> String = { t -> "Elige si quieres conservar o borrar los archivos de \"$t\"." }
    override val removeKeepFiles = "Quitar (conservar archivos)"
    override val removeDeleteFiles = "Quitar y borrar archivos"
    override val downloadOptionsTitle = "Opciones de descarga"
    override val installSetupBtn = "Instalar (setup.exe)"
    override val extractBtn = "Extraer"
    override val openZArchiverBtn = "ZArchiver"
    override val selectExeBtn = "Elegir .exe"
    override val stopSeeding = "Dejar de compartir"

    override val downloadSourcesTitle = "Fuentes de descarga"
    override val addSource = "+ Añadir fuente"
    override val defaultDownloadProvider = "Proveedor de descarga predeterminado"
    override val sourcesStatsFmt: (Int, Int, Int) -> String = { active, total, dls -> "$active/$total fuente(s) activa(s)  •  $dls descargas" }
    override val noSourcesTitle = "No hay fuentes añadidas"
    override val noSourcesDesc = "Añade una URL JSON de Hydra o un archivo local file:// para ver descargas."
    override val pin = "Fijar"
    override val pinned = "Fijada"
    override val hide = "Ocultar"
    override val hidden = "Oculta"
    override val enable = "Activar"
    override val addSourceModalTitle = "Añadir fuente de descarga"
    override val sourceUrlPlaceholder = "https://... o file:///sdcard/..."
    override val addAndSync = "Añadir y sincronizar"
    override val adding = "Añadiendo..."
    override val removeSourceTitle = "¿Eliminar fuente?"
    override val removeSourceBody: (String) -> String = { n -> "¿Eliminar \"$n\" de tus fuentes de descarga?" }
    override val downloadsCountFmt: (Int) -> String = { n -> "$n descargas" }
    override val autoDebridFirst = "Auto (Debrid primero)"
    override val sourceMatched = "VINCULADA"
    override val sourcePending = "PENDIENTE"
    override val sourceError = "ERROR"

    override val secGeneral = "General"
    override val secDebrid = "Debrid"
    override val secDroidDeck = "DroidDeck"
    override val secAccount = "Cuenta"
    override val secLogs = "Registros"
    override val downloadFolder = "Carpeta de descargas"
    override val browseFolder = "Explorar carpeta..."
    override val allFilesPermission = "Permiso de todos los archivos"
    override val downloadsAndBehavior = "Descargas y comportamiento"
    override val preferredInDownloadModal = "Opción preferida al descargar"
    override val maxDownloadSpeed = "Velocidad máxima de descarga"
    override val dpadOrAHint = "Cruceta / Stick izq.-der. o A"
    override val languageLabel = "Idioma"
    override val showNsfwCatalogue = "Mostrar juegos NSFW en el catálogo"
    override val autoExtractArchives = "Extraer archivos ZIP / 7z automáticamente"
    override val deleteArchivesAfterExtract = "Borrar archivos comprimidos al extraer"
    override val seedAfterDownload = "Compartir torrents al completar"
    override val wifiOnlyDownloads = "Descargar solo por Wi-Fi"
    override val disableBatteryOptimization = "Desactivar optimización de batería"
    override val connectedSuffix = "Conectado"
    override val apiTokenSaved = "Token de API guardado en los ajustes de Hydra."
    override val replaceApiToken = "Reemplazar token de API"
    override val pasteOrTypeToken = "Pega o escribe el token de API"
    override val connectAndTest = "Conectar y probar"
    override val testing = "Probando..."
    override val disconnect = "Desconectar"
    override val disconnectProviderTitle: (String) -> String = { n -> "¿Desconectar $n?" }
    override val disconnectProviderBody: (String) -> String = { n -> "¿Borrar el token de API guardado de $n en Hydra?" }
    override val confirmDisconnect = "Desconectar"
    override val droidDeckAndRunners = "DroidDeck y ejecutores de Windows"
    override val detectedPrefix = "Detectado:"
    override val droidDeckNotDetected = "No se detectó DroidDeck en este dispositivo"
    override val droidDeckGuideFmt: (String, Int, String) -> String = { installPath, count, dlPath ->
        "Carpeta de instalación: $installPath ($count carpeta(s) de juegos)\n" +
            "1. Descarga juegos o repacks en $dlPath.\n" +
            "2. Instala los repacks (setup.exe) en $installPath/<NombreDelJuego>.\n" +
            "3. Los juegos con .exe se abren directamente en DroidDeck mediante FileProvider."
    }
    override val openDroidDeck = "Abrir DroidDeck"
    override val scanGames = "Buscar juegos"
    override val scanning = "Buscando..."
    override val installedGamesFolder = "Carpeta de juegos instalados (tras setup.exe)"
    override val aLaunch = "A Abrir"
    override val aCopy = "A Copiar"
    override val exesFoundFmt: (Int) -> String = { n -> "$n .exe encontrados" }
    override val hydraCloudAccount = "Cuenta de Hydra Cloud"
    override val signedInAs: (String) -> String = { u -> "Sesión iniciada como $u" }
    override val signOut = "Cerrar sesión"
    override val signInOptionalDesc = "Opcional: inicia sesión para sincronizar tu biblioteca de Hydra Cloud."
    override val signIn = "Iniciar sesión"
    override val copyLogs = "Copiar registros"
    override val chooseFolderTitle = "Elegir carpeta"
    override val newFolderPlaceholder = "Nombre de la carpeta nueva"
    override val createFolder = "Crear"
    override val useThisFolder = "Usar esta carpeta"
    override val parentFolder = ".. (Carpeta superior)"
    override val noSubfolders = "No hay subcarpetas aquí."
    override val signInWebViewTitle = "Iniciar sesión en Hydra Cloud"

    override val nsfwWarningTitle = "Aviso de contenido NSFW"
    override val nsfwWarningBody: (String) -> String = { t -> "\"$t\" está marcado como contenido solo para adultos (+18). ¿Quieres abrir esta ficha?" }
    override val showAnyway = "Mostrar igualmente"
    override val goBack = "Volver"
    override val inLibrary = "En biblioteca"
    override val addToLibrary = "Añadir a biblioteca"
    override val removeFromLibraryConfirm: (String) -> String = { t -> "¿Quitar \"$t\" de tu biblioteca?" }
    override val changeExe = "Cambiar .exe"
    override val boundPrefix = "VINCULADO:"
    override val droidDeckFolderTitle = "Carpeta de DroidDeck"
    override val detectedExesHint = "Archivos .exe detectados (A vincula para DroidDeck):"
    override val aBind = "A Vincular"
    override val aboutGame = "Acerca de"
    override val screenshots = "Capturas"
    override val developerLabel = "Desarrollador"
    override val publisherLabel = "Editor"
    override val downloadSettingsTitle = "Ajustes de descarga"
    override val selectFilesTitle = "Elegir archivos para descargar"
    override val defaultPrefix = "Predet.:"
    override val sortDateNewest = "Orden: Recientes"
    override val sortSizeLarge = "Orden: Mayor tamaño"
    override val sortSizeSmall = "Orden: Menor tamaño"
    override val filterLinkedDebrid = "Debrid vinculado"
    override val filterHosters = "Servidores"
    override val filterSourcesPlaceholder = "Filtrar versiones..."
    override val noRepacksTitle = "Sin fuentes de descarga"
    override val noRepacksDesc = "Añade o sincroniza una fuente JSON en Fuentes para ver versiones disponibles."
    override val badgeNew = "NUEVO"
    override val badgeLast = "ÚLTIMO"
    override val badgeSetupRepack = "REPACK SETUP"
    override val badgePortable = "PORTABLE"
    override val aChoose = "A Elegir →"
    override val providerDownloaderLabel = "Proveedor / Gestor"
    override val setDefault = "Fijar predet."
    override val badgeDefault = "PREDET."
    override val badgeNotLinked = "No vinculado"
    override val loadingFilesOn: (String) -> String = { n -> "Cargando archivos en $n..." }
    override val selectFilesOn: (String) -> String = { n -> "Elegir archivos para descargar ($n)" }
    override val destinationFolder = "Carpeta de destino"
    override val switchFolder = "Cambiar carpeta"
    override val needsApproxFmt: (String) -> String = { sz -> "Requiere ~$sz" }
    override val notEnoughDiskSpaceShort = "No hay suficiente espacio en la carpeta seleccionada."
    override val notEnoughSpaceFooter: (String, String) -> String = { need, freeStr -> "Espacio insuficiente: requiere $need, $freeStr libres" }
    override val autoExtractCheck = "Extraer archivos descargados automáticamente"
    override val deleteArchivesCheck = "Borrar archivos comprimidos tras extraer"
    override val addToQueue = "Añadir a la cola"
    override val downloadNow = "Descargar ahora"
    override val startDownload = "Iniciar descarga"
    override val starting = "Iniciando..."
    override val filesSelectedSummary: (Int, Int, String, String) -> String = { sel, tot, selSz, freeStr -> "$sel/$tot seleccionados  •  $selSz  /  $freeStr libres" }
    override val skipOptional = "Omitir opcionales"
    override val selectFilesFirst = "Elige archivos primero"
    override val startSelected = "Iniciar seleccionados"
    override val queueSelected = "Encolar seleccionados"
    override val partsSuffix: (Int) -> String = { n -> "($n partes)" }

    override val selectGameExeTitle = "Seleccionar ejecutable del juego (.exe)"
    override val currentlyBoundPrefix = "Vinculado ahora:"
    override val detectedTab: (Int) -> String = { n -> "Detectados ($n)" }
    override val browseFoldersTab = "Explorar carpetas"
    override val gamesFolderBtn = "Carpeta de juegos"
    override val clearBinding = "Quitar vínculo"
    override val scanningForExes = "Buscando archivos .exe..."
    override val noExesAutoFound = "No se encontraron ejecutables automáticamente."
    override val browseStorage = "Explorar almacenamiento"
    override val useThisFolderFindExe = "Usar esta carpeta (Buscar .exe)"
    override val installRepackTitle = "Instalar repack"
    override val deleteRepackFilesTitle = "¿Borrar archivos del instalador?"
    override val inspectingInstaller = "Analizando archivos del instalador..."
    override val deleteRepackConfirmBody: (String, String, String) -> String = { sz, dlDir, exe ->
        "Se borrarán permanentemente $sz de:\n$dlDir\n\nTu juego instalado en:\n$exe\nNO se tocará."
    }
    override val confirmDeleteRepackFiles = "Confirmar borrado del repack"
    override val installerPrefix = "Instalador:"
    override val installerStatsFmt: (String, Int, String) -> String = { sz, bins, freeStr -> "Tamaño: $sz  •  $bins archivo(s) .bin/.arc  •  Libres: $freeStr" }
    override val lowSpaceWarning: (String) -> String = { need -> "Poco espacio libre: los repacks suelen requerir ~2x su tamaño ($need) al instalarse." }
    override val installTargetFolderPrefix = "Carpeta de instalación:"
    override val repackTipDirect: (String) -> String = { root -> "Modo directo en 1 toque activo: DroidDeck ejecuta setup.exe con destino autorrellenado en $root/<NombreDelJuego>." }
    override val repackTipDesktop: (String) -> String = { root -> "Consejo: instala en $root/<NombreDelJuego> para que DroidDeck y Hydra lo encuentren solos. En Android, preinstalar en PC y copiar suele ser más rápido en repacks grandes de FitGirl." }
    override val runSetupOneTap = "Ejecutar setup.exe en DroidDeck (1 toque)"
    override val openDroidDeckForSetup = "Abrir DroidDeck para ejecutar setup.exe"
    override val openInRunner: (String) -> String = { label -> "Abrir en $label" }
    override val openFolderZArchiver = "Abrir carpeta en ZArchiver / Archivos"
    override val scanningInstalledGame = "Buscando juego instalado..."
    override val installedScanExe = "Ya lo instalé — Buscar .exe del juego"
    override val selectInstalledFolderExe = "Elegir carpeta instalada y .exe"
    override val cleanUpRepackFiles: (String) -> String = { sz -> "Limpiar archivos del repack ($sz)..." }
    override val typeFitGirl = "Repack FitGirl"
    override val typeDodi = "Repack DODI"
    override val typeInno = "Inno Setup"
    override val typeNsis = "Instalador NSIS"
    override val typeWinInstaller = "Instalador Windows"

    override val toastNoPlayableExeInFolder = "No se encontró ningún .exe jugable en esta carpeta"
    override val toastFoundAndBound: (String) -> String = { name -> "Encontrado y vinculado: $name" }
    override val toastNoInstalledExeYet = "No se encontró el .exe instalado — selecciónalo manualmente"
    override val toastDroidDeckNotInstalled = "DroidDeck no está instalado"
    override val toastLaunchingInDroidDeck = "Abriendo en DroidDeck..."
    override val toastClipboardEmpty = "Portapapeles vacío"
    override val toastPasted = "Pegado"
    override val toastEnterTokenFirst = "Pega o introduce primero un token de API"
    override val toastInstallFolderUpdated = "Carpeta de instalación actualizada"
    override val toastDownloadsSetTo: (String) -> String = { p -> "Descargas configuradas en $p" }
    override val toastScannedFolders: (Int) -> String = { n -> "$n carpeta(s) analizada(s)" }
    override val toastSpeedLimitSet: (String) -> String = { v -> "Límite de velocidad: $v" }
    override val toastDefaultProviderSet: (String) -> String = { v -> "Proveedor predeterminado: $v" }
    override val toastLanguageSet: (String) -> String = { v -> "Idioma: $v" }
    override val toastCopied: (String) -> String = { v -> "Copiado: $v" }
    override val toastLogsCopied = "Registros copiados"
    override val toastLogsCleared = "Registros borrados"
    override val toastNotConfigured: (String) -> String = { n -> "Configura el token de API de $n en Ajustes > Debrid" }
    override val toastSingleArchiveOnly: (String) -> String = { n -> "$n entrega este torrent como un único archivo" }
    override val toastFolderCreated: (String) -> String = { n -> "Carpeta creada: $n" }
    override val toastCouldNotCreateFolder = "No se pudo crear la carpeta"
}
