package com.hydralauncher.android.ui.i18n

import android.content.Context
import com.hydralauncher.android.core.HydraNative
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentHashMap

data class HydraLanguageInfo(
    val code: String,
    val nativeName: String,
    val isRtl: Boolean = false,
)

/** All 35 official Desktop Hydra languages (matching `crates/hydra-i18n/src/lib.rs`). */
val HydraSupportedLanguages: List<HydraLanguageInfo> = listOf(
    HydraLanguageInfo("en", "English"),
    HydraLanguageInfo("es", "Español"),
    HydraLanguageInfo("pt-BR", "Português (Brasil)"),
    HydraLanguageInfo("pt-PT", "Português (Portugal)"),
    HydraLanguageInfo("fr", "Français"),
    HydraLanguageInfo("de", "Deutsch"),
    HydraLanguageInfo("it", "Italiano"),
    HydraLanguageInfo("nl", "Nederlands"),
    HydraLanguageInfo("pl", "Polski"),
    HydraLanguageInfo("ru", "Русский"),
    HydraLanguageInfo("uk", "Українська"),
    HydraLanguageInfo("be", "Беларуская мова"),
    HydraLanguageInfo("tr", "Türkçe"),
    HydraLanguageInfo("zh", "简体中文"),
    HydraLanguageInfo("ja", "日本語"),
    HydraLanguageInfo("ko", "한국어"),
    HydraLanguageInfo("ar", "العربية", isRtl = true),
    HydraLanguageInfo("fa", "فارسی", isRtl = true),
    HydraLanguageInfo("id", "Bahasa Indonesia"),
    HydraLanguageInfo("vi", "Tiếng Việt"),
    HydraLanguageInfo("ca", "Català"),
    HydraLanguageInfo("ro", "Română"),
    HydraLanguageInfo("hu", "Magyar"),
    HydraLanguageInfo("cs", "Čeština"),
    HydraLanguageInfo("el", "Ελληνικά"),
    HydraLanguageInfo("bg", "Български"),
    HydraLanguageInfo("sv", "Svenska"),
    HydraLanguageInfo("da", "Dansk"),
    HydraLanguageInfo("fi", "Suomi"),
    HydraLanguageInfo("nb", "Norsk Bokmål"),
    HydraLanguageInfo("et", "Eesti"),
    HydraLanguageInfo("lv", "Latviešu"),
    HydraLanguageInfo("sl", "Slovenščina"),
    HydraLanguageInfo("kk", "Қазақ тілі"),
    HydraLanguageInfo("uz", "Oʻzbek"),
)

