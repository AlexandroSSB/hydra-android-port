package com.hydralauncher.android.core

private fun nonIconUrl(url: String?): String? =
    url?.takeIf { it.isNotBlank() && !it.substringBefore('?').endsWith(".ico", ignoreCase = true) }

fun steamHeaderFallback(shop: String, objectId: String): String? =
    if (shop == "steam" && objectId.isNotEmpty() && objectId.all { it.isDigit() }) {
        "https://shared.steamstatic.com/store_item_assets/steam/apps/$objectId/header.jpg"
    } else {
        null
    }

data class GameSummary(
    val shop: String,
    val objectId: String,
    val title: String,
    val description: String = "",
    val coverImageUrl: String? = null,
    val libraryImageUrl: String? = null,
    val libraryHeroImageUrl: String? = null,
    val logoImageUrl: String? = null,
    val iconUrl: String? = null,
    val downloadSources: List<String> = emptyList(),
) {
    val key: String get() = "$shop:$objectId"
    val bestCardImage: String?
        get() = nonIconUrl(libraryImageUrl)
            ?: nonIconUrl(libraryHeroImageUrl)
            ?: nonIconUrl(coverImageUrl)
            ?: steamHeaderFallback(shop, objectId)
            ?: iconUrl
    val bestHeroImage: String?
        get() = nonIconUrl(libraryHeroImageUrl)
            ?: nonIconUrl(libraryImageUrl)
            ?: nonIconUrl(coverImageUrl)
            ?: steamHeaderFallback(shop, objectId)
}

data class ScreenshotItem(
    val thumbnail: String,
    val full: String,
)

data class MovieItem(
    val id: Long,
    val name: String,
    val thumbnail: String,
    val url: String,
    val sdUrl: String? = null,
)

data class PcRequirements(
    val minimum: String? = null,
    val recommended: String? = null,
)

data class ProtonDbInfo(
    val tier: String? = null,
    val deckCompatibility: String? = null,
    val score: Double? = null,
)

data class HltbEntry(
    val title: String,
    val duration: String,
    val accuracy: String = "",
)

data class GameExtras(
    val protonDb: ProtonDbInfo? = null,
    val hltb: List<HltbEntry> = emptyList(),
    val similar: List<GameSummary> = emptyList(),
)

data class SearchSuggestion(
    val shop: String,
    val objectId: String,
    val title: String,
    val iconUrl: String? = null,
)

data class ReviewAuthor(
    val id: String,
    val displayName: String,
    val profileImageUrl: String? = null,
)

data class ReviewReply(
    val id: String,
    val text: String,
    val createdAt: String,
    val upvotes: Long,
    val downvotes: Long,
    val hasUpvoted: Boolean,
    val hasDownvoted: Boolean,
    val user: ReviewAuthor,
    val translations: Map<String, String> = emptyMap(),
    val detectedLanguage: String? = null,
)

data class GameReview(
    val id: String,
    val text: String,
    val score: Int,
    val createdAt: String,
    val upvotes: Long,
    val downvotes: Long,
    val hasUpvoted: Boolean,
    val hasDownvoted: Boolean,
    val answerCount: Long,
    val answers: List<ReviewReply> = emptyList(),
    val playTimeInSeconds: Double? = null,
    val user: ReviewAuthor,
    val translations: Map<String, String> = emptyMap(),
    val detectedLanguage: String? = null,
)

data class ReviewsPage(
    val reviews: List<GameReview>,
    val totalCount: Long,
    val hasReviewed: Boolean,
)

