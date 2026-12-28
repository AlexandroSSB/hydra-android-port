package com.hydralauncher.android.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class SaveFolderInfo(
    val path: String,
    val label: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

data class SaveBackupEntry(
    val zipPath: String,
    val fileName: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

object SaveBackupHelper {
    fun backupRoot(context: Context): File {
        val base = File(StorageHelper.defaultDownloadDir(), "_HydraSaves")
        if (!base.exists()) runCatching { base.mkdirs() }
        return base
    }

    fun isPrefixReadable(prefixPath: String?): Boolean {
        if (prefixPath.isNullOrBlank()) return false
        val f = File(prefixPath)
        return runCatching { f.isDirectory && f.canRead() && f.listFiles() != null }.getOrDefault(false)
    }

    fun scanSaveFolders(gameFolder: String?, prefixPath: String?): List<SaveFolderInfo> {
        val out = mutableListOf<SaveFolderInfo>()
        fun addIfDir(dir: File, label: String) {
            if (!runCatching { dir.isDirectory && dir.canRead() }.getOrDefault(false)) return
            val (size, mtime) = folderSizeAndMtime(dir)
            if (size > 0L) out.add(SaveFolderInfo(dir.absolutePath, label, size, mtime))
        }
        if (!prefixPath.isNullOrBlank() && isPrefixReadable(prefixPath)) {
            val usersRoot = File(prefixPath, "drive_c/users")
            val userDir = listOf("steamuser", "xuser").map { File(usersRoot, it) }.firstOrNull { it.isDirectory }
            if (userDir != null) {
                addIfDir(File(userDir, "Documents"), "${userDir.name}/Documents")
                addIfDir(File(userDir, "Saved Games"), "${userDir.name}/Saved Games")
                addIfDir(File(userDir, "AppData/Roaming"), "${userDir.name}/AppData/Roaming")
                addIfDir(File(userDir, "AppData/Local"), "${userDir.name}/AppData/Local")
            }
        }
        if (!gameFolder.isNullOrBlank()) {
            val gf = File(gameFolder)
            listOf("Saved", "Saves", "SaveData", "save", "saves", "profiles").forEach { name ->
                addIfDir(File(gf, name), "Game/$name")
            }
        }
        return out
    }

    fun listBackups(context: Context, shop: String, objectId: String): List<SaveBackupEntry> {
        val prefix = "${shop}_${objectId}_"
        val dir = backupRoot(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".zip") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { SaveBackupEntry(it.absolutePath, it.name, it.length(), it.lastModified()) }
            .orEmpty()
    }

    suspend fun exportZip(
        context: Context,
        shop: String,
        objectId: String,
        folders: List<SaveFolderInfo>,
    ): Result<SaveBackupEntry> = withContext(Dispatchers.IO) {
        runCatching {
            require(folders.isNotEmpty()) { "No save folders to back up" }
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val zipFile = File(backupRoot(context), "${shop}_${objectId}_$ts.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                for (folder in folders) {
                    val root = File(folder.path)
                    if (!root.isDirectory) continue
                    val prefixName = folder.label.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    root.walkTopDown().filter { it.isFile }.forEach { f ->
                        val rel = f.relativeTo(root).path.replace('\\', '/')
                        val entry = ZipEntry("$prefixName/$rel")
                        zos.putNextEntry(entry)
                        FileInputStream(f).use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
            SaveBackupEntry(zipFile.absolutePath, zipFile.name, zipFile.length(), zipFile.lastModified())
        }
    }

    suspend fun restoreZip(zipPath: String, targetRoot: File): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val zip = File(zipPath)
            require(zip.isFile) { "Backup file missing" }
            if (!targetRoot.exists()) targetRoot.mkdirs()
            val canonicalRoot = targetRoot.canonicalPath.trimEnd('/') + "/"
            var count = 0
            ZipInputStream(FileInputStream(zip)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val out = File(targetRoot, entry.name)
                    if (!out.canonicalPath.startsWith(canonicalRoot)) {
                        zis.closeEntry()
                        continue
                    }
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { zis.copyTo(it) }
                    zis.closeEntry()
                    count++
                }
            }
            count
        }
    }

    private fun folderSizeAndMtime(dir: File): Pair<Long, Long> {
        var bytes = 0L
        var mtime = dir.lastModified()
        var count = 0
        runCatching {
            dir.walkTopDown().maxDepth(4).forEach { f ->
                if (count > 2000) return@forEach
                if (f.isFile) {
                    bytes += f.length()
                    if (f.lastModified() > mtime) mtime = f.lastModified()
                    count++
                }
            }
        }
        return bytes to mtime
    }
}