object DesktopLocaleLoader {
    @Volatile
    private var appContext: Context? = null
    private val cache = ConcurrentHashMap<String, Map<String, String>>()
    private val stringsCache = ConcurrentHashMap<String, HydraStrings>()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun loadMap(code: String): Map<String, String> {
        cache[code]?.let { return it }
        val ctx = appContext ?: return emptyMap()
        val loaded = runCatching {
            val raw = ctx.assets.open("locales/$code.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val obj = HydraNative.json.parseToJsonElement(raw) as? JsonObject ?: return@runCatching emptyMap()
            buildMap {
                for ((k, v) in obj) {
                    val text = v.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                    put(k, text)
                }
            }
        }.getOrDefault(emptyMap())
        if (loaded.isNotEmpty()) {
            cache[code] = loaded
        }
        return loaded
    }

    fun stringsFor(code: String): HydraStrings = when (code) {
        "en" -> EnglishStrings
        "es" -> SpanishStrings
        else -> stringsCache.computeIfAbsent(code) { c ->
            DesktopLocaleStrings(c, loadMap(c))
        }
    }
}

/**
 * HydraStrings backed by Desktop Hydra's official 35-language JSON translation packs
 * (`assets/locales/<code>.json`), preserving proper nouns (Hydra, Hydra Cloud, DroidDeck,
 * ProtonDB, Steam Deck, TorBox, Real-Debrid, FitGirl, DODI, SteamGridDB, HowLongToBeat, Wi-Fi).
 */
class DesktopLocaleStrings(
    override val langCode: String,
    private val map: Map<String, String>,
) : HydraStrings by EnglishStrings {

    override val lang: AppLang = if (langCode.startsWith("es", ignoreCase = true)) AppLang.ES else AppLang.EN

    private fun g(key: String, fallback: String): String =
        map[key]?.takeIf { it.isNotBlank() } ?: fallback

    override fun dt(key: String, fallbackEn: String, fallbackEs: String): String =
        map[key]?.takeIf { it.isNotBlank() } ?: fallbackEn

    // Tabs & Navigation
    override val tabHome get() = g("sidebar.home", EnglishStrings.tabHome)
    override val tabCatalogue get() = g("sidebar.catalogue", EnglishStrings.tabCatalogue)
    override val tabLibrary get() = g("sidebar.library", EnglishStrings.tabLibrary)
    override val tabDownloads get() = g("sidebar.downloads", EnglishStrings.tabDownloads)
    override val tabSources get() = g("catalogue.download_sources", EnglishStrings.tabSources)
    override val tabSettings get() = g("sidebar.settings", EnglishStrings.tabSettings)

    // Common actions
    override val close get() = g("modal.close", g("game_details.close", EnglishStrings.close))
    override val cancel get() = g("downloads.cancel", g("game_details.cancel", EnglishStrings.cancel))
    override val cancelB get() = "$cancel (B)"
    override val retry get() = g("catalogue.retry_page", EnglishStrings.retry)
    override val clear get() = g("catalogue.clear_filters", EnglishStrings.clear)
    override val remove get() = g("downloads.remove", g("game_details.remove", EnglishStrings.remove))
    override val delete get() = g("downloads.delete", EnglishStrings.delete)
    override val pause get() = g("downloads.pause", EnglishStrings.pause)
    override val resume get() = g("downloads.resume", EnglishStrings.resume)
    override val pauseResume get() = "$pause/$resume"
    override val options get() = g("game_details.options", g("downloads.options", EnglishStrings.options))
    override val sync get() = g("settings.integration_sync", EnglishStrings.sync)
    override val syncAll get() = g("settings.sync_download_sources", EnglishStrings.syncAll)
    override val unlimited get() = g("settings.max_download_speed_unlimited", EnglishStrings.unlimited)
    override val all get() = g("library.category_all", EnglishStrings.all)

    // Home
    override val hotNow get() = g("home.hot", EnglishStrings.hotNow)
    override val weeklyTop get() = g("home.weekly", EnglishStrings.weeklyTop)
    override val topGamesWeek get() = g("home.weekly", EnglishStrings.topGamesWeek)
    override val gamesToBeat get() = g("home.achievements", EnglishStrings.gamesToBeat)
    override val browseAll get() = g("home.see_all_in_catalogue", EnglishStrings.browseAll)

    // Catalogue
    override val sortPopular get() = g("catalogue.sort_popularity", EnglishStrings.sortPopular)
    override val sortNewest get() = g("catalogue.sort_newest", EnglishStrings.sortNewest)
    override val sortAZ get() = g("catalogue.sort_title_asc", EnglishStrings.sortAZ)
    override val sortTopRated get() = g("catalogue.sort_highest_rating", EnglishStrings.sortTopRated)
    override val searchGamesPlaceholder get() = g("home.start_typing", EnglishStrings.searchGamesPlaceholder)
    override val resetFilters get() = g("catalogue.clear_filters", EnglishStrings.resetFilters)
    override val noGamesMatchedFilters get() = g("home.no_results", EnglishStrings.noGamesMatchedFilters)

    // Library
    override val libraryTitle: (Int) -> String = { n -> "${g("library.library", "Library")} ($n)" }
    override val filterAll get() = g("library.category_all", EnglishStrings.filterAll)
    override val filterDownloaded get() = g("downloads.completed", EnglishStrings.filterDownloaded)
    override val filterFavorites get() = g("sidebar.favorites", EnglishStrings.filterFavorites)
    override val badgeReady get() = g("library.installed", EnglishStrings.badgeReady).uppercase()
    override val extractArchive get() = g("downloads.extract", EnglishStrings.extractArchive)
    override val downloadOptions get() = g("game_details.download_options_title", EnglishStrings.downloadOptions)
    override val addToFavorites get() = g("game_details.add_to_favorites", EnglishStrings.addToFavorites)
    override val removeFromFavorites get() = g("game_details.remove_from_favorites", EnglishStrings.removeFromFavorites)
    override val removeFromLibrary get() = g("game_details.remove_from_library", EnglishStrings.removeFromLibrary)

    // Downloads
    override val downloadsTitle get() = g("sidebar.downloads", EnglishStrings.downloadsTitle)
    override val activeDownloading get() = g("downloads.download_in_progress", EnglishStrings.activeDownloading)
    override val queueTitle: (Int) -> String = { n -> "${g("downloads.queued_downloads", "Queue")} ($n)" }
    override val pausedTitle: (Int) -> String = { n -> "${g("downloads.paused", "Paused")} ($n)" }
    override val seedingTitle: (Int) -> String = { n -> "${g("downloads.seeding", "Seeding")} ($n)" }
    override val completedTitle: (Int) -> String = { n -> "${g("downloads.downloads_completed", "Completed")} ($n)" }
    override val noDownloadsTitle get() = g("downloads.no_downloads_title", EnglishStrings.noDownloadsTitle)
    override val metadataStatus get() = g("downloads.downloading_metadata", EnglishStrings.metadataStatus)
    override val checkingFilesStatus get() = g("downloads.checking_files", EnglishStrings.checkingFilesStatus)
    override val reconnectingStatus get() = g("downloads.reconnecting", EnglishStrings.reconnectingStatus)
    override val extractingStatus get() = g("downloads.extracting", EnglishStrings.extractingStatus)
    override val cancelDownloadTitle get() = g("downloads.cancel_download", EnglishStrings.cancelDownloadTitle)
    override val keepDownloading get() = g("downloads.keep_downloading", EnglishStrings.keepDownloading)
    override val confirmCancelDownload get() = g("downloads.yes_cancel", EnglishStrings.confirmCancelDownload)
    override val extractBtn get() = g("downloads.extract", EnglishStrings.extractBtn)
    override val stopSeeding get() = g("downloads.stop_seeding", EnglishStrings.stopSeeding)

    // Sources
    override val downloadSourcesTitle get() = g("settings.download_sources", EnglishStrings.downloadSourcesTitle)
    override val addSource get() = "+ ${g("settings.add_download_source", "Add Source")}"
    override val addSourceModalTitle get() = g("settings.add_download_source", EnglishStrings.addSourceModalTitle)
    override val sourceMatched get() = g("settings.download_source_matched", EnglishStrings.sourceMatched).uppercase()
    override val sourcePending get() = g("settings.download_source_pending_matching", EnglishStrings.sourcePending).uppercase()
    override val sourceError get() = g("settings.download_source_failed", EnglishStrings.sourceError).uppercase()

    // Settings
    override val secGeneral get() = g("settings.general", EnglishStrings.secGeneral)
    override val secDebrid get() = g("settings.debrid", EnglishStrings.secDebrid)
    override val secAccount get() = g("settings.account", EnglishStrings.secAccount)
    override val downloadFolder get() = g("settings.downloads_path", EnglishStrings.downloadFolder)
    override val downloadsAndBehavior get() = g("settings.behavior", EnglishStrings.downloadsAndBehavior)
    override val languageLabel get() = g("settings.language", EnglishStrings.languageLabel)
    override val autoExtractArchives get() = g("settings.extract_files_by_default", EnglishStrings.autoExtractArchives)
    override val deleteArchivesAfterExtract get() = g("settings.delete_archive_files_after_extraction", EnglishStrings.deleteArchivesAfterExtract)
    override val seedAfterDownload get() = g("settings.seed_after_download_complete", EnglishStrings.seedAfterDownload)
    override val signIn get() = g("sidebar.sign_in", g("settings.steam_sign_in", EnglishStrings.signIn))
    override val createFolder get() = g("sidebar.create", EnglishStrings.createFolder)

    // Game Details & Download Options Modal
    override val inLibrary get() = g("game_details.already_in_library", EnglishStrings.inLibrary)
    override val addToLibrary get() = g("game_details.add_to_library", EnglishStrings.addToLibrary)
    override val aboutGame get() = g("game_details.about_this_game", EnglishStrings.aboutGame)
    override val developerLabel get() = g("catalogue.developers", EnglishStrings.developerLabel)
    override val publisherLabel get() = g("catalogue.publishers", EnglishStrings.publisherLabel)
    override val selectFilesTitle get() = g("game_details.select_files_to_download", EnglishStrings.selectFilesTitle)
    override val autoExtractCheck get() = g("settings.extract_files_by_default", EnglishStrings.autoExtractCheck)
    override val deleteArchivesCheck get() = g("downloads.delete_source_archive", EnglishStrings.deleteArchivesCheck)
    override val addToQueue get() = g("game_details.add_to_queue", EnglishStrings.addToQueue)
    override val downloadNow get() = g("game_details.download_now", EnglishStrings.downloadNow)

    // Social
    override val socialFriends get() = g("user_profile.friends", EnglishStrings.socialFriends)
    override val socialOnline get() = g("friends_window.online", EnglishStrings.socialOnline)
    override val socialOffline get() = g("friends_window.offline", EnglishStrings.socialOffline)
    override val socialAddFriend get() = g("user_profile.add_friends", EnglishStrings.socialAddFriend)
    override val socialAccept get() = g("user_profile.accept_request", EnglishStrings.socialAccept)
    override val socialRefuse get() = g("user_profile.ignore_request", EnglishStrings.socialRefuse)
    override val socialCancelRequest get() = g("user_profile.cancel_request", EnglishStrings.socialCancelRequest)
    override val socialRemoveFriend get() = g("user_profile.undo_friendship", EnglishStrings.socialRemoveFriend)
    override val socialBlockUser get() = g("user_profile.block_user", EnglishStrings.socialBlockUser)
    override val socialSend get() = g("chat.send", EnglishStrings.socialSend)
    override val socialReply get() = g("chat.reply", EnglishStrings.socialReply)
}