data class CatalogueFilterState(
    val query: String = "",
    val sortIndex: Int = 0,
    val genres: List<String> = emptyList(),
    val tags: List<Int> = emptyList(),
    val sources: List<String> = emptyList(),
    val developers: List<String> = emptyList(),
    val publishers: List<String> = emptyList(),
    val protonTier: String? = null,
    val deckCompatible: Boolean = false,
    val yearMin: Int? = null,
    val yearMax: Int? = null,
) {
    val advancedCount: Int
        get() = tags.size + developers.size + publishers.size +
            (if (protonTier != null) 1 else 0) +
            (if (deckCompatible) 1 else 0) +
            (if (yearMin != null || yearMax != null) 1 else 0)

    val hasAnyFilter: Boolean
        get() = query.isNotBlank() || sortIndex != 0 || genres.isNotEmpty() || sources.isNotEmpty() || advancedCount > 0
}

data class GameDetails(
    val shop: String,
    val objectId: String,
    val title: String,
    val shortDescription: String,
    val description: String,
    val releaseDate: String?,
    val developers: List<String>,
    val publishers: List<String>,
    val genres: List<String>,
    val screenshots: List<ScreenshotItem>,
    val iconUrl: String?,
    val coverImageUrl: String?,
    val libraryImageUrl: String?,
    val libraryHeroImageUrl: String?,
    val logoImageUrl: String?,
    val inLibrary: Boolean,
    val repacksCount: Int,
    val downloadSources: List<String>,
    val playerCount: Long? = null,
    val downloadCount: Long? = null,
    val averageScore: Double? = null,
    val controllerSupport: String = "none",
    val supportedLanguages: String? = null,
    val pcRequirements: PcRequirements = PcRequirements(),
    val movies: List<MovieItem> = emptyList(),
    val installedPath: String? = null,
    val downloadStatus: String? = null,
    val executablePath: String? = null,
    val finishedStep: String? = null,
    val installerPath: String? = null,
    val isNsfw: Boolean = false,
) {
    val key: String get() = "$shop:$objectId"
}

data class CatalogueSearchPage(
    val games: List<GameSummary>,
    val count: Long,
    val nextSkip: Int,
    val hasMore: Boolean,
)

data class DownloaderOption(
    val id: Int,
    val name: String,
    val uri: String = "",
    val parts: List<String> = emptyList(),
    val linked: Boolean = false,
    val available: Boolean = true,
    val notConfigured: Boolean = false,
)

data class RepackOption(
    val id: String = "",
    val title: String,
    val uploadDate: String,
    val fileSize: String,
    val uris: List<String>,
    val sourceName: String,
    val sourceId: String = "",
    val availability: String = "online",
    val isNew: Boolean = false,
    val isLastDownloaded: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val repackKind: String = "unknown",
    val downloaders: List<DownloaderOption>,
)

data class TorrentFileEntry(
    val index: Long,
    val path: String,
    val size: Long,
)

data class TorrentFilesResponse(
    val name: String,
    val totalSize: Long,
    val archiveOnly: Boolean,
    val files: List<TorrentFileEntry>,
)

data class DownloadSource(
    val id: String,
    val name: String,
    val url: String,
    val status: String,
    val downloadCount: Int,
    val fingerprint: String,
)

data class DownloadRecord(
    val shop: String,
    val objectId: String,
    val title: String,
    val status: String,
    val progress: Double,
    val bytesDownloaded: Double,
    val fileSize: Double,
    val downloadPath: String,
    val folderName: String,
    val downloaderId: Int,
    val downloaderName: String = "",
    val sourceName: String = "",
    val coverImageUrl: String? = null,
    val extracting: Boolean = false,
    val extractionProgress: Double = 0.0,
    val executablePath: String? = null,
    val finishedStep: String? = null,
    val installerPath: String? = null,
    val newDownloadOptionsCount: Int = 0,
) {
    val key: String get() = "$shop:$objectId"
    val fullPath: String
        get() = if (folderName.isNotEmpty()) "$downloadPath/$folderName" else downloadPath
    val bestCardImage: String?
        get() = nonIconUrl(coverImageUrl) ?: steamHeaderFallback(shop, objectId)
}

