package com.hydralauncher.android.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object DroidDeckSyncHelper {
    private const val PREFS_NAME = "hydra_droiddeck_sync"
    private const val KEY_AUTO_SYNC = "auto_sync_artwork_meta"
    private const val HYDRA_META_FILE = ".hydra.json"

    fun isAutoSyncEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SYNC, true)

    fun setAutoSyncEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_SYNC, enabled)
            .apply()
    }

    fun writeHydraMeta(
        folder: File,
        shop: String,
        objectId: String,
        title: String,
        exeFile: File? = null,
        launchOptions: String? = null,
    ): Boolean = runCatching {
        if (!folder.isDirectory) return false
        val json = buildJsonObject {
            put("shop", shop.lowercase())
            put("objectId", objectId)
            put("title", title)
            if (exeFile != null) {
                val rel = runCatching { exeFile.relativeTo(folder).path }.getOrDefault(exeFile.name)
                put("exe", rel.replace('\\', '/'))
            }
            if (!launchOptions.isNullOrBlank()) {
                put("launchOptions", launchOptions)
            }
        }
        val target = File(folder, HYDRA_META_FILE)
        val tmp = File(folder, "$HYDRA_META_FILE.tmp")
        tmp.writeText(json.toString())
        if (!tmp.renameTo(target)) {
            target.writeText(json.toString())
            tmp.delete()
        }
        true
    }.getOrDefault(false)

    suspend fun syncGameFolder(
        context: Context,
        shop: String,
        objectId: String,
        title: String,
        executablePath: String?,
        coverUrl: String? = null,
        headerUrl: String? = null,
        heroUrl: String? = null,
        logoUrl: String? = null,
        forceArtwork: Boolean = false,
        refreshDroidDeck: Boolean = true,
    ): Boolean = withContext(Dispatchers.IO) {
        val exeFile = executablePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.isFile }
        val folder = exeFile?.parentFile?.takeIf { it.isDirectory } ?: return@withContext false
        val metaOk = writeHydraMeta(folder, shop, objectId, title, exeFile)

        val steamId = if (shop.equals("steam", ignoreCase = true) && objectId.all { it.isDigit() }) objectId else null
        val cdn = steamId?.let { "https://cdn.cloudflare.steamstatic.com/steam/apps/$it" }

        val targets = listOf(
            "cover.jpg" to listOfNotNull(steamId?.let { "$cdn/library_600x900.jpg" }, coverUrl),
            "header.jpg" to listOfNotNull(headerUrl, coverUrl, steamId?.let { "$cdn/header.jpg" }),
            "hero.jpg" to listOfNotNull(heroUrl, steamId?.let { "$cdn/library_hero.jpg" }),
            "logo.png" to listOfNotNull(logoUrl, steamId?.let { "$cdn/logo.png" }),
        )

        var wroteArt = false
        for ((fileName, urls) in targets) {
            val dest = File(folder, fileName)
            if (!forceArtwork && dest.isFile && dest.length() > 1024L) continue
            for (url in urls.distinct()) {
                if (!url.startsWith("http")) continue
                if (downloadToFile(url, dest)) {
                    wroteArt = true
                    break
                }
            }
        }
        if ((metaOk || wroteArt) && refreshDroidDeck) {
            folder.parentFile?.takeIf { it.isDirectory }?.let { root ->
                DroidDeckBridge.registerGameRoot(context, root.absolutePath)
            }
            DroidDeckBridge.refreshLibrary(context)
        }
        metaOk || wroteArt
    }

    private fun downloadToFile(urlStr: String, dest: File): Boolean = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "HydraAndroid/5.0")
        }
        try {
            if (conn.responseCode !in 200..299) return false
            val tmp = File(dest.parentFile, "${dest.name}.tmp")
            conn.inputStream.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            if (tmp.length() < 512L) {
                tmp.delete()
                return false
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            true
        } finally {
            conn.disconnect()
        }
    }.getOrDefault(false)
}
