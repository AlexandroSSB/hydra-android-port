package com.hydralauncher.android.core

import android.content.Context
import android.net.Uri
import android.os.Bundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ResolvedGuestPath(
    val hostPath: String,
    val guestPath: String,
    val windowsPath: String,
)

data class DroidDeckProton(
    val id: String,
    val name: String,
    val dir: String,
    val guestPath: String,
    val version: String,
    val valve: Boolean,
)

data class DroidDeckFexPreset(
    val id: String,
    val label: String,
)

data class DroidDeckCapabilities(
    val versionCode: Int,
    val versionName: String,
    val defaultProtonId: String?,
    val protons: List<DroidDeckProton>,
    val fexPresets: List<DroidDeckFexPreset>,
    val syncBackends: List<String>,
    val resolutions: List<String>,
    val mangoapp: Boolean,
    val mangoappScope: String,
)

data class PrefixSaveExport(
    val exists: Boolean,
    val scope: String,
    val prefixPath: String?,
    val zipUri: String?,
    val fileCount: Int,
    val totalBytes: Long,
    val truncated: Boolean,
)

data class DroidDeckGameInfo(
    val found: Boolean,
    val inLibrary: Boolean = false,
    val name: String,
    val folder: String?,
    val exe: String?,
    val guestDir: String?,
    val guestExe: String?,
    val appId: Long,
    val steamAppId: Int?,
    val scope: String?,
    val launchOptions: String,
    val protonPrefix: String?,
    val protonId: String?,
    val fexPreset: String?,
    val syncBackend: String?,
    val resolution: String?,
    val noSteam: Boolean,
    val directController: Boolean,
    val mangoapp: Boolean,
    val mangoappScope: String,
    val env: Map<String, String>,
)

object DroidDeckBridge {
    private const val RESULT_JSON = "json"
    private val json = Json { ignoreUnknownKeys = true }

    private fun authorityUri(context: Context): Uri =
        Uri.parse("content://${StorageHelper.activeDroidDeckPackage(context)}.hydra")

    private fun call(context: Context, method: String, extras: Bundle = Bundle()): JsonObject? {
        if (!StorageHelper.isDroidDeckInstalled(context)) return null
        val bundle = runCatching {
            context.contentResolver.call(authorityUri(context), method, null, extras)
        }.getOrNull() ?: return null
        val raw = bundle.getString(RESULT_JSON)?.takeIf { it.isNotBlank() } ?: return null
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        if (obj["ok"]?.jsonPrimitive?.booleanOrNull == false) return null
        return obj
    }

    fun resolvePath(context: Context, hostPath: String): ResolvedGuestPath? {
        val canonical = runCatching { File(hostPath).canonicalPath }.getOrDefault(hostPath)
        val res = call(context, "resolve_path", Bundle().apply { putString("hostPath", canonical) })
            ?: return null
        val guest = res.strOrNull("guestPath") ?: return null
        val win = res.strOrNull("windowsPath") ?: return null
        return ResolvedGuestPath(
            hostPath = res.strOrNull("hostPath") ?: canonical,
            guestPath = guest,
            windowsPath = win,
        )
    }