data class LiveProgress(
    val gameId: String,
    val progress: Double,
    val downloadSpeed: Double,
    val timeRemainingMs: Double,
    val numPeers: Long,
    val numSeeds: Long,
    val isDownloadingMetadata: Boolean,
    val isCheckingFiles: Boolean,
    val isReconnecting: Boolean,
    val bytesDownloaded: Double,
    val fileSize: Double,
    val folderName: String,
    val title: String,
    val downloader: Int,
)

data class SeedingEntry(
    val gameId: String,
    val folderName: String,
    val fileSize: Double,
    val progress: Double,
    val uploadSpeed: Double,
    val numPeers: Long,
    val numSeeds: Long,
    val status: String,
)

data class DiskSpaceInfo(
    val totalBytes: Long,
    val freeBytes: Long,
)

data class DownloadsState(
    val active: DownloadRecord? = null,
    val queue: List<DownloadRecord> = emptyList(),
    val paused: List<DownloadRecord> = emptyList(),
    val completed: List<DownloadRecord> = emptyList(),
    val seeding: List<SeedingEntry> = emptyList(),
    val liveProgress: LiveProgress? = null,
    val downloadsPath: String = "",
    val diskSpace: DiskSpaceInfo? = null,
)

data class LibraryGame(
    val id: String,
    val shop: String,
    val objectId: String,
    val title: String,
    val favorite: Boolean,
    val isConcealed: Boolean = false,
    val coverImageUrl: String?,
    val iconUrl: String?,
    val installedPath: String?,
    val downloadStatus: String?,
    val progress: Double,
    val fileSize: Double,
    val playTimeMs: Long = 0L,
    val lastTimePlayed: String? = null,
    val createdAt: String? = null,
    val executablePath: String? = null,
    val finishedStep: String? = null,
    val installerPath: String? = null,
    val newDownloadOptionsCount: Int = 0,
) {
    val bestCardImage: String?
        get() = nonIconUrl(coverImageUrl) ?: steamHeaderFallback(shop, objectId) ?: iconUrl
}

data class GameCollection(
    val id: String,
    val name: String,
    val gameIds: List<String> = emptyList(),
)

data class ScannedGameCandidate(
    val folderPath: String,
    val folderName: String,
    val executablePath: String,
    val sizeBytes: Long,
    val matchedShop: String,
    val matchedObjectId: String,
    val matchedTitle: String,
    val coverImageUrl: String? = null,
)

data class ArtworkOption(
    val id: Long,
    val url: String,
    val thumb: String,
)

data class ExecutableCandidate(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val recommended: Boolean,
)

data class InstallerInfo(
    val shop: String,
    val objectId: String,
    val finishedStep: String,
    val downloadFolder: String?,
    val installerPath: String?,
    val installerType: String,
    val installerKind: String = "unknown",
    val defaultMode: String = "guided",
    val hasMd5: Boolean = false,
    val missingParts: List<String> = emptyList(),
    val executablePath: String?,
    val binCount: Int,
    val folderSizeBytes: Long,
    val freeBytes: Long,
    val installerLaunched: Boolean,
    val playableExes: List<ExecutableCandidate>,
)

data class RepackVerifyResult(
    val md5Available: Boolean,
    val missingParts: List<String>,
    val totalFiles: Int,
    val checkedFiles: Int,
    val mismatchedFiles: List<String>,
    val skippedOptional: List<String>,
    val passed: Boolean,
)

sealed class PostInstallState {
    data class Success(
        val shop: String,
        val objectId: String,
        val title: String,
        val boundExe: String,
        val info: InstallerInfo?,
        val canCleanup: Boolean,
    ) : PostInstallState()

    data class Failure(
        val shop: String,
        val objectId: String,
        val title: String,
        val installerPath: String?,
        val exitCode: Int,
        val logHint: String?,
        val info: InstallerInfo?,
    ) : PostInstallState()
}

data class ScanInstalledResult(
    val candidates: List<ExecutableCandidate>,
    val autoBound: String?,
)

data class StorageRoot(
    val label: String,
    val path: String,
    val freeBytes: Long,
    val totalBytes: Long,
)

data class RawFilters(
    val genres: List<String> = emptyList(),
    val tags: List<Pair<Int, String>> = emptyList(),
    val sources: List<DownloadSource> = emptyList(),
)

object HydraEndpoints {
    const val AUTH_BASE_URL = "https://auth.hydralauncher.gg"
    const val HYDRA_LIBRARY_API_URL = "https://api.hydralibrary.com/sources?limit=100"
    const val HYDRA_LIBRARY_WEB_URL = "https://library.hydra.wiki/sources/"
    const val GITHUB_LATEST_RELEASE_URL = "https://api.github.com/repos/hydralauncher/hydra/releases/latest"
}

data class AuthState(
    val loggedIn: Boolean = false,
    val authUrl: String = HydraEndpoints.AUTH_BASE_URL,
    val displayName: String? = null,
    val username: String? = null,
    val profileImageUrl: String? = null,
)

data class GameAchievement(
    val name: String,
    val displayName: String,
    val description: String,
    val icon: String,
    val iconGray: String,
    val hidden: Boolean,
    val unlocked: Boolean,
    val unlockTime: Long?,
    val globalUnlockPercentage: Double?,
    val points: Long,
)

data class AchievementsPage(
    val items: List<GameAchievement> = emptyList(),
    val totalCount: Int = 0,
    val unlockedCount: Int = 0,
    val totalPoints: Long = 0L,
    val earnedPoints: Long = 0L,
    val requiresLogin: Boolean = false,
)

data class BlockedUser(
    val id: String,
    val displayName: String,
    val profileImageUrl: String?,
)

data class UserBadge(
    val name: String,
    val title: String,
    val description: String,
    val url: String?,
)

data class UserProfileInfo(
    val id: String,
    val displayName: String,
    val username: String?,
    val profileImageUrl: String?,
    val bio: String?,
    val profileVisibility: String,
    val subscriptionStatus: String?,
    val libraryCount: Long,
    val friendsCount: Long,
    val totalPlayTimeInSeconds: Long,
    val achievementsCount: Long,
    val unlockedAchievementSum: Long,
    val karma: Long,
    val badges: List<UserBadge>,
    val blockedUsers: List<BlockedUser>,
)

data class HydraNotification(
    val id: String,
    val title: String,
    val body: String,
    val kind: String,
    val isRead: Boolean,
    val isLocal: Boolean,
    val createdAt: String,
)

data class NotificationsState(
    val items: List<HydraNotification> = emptyList(),
    val unreadCount: Int = 0,
)

data class LogEntry(
    val id: Long,
    val message: String,
)

data class ReleaseUpdateInfo(
    val tagName: String,
    val name: String,
    val publishedAt: String,
    val body: String,
    val htmlUrl: String,
    val isNewer: Boolean,
)

// ---- Social (Friends, Requests, User Profiles, Chat) ----

data class FriendGameInfo(
    val objectId: String,
    val shop: String,
    val title: String,
    val iconUrl: String?,
)

data class SocialFriend(
    val id: String,
    val displayName: String,
    val profileImageUrl: String?,
    val backgroundImageUrl: String?,
    val isOnline: Boolean,
    val isOfficial: Boolean = false,
    val currentGame: FriendGameInfo? = null,
    val unreadCount: Long = 0L,
)

data class FriendRequestItem(
    val id: String,
    val displayName: String,
    val profileImageUrl: String?,
    val type: String, // "RECEIVED" | "SENT"
)

data class SocialSnapshot(
    val myId: String = "",
    val totalFriends: Long = 0L,
    val onlineFriends: Long = 0L,
    val friends: List<SocialFriend> = emptyList(),
    val requests: List<FriendRequestItem> = emptyList(),
    val chatUnreadTotal: Long = 0L,
    val officialUnread: Long = 0L,
)