    fun listCapabilities(context: Context): DroidDeckCapabilities? {
        val res = call(context, "list_capabilities") ?: return null
        val protons = (res["protons"] as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            DroidDeckProton(
                id = o.strOrNull("id") ?: return@mapNotNull null,
                name = o.strOrNull("name") ?: o.strOrNull("id").orEmpty(),
                dir = o.strOrNull("dir").orEmpty(),
                guestPath = o.strOrNull("guestPath").orEmpty(),
                version = o.strOrNull("version").orEmpty(),
                valve = o["valve"]?.jsonPrimitive?.booleanOrNull == true,
            )
        }.orEmpty()
        val fex = (res["fexPresets"] as? JsonArray)?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            DroidDeckFexPreset(
                id = o.strOrNull("id").orEmpty(),
                label = o.strOrNull("label").orEmpty(),
            )
        }.orEmpty()
        val syncs = (res["syncBackends"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.contentOrNull
        }.orEmpty()
        val resolutions = (res["resolutions"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.contentOrNull
        }.orEmpty()
        return DroidDeckCapabilities(
            versionCode = res["versionCode"]?.jsonPrimitive?.intOrNull ?: 0,
            versionName = res.strOrNull("versionName").orEmpty(),
            defaultProtonId = res.strOrNull("defaultProtonId"),
            protons = protons,
            fexPresets = fex,
            syncBackends = syncs,
            resolutions = resolutions,
            mangoapp = res["mangoapp"]?.jsonPrimitive?.booleanOrNull ?: true,
            mangoappScope = res.strOrNull("mangoappScope") ?: "global",
        )
    }

    fun getGameInfo(
        context: Context,
        folder: String? = null,
        shop: String? = null,
        objectId: String? = null,
    ): DroidDeckGameInfo? {
        val extras = Bundle().apply {
            if (!folder.isNullOrBlank()) {
                val canonical = runCatching { File(folder).canonicalPath }.getOrDefault(folder)
                putString("folder", canonical)
            }
            if (!shop.isNullOrBlank()) putString("shop", shop)
            if (!objectId.isNullOrBlank()) putString("objectId", objectId)
        }
        val res = call(context, "get_game_info", extras) ?: return null
        return parseGameInfo(res)
    }

    fun setGameConfig(
        context: Context,
        folder: String? = null,
        shop: String? = null,
        objectId: String? = null,
        protonId: String? = null,
        fexPreset: String? = null,
        syncBackend: String? = null,
        resolution: String? = null,
        noSteam: Boolean? = null,
        directController: Boolean? = null,
        mangoapp: Boolean? = null,
        launchOptions: String? = null,
        env: Map<String, String?>? = null,
    ): DroidDeckGameInfo? {
        val extras = Bundle().apply {
            if (!folder.isNullOrBlank()) {
                val canonical = runCatching { File(folder).canonicalPath }.getOrDefault(folder)
                putString("folder", canonical)
            }
            if (!shop.isNullOrBlank()) putString("shop", shop)
            if (!objectId.isNullOrBlank()) putString("objectId", objectId)
            if (protonId != null) putString("protonId", protonId)
            if (fexPreset != null) putString("fexPreset", fexPreset)
            if (syncBackend != null) putString("syncBackend", syncBackend)
            if (resolution != null) putString("resolution", resolution)
            if (noSteam != null) putBoolean("noSteam", noSteam)
            if (directController != null) putBoolean("directController", directController)
            if (mangoapp != null) putBoolean("mangoapp", mangoapp)
            if (launchOptions != null) putString("launchOptions", launchOptions)
            if (env != null) {
                val envJson = buildJsonObject {
                    env.forEach { (k, v) -> if (v == null) put(k, kotlinx.serialization.json.JsonNull) else put(k, v) }
                }
                putString("env", envJson.toString())
            }
        }
        val res = call(context, "set_game_config", extras) ?: return null
        return parseGameInfo(res)
    }

    fun refreshLibrary(context: Context): Boolean =
        call(context, "refresh_library") != null

    fun registerGameRoot(context: Context, folderPath: String): Boolean {
        val canonical = runCatching { File(folderPath).canonicalPath }.getOrDefault(folderPath)
        val res = call(context, "register_game_root", Bundle().apply { putString("folder", canonical) })
        return res != null
    }

    fun exportPrefixSaves(
        context: Context,
        folder: String? = null,
        shop: String? = null,
        objectId: String? = null,
    ): PrefixSaveExport? {
        val extras = Bundle().apply {
            if (!folder.isNullOrBlank()) {
                val canonical = runCatching { File(folder).canonicalPath }.getOrDefault(folder)
                putString("folder", canonical)
            }
            if (!shop.isNullOrBlank()) putString("shop", shop)
            if (!objectId.isNullOrBlank()) putString("objectId", objectId)
        }
        val res = call(context, "export_prefix_saves", extras) ?: return null
        return PrefixSaveExport(
            exists = res["exists"]?.jsonPrimitive?.booleanOrNull == true,
            scope = res.strOrNull("scope").orEmpty(),
            prefixPath = res.strOrNull("prefixPath"),
            zipUri = res.strOrNull("zipUri"),
            fileCount = res["fileCount"]?.jsonPrimitive?.intOrNull ?: 0,
            totalBytes = res["totalBytes"]?.jsonPrimitive?.longOrNull ?: 0L,
            truncated = res["truncated"]?.jsonPrimitive?.booleanOrNull == true,
        )
    }

    suspend fun stagePrefixSaves(
        context: Context,
        folder: String? = null,
        shop: String,
        objectId: String,
    ): Pair<PrefixSaveExport, File>? = withContext(Dispatchers.IO) {
        val meta = exportPrefixSaves(context, folder, shop, objectId) ?: return@withContext null
        if (!meta.exists || meta.zipUri.isNullOrBlank()) return@withContext null
        val targetDir = File(context.cacheDir, "hydra_prefix/${shop}_$objectId")
        runCatching {
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()
            val canonRoot = targetDir.canonicalPath.trimEnd('/') + "/"
            context.contentResolver.openInputStream(Uri.parse(meta.zipUri))?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val out = File(targetDir, entry.name)
                        if (!out.canonicalPath.startsWith(canonRoot)) {
                            zis.closeEntry()
                            continue
                        }
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { zis.copyTo(it) }
                        zis.closeEntry()
                    }
                }
            } ?: return@withContext null
            meta to targetDir
        }.getOrNull()
    }

    suspend fun pushPrefixSavesZip(
        context: Context,
        zipFile: File,
        folder: String? = null,
        shop: String,
        objectId: String,
    ): Int? = withContext(Dispatchers.IO) {
        if (!zipFile.isFile) return@withContext null
        val extras = Bundle().apply {
            if (!folder.isNullOrBlank()) {
                val canonical = runCatching { File(folder).canonicalPath }.getOrDefault(folder)
                putString("folder", canonical)
            }
            putString("shop", shop)
            putString("objectId", objectId)
        }
        val prep = call(context, "prepare_prefix_import", extras) ?: return@withContext null
        val uriStr = prep.strOrNull("zipUri") ?: return@withContext null
        val wrote = runCatching {
            context.contentResolver.openOutputStream(Uri.parse(uriStr), "wt")?.use { out ->
                FileInputStream(zipFile).use { it.copyTo(out) }
            } != null
        }.getOrDefault(false)
        if (!wrote) return@withContext null
        val applied = call(context, "apply_prefix_saves", extras) ?: return@withContext null
        applied["restoredFiles"]?.jsonPrimitive?.intOrNull ?: 0
    }

    suspend fun pushStagedPrefixDir(
        context: Context,
        stagedPrefixDir: File,
        folder: String? = null,
        shop: String,
        objectId: String,
    ): Int? = withContext(Dispatchers.IO) {
        val driveC = File(stagedPrefixDir, "drive_c")
        if (!driveC.isDirectory) return@withContext null
        val tmpZip = File(context.cacheDir, "hydra_push_${shop}_$objectId.zip")
        try {
            val baseCanon = stagedPrefixDir.canonicalPath.trimEnd('/') + "/"
            ZipOutputStream(FileOutputStream(tmpZip)).use { zos ->
                driveC.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = f.canonicalPath.removePrefix(baseCanon).replace('\\', '/')
                    zos.putNextEntry(ZipEntry(rel))
                    FileInputStream(f).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            pushPrefixSavesZip(context, tmpZip, folder, shop, objectId)
        } finally {
            tmpZip.delete()
        }
    }

    private fun parseGameInfo(res: JsonObject): DroidDeckGameInfo {
        val found = res["found"]?.jsonPrimitive?.booleanOrNull == true
        val envMap = (res["env"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
            val value = (v as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            k to value
        }?.toMap().orEmpty()
        return DroidDeckGameInfo(
            found = found,
            inLibrary = res["inLibrary"]?.jsonPrimitive?.booleanOrNull == true,
            name = res.strOrNull("name").orEmpty(),
            folder = res.strOrNull("folder"),
            exe = res.strOrNull("exe"),
            guestDir = res.strOrNull("guestDir"),
            guestExe = res.strOrNull("guestExe"),
            appId = res["appId"]?.jsonPrimitive?.longOrNull ?: 0L,
            steamAppId = res["steamAppId"]?.jsonPrimitive?.intOrNull,
            scope = res.strOrNull("scope"),
            launchOptions = res.strOrNull("launchOptions").orEmpty(),
            protonPrefix = res.strOrNull("protonPrefix"),
            protonId = res.strOrNull("protonId"),
            fexPreset = res.strOrNull("fexPreset"),
            syncBackend = res.strOrNull("syncBackend"),
            resolution = res.strOrNull("resolution"),
            noSteam = res["noSteam"]?.jsonPrimitive?.booleanOrNull == true,
            directController = res["directController"]?.jsonPrimitive?.booleanOrNull ?: true,
            mangoapp = res["mangoapp"]?.jsonPrimitive?.booleanOrNull ?: true,
            mangoappScope = res.strOrNull("mangoappScope") ?: "global",
            env = envMap,
        )
    }

    private fun JsonObject.strOrNull(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString || it.content.isNotEmpty() }?.contentOrNull
            ?.takeIf { it.isNotEmpty() }
}