data class ChatConversation(
    val friendId: String,
    val displayName: String,
    val profileImageUrl: String?,
    val isOfficial: Boolean,
    val lastMessageBody: String,
    val lastMessageFromMe: Boolean,
    val lastMessageAt: String,
    val lastMessageSeq: Long,
    val unreadCount: Long,
    val canSend: Boolean,
)

data class ChatReplyInfo(
    val seq: Long,
    val fromMe: Boolean,
    val body: String,
    val hidden: Boolean,
)

data class ChatReactionItem(
    val userId: String,
    val fromMe: Boolean,
    val emoji: String,
)

data class ChatMessageItem(
    val seq: Long,
    val senderId: String,
    val fromMe: Boolean,
    val body: String,
    val hidden: Boolean,
    val clientNonce: String,
    val createdAt: String,
    val replyTo: ChatReplyInfo? = null,
    val reactions: List<ChatReactionItem> = emptyList(),
    val attachmentUrls: List<String> = emptyList(),
)

data class ChatMessagesPage(
    val messages: List<ChatMessageItem> = emptyList(),
    val hasMore: Boolean = false,
    val canSend: Boolean = true,
    val unreadCount: Long = 0L,
    val isOfficial: Boolean = false,
)

data class PublicUserGame(
    val shop: String,
    val objectId: String,
    val title: String,
    val coverImageUrl: String?,
    val playTimeInSeconds: Long = 0L,
)

data class PublicUserProfile(
    val id: String,
    val displayName: String,
    val username: String?,
    val profileImageUrl: String?,
    val backgroundImageUrl: String?,
    val bio: String?,
    val relationStatus: String?, // "ACCEPTED", "PENDING", null
    val relationAId: String?,
    val relationBId: String?,
    val libraryCount: Long,
    val friendsCount: Long,
    val totalPlayTimeInSeconds: Long,
    val achievementsCount: Long,
    val badges: List<UserBadge>,
    val library: List<PublicUserGame>,
    val friends: List<SocialFriend>,
)

object HydraFormatting {
    @Volatile
    var useBitsPerSec: Boolean = false
}

data class HydraLibrarySource(
    val id: Int,
    val title: String,
    val description: String,
    val url: String,
    val gamesCount: Long,
    val statuses: List<String>,
    val installs: Long,
    val ratingAvg: Double,
    val topHosters: List<String>,
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return if (unit <= 1) "%.0f %s".format(value, units[unit]) else "%.2f %s".format(value, units[unit])
}

fun formatBytes(bytes: Double): String {
    if (!bytes.isFinite() || bytes <= 0.0) return "0 B"
    return formatBytes(bytes.coerceAtMost(Long.MAX_VALUE.toDouble()).toLong())
}

fun formatSpeed(bytesPerSec: Double): String {
    if (!bytesPerSec.isFinite() || bytesPerSec <= 0.0) {
        return if (HydraFormatting.useBitsPerSec) "0 Mbps" else "0 B/s"
    }
    if (!HydraFormatting.useBitsPerSec) {
        return "${formatBytes(bytesPerSec)}/s"
    }
    val bits = bytesPerSec * 8.0
    val units = arrayOf("bps", "Kbps", "Mbps", "Gbps")
    var value = bits
    var unit = 0
    while (value >= 1000.0 && unit < units.lastIndex) {
        value /= 1000.0
        unit++
    }
    return if (unit <= 1) "%.0f %s".format(value, units[unit]) else "%.1f %s".format(value, units[unit])
}

fun formatEta(millis: Double): String {
    if (!millis.isFinite() || millis <= 0.0) return "—"
    val totalSec = (millis / 1000.0).coerceAtMost(Long.MAX_VALUE.toDouble()).toLong()
    val h = totalSec / 3600
    if (h > 999) return ">999h"
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${s}s"
        else -> "${s}s"
    }
}
