package com.hydralauncher.android.core

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PersistableBundle
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

data class ExternalRunner(
    val packageName: String,
    val label: String,
    val kind: String,
)

object StorageHelper {
    const val DROIDDECK_PACKAGE = "com.droiddeck.hydra"
    const val DROIDDECK_LEGACY_PACKAGE = "com.droiddeck.launcher"
    private const val DROIDDECK_FRONTEND = "com.droiddeck.launcher.FrontEndActivity"
    private const val DROIDDECK_LAUNCH_ACTION = "com.droiddeck.launcher.LAUNCH_GAME"
    private const val DROIDDECK_RUN_INSTALLER_ACTION = "com.droiddeck.launcher.RUN_INSTALLER"
    private const val DROIDDECK_EXTRA_PROGRAM = "program"
    private const val DROIDDECK_EXTRA_WINDOW = "window"
    private const val DROIDDECK_EXTRA_ARGS = "args"
    private const val DROIDDECK_EXTRA_DIR = "dir"
    private const val DROIDDECK_EXTRA_ENV = "env"
    private const val DROIDDECK_EXTRA_HYDRA_SHOP = "hydra_shop"
    private const val DROIDDECK_EXTRA_HYDRA_OBJECT_ID = "hydra_object_id"
    private const val DROIDDECK_EXTRA_CALLBACK_PACKAGE = "callback_package"
    private const val DROIDDECK_EXTRA_RETURN_ON_FAILURE = "return_on_failure"
    const val ZARCHIVER_PACKAGE = "ru.zdevs.zarchiver"
    private const val PREFERRED_SUBDIR = "JuegosPC"
    private const val FALLBACK_SUBDIR = "Games/Hydra"

    fun externalStorageRoot(): File = Environment.getExternalStorageDirectory()

    fun downloadsPublicDir(): File =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    fun isExternalStorageRoot(dir: File): Boolean {
        val rootPath = externalStorageRoot().absolutePath.trimEnd('/')
        val p = dir.absolutePath.trimEnd('/')
        return p == rootPath || p == "/sdcard"
    }

    private val KNOWN_RUNNERS = listOf(
        ExternalRunner(DROIDDECK_PACKAGE, "DroidDeck Hydra", "droiddeck"),
        ExternalRunner(DROIDDECK_LEGACY_PACKAGE, "DroidDeck", "droiddeck"),
        ExternalRunner("com.winlator", "Winlator", "winlator"),
        ExternalRunner("com.winlator.cmod", "Winlator CMOD", "winlator"),
        ExternalRunner("com.winlator.glibc", "Winlator Glibc", "winlator"),
        ExternalRunner("com.winlator.frost", "Winlator Frost", "winlator"),
        ExternalRunner("com.xiaoji.egggame", "GameHub", "gamehub"),
        ExternalRunner("com.micewine.emu", "MiceWine", "micewine"),
        ExternalRunner(ZARCHIVER_PACKAGE, "ZArchiver", "zarchiver"),
    )

    fun hasStorageAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun openAllFilesAccessSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val candidates = listOf(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ),
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
            for (intent in candidates) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) return true
            }
            return false
        }
        val details = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(details) }.isSuccess
    }

    fun defaultDownloadDir(): String {
        val extRoot = externalStorageRoot()
        val preferred = File(extRoot, PREFERRED_SUBDIR)
        if (preferred.exists() && preferred.isDirectory) {
            return preferred.absolutePath
        }
        val fallback = File(extRoot, FALLBACK_SUBDIR)
        if (!fallback.exists()) {
            runCatching { fallback.mkdirs() }
        }
        return if (fallback.exists()) {
            fallback.absolutePath
        } else {
            downloadsPublicDir().absolutePath
        }
    }

    fun storageRoots(context: Context): List<StorageRoot> {
        val roots = mutableListOf<StorageRoot>()
        val seen = mutableSetOf<String>()
        val extRoot = externalStorageRoot()
        val juegosPc = File(extRoot, PREFERRED_SUBDIR)
        if (juegosPc.exists() || hasStorageAccess(context)) {
            statPath(extRoot.absolutePath)?.let { (free, total) ->
                listOf(
                    StorageRoot("JuegosPC (DroidDeck)", juegosPc.absolutePath, free, total),
                    StorageRoot("Internal /Games/Hydra", File(extRoot, FALLBACK_SUBDIR).absolutePath, free, total),
                    StorageRoot("Internal /Download/Hydra", File(downloadsPublicDir(), "Hydra").absolutePath, free, total),
                ).forEach { root ->
                    if (seen.add(root.path)) roots.add(root)
                }
            }
        }
        context.getExternalFilesDirs(null).forEachIndexed { idx, dir ->
            if (idx > 0 && dir != null) {
                val state = runCatching { Environment.getExternalStorageState(dir) }.getOrNull()
                if (state != Environment.MEDIA_MOUNTED) return@forEachIndexed
                val abs = dir.absolutePath
                if (!abs.contains("/Android/data")) return@forEachIndexed
                val rootPath = abs.substringBefore("/Android/data")
                val targetPath = "$rootPath/JuegosPC"
                if (rootPath.isNotEmpty() && seen.add(targetPath)) {
                    statPath(rootPath)?.let { (free, total) ->
                        roots.add(StorageRoot("SD Card ($rootPath)", targetPath, free, total))
                    }
                }
            }
        }
        return roots
    }

    fun statPath(path: String): Pair<Long, Long>? = runCatching {
        var probe: File? = File(path)
        while (probe != null && !probe.exists()) {
            probe = probe.parentFile
        }
        val target = probe ?: Environment.getExternalStorageDirectory()
        val stat = StatFs(target.absolutePath)
        val total = stat.totalBytes
        if (total <= 0L) null else Pair(stat.availableBytes, total)
    }.getOrNull()

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    fun activeDroidDeckPackage(context: Context): String = when {
        isPackageInstalled(context, DROIDDECK_PACKAGE) -> DROIDDECK_PACKAGE
        isPackageInstalled(context, DROIDDECK_LEGACY_PACKAGE) -> DROIDDECK_LEGACY_PACKAGE
        else -> DROIDDECK_PACKAGE
    }

    fun isDroidDeckInstalled(context: Context): Boolean =
        isPackageInstalled(context, DROIDDECK_PACKAGE) || isPackageInstalled(context, DROIDDECK_LEGACY_PACKAGE)

    /**
     * Checks if the installed DroidDeck build supports direct 1-tap installer execution
     * via com.droiddeck.launcher.RUN_INSTALLER (no Desktop/Konsole roundtrip).
     */
    fun supportsDroidDeckDirectInstaller(context: Context): Boolean {
        if (!isDroidDeckInstalled(context)) return false
        val pkg = activeDroidDeckPackage(context)
        return runCatching {
            val probe = Intent(DROIDDECK_RUN_INSTALLER_ACTION).setPackage(pkg)
            context.packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY) != null
        }.getOrDefault(false)
    }

    fun detectExternalRunners(context: Context): List<ExternalRunner> =
        KNOWN_RUNNERS.filter { isPackageInstalled(context, it.packageName) }

    fun fileProviderUri(context: Context, file: File): Uri? = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()

    private fun copyToClipboard(context: Context, label: String, text: String, silent: Boolean = false) {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = ClipData.newPlainText(label, text)
            if (silent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
            cm?.setPrimaryClip(clip)
        }
    }

    private fun toDroidDeckGuestPath(hostPath: String): String {
        val normalized = hostPath.replace('\\', '/')
        val extRoot = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
        return when {
            normalized.startsWith("$extRoot/") -> "/root/Storage/" + normalized.removePrefix("$extRoot/")
            normalized == extRoot -> "/root/Storage"
            normalized.startsWith("/sdcard/") -> "/root/Storage/" + normalized.removePrefix("/sdcard/")
            normalized == "/sdcard" -> "/root/Storage"
            else -> normalized
        }
    }

    private fun cleanFolderName(raw: String): String {
        val stripped = raw
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        return stripped.ifEmpty { "Game" }
    }

    fun launchDroidDeck(context: Context): Boolean {
        val pm = context.packageManager
        val pkg = activeDroidDeckPackage(context)
        val intent = pm.getLaunchIntentForPackage(pkg)
            ?: pm.getLeanbackLaunchIntentForPackage(pkg)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Opens a PC game directly in DroidDeck:
     * 1. Writes/refreshes .hydra.json when auto-sync is enabled.
     * 2. If DroidDeck already indexes the folder in its roots, uses ACTION_VIEW so DroidDeck runs
     *    its full per-game Proton prefix, FEX preset, upscaler, resolution, and redist flow.
     * 3. Falls back to ACTION_RUN_INSTALLER with bridge extras for unindexed/standalone exes.
     */
    fun launchGameInDroidDeck(
        context: Context,
        executablePath: String?,
        steamAppId: String? = null,
        shop: String? = null,
        objectId: String? = null,
        title: String? = null,
        windowedMode: Boolean = false,
        extraEnv: Array<String>? = null,
    ): Boolean {
        if (!isDroidDeckInstalled(context)) return false
        val ddPkg = activeDroidDeckPackage(context)
        if (!executablePath.isNullOrBlank()) {
            val rawExe = File(executablePath)
            val exeFile = runCatching { rawExe.canonicalFile }.getOrDefault(rawExe)
            if (exeFile.isFile) {
                val gameDir = exeFile.parentFile
                if (gameDir != null && !shop.isNullOrBlank() && !objectId.isNullOrBlank() && DroidDeckSyncHelper.isAutoSyncEnabled(context)) {
                    DroidDeckSyncHelper.writeHydraMeta(gameDir, shop, objectId, title ?: gameDir.name, exeFile)
                }
                val uri = fileProviderUri(context, exeFile)
                val info = gameDir?.let { DroidDeckBridge.getGameInfo(context, folder = it.absolutePath) }
                val inLibrary = info?.inLibrary == true
                if (inLibrary && uri != null) {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/x-msdos-program")
                        setClassName(ddPkg, DROIDDECK_FRONTEND)
                        if (!shop.isNullOrBlank()) putExtra(DROIDDECK_EXTRA_HYDRA_SHOP, shop)
                        if (!objectId.isNullOrBlank()) putExtra(DROIDDECK_EXTRA_HYDRA_OBJECT_ID, objectId)
                        putExtra(DROIDDECK_EXTRA_CALLBACK_PACKAGE, context.packageName)
                        if (!extraEnv.isNullOrEmpty()) putExtra(DROIDDECK_EXTRA_ENV, extraEnv)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    if (runCatching { context.startActivity(viewIntent) }.isSuccess) return true
                }
                if (supportsDroidDeckDirectInstaller(context)) {
                    val directIntent = Intent(DROIDDECK_RUN_INSTALLER_ACTION).apply {
                        setClassName(ddPkg, DROIDDECK_FRONTEND)
                        if (uri != null) {
                            data = uri
                        }
                        putExtra(DROIDDECK_EXTRA_PROGRAM, exeFile.absolutePath)
                        putExtra(DROIDDECK_EXTRA_WINDOW, windowedMode)
                        gameDir?.absolutePath?.let { putExtra(DROIDDECK_EXTRA_DIR, it) }
                        if (!shop.isNullOrBlank()) putExtra(DROIDDECK_EXTRA_HYDRA_SHOP, shop)
                        if (!objectId.isNullOrBlank()) putExtra(DROIDDECK_EXTRA_HYDRA_OBJECT_ID, objectId)
                        putExtra(DROIDDECK_EXTRA_CALLBACK_PACKAGE, context.packageName)
                        if (!extraEnv.isNullOrEmpty()) putExtra(DROIDDECK_EXTRA_ENV, extraEnv)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    if (runCatching { context.startActivity(directIntent) }.isSuccess) return true
                }
                if (uri != null) {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/octet-stream")
                        setClassName(ddPkg, DROIDDECK_FRONTEND)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    if (runCatching { context.startActivity(intent) }.isSuccess) return true
                }
                copyToClipboard(context, "Hydra Game EXE", exeFile.absolutePath, silent = true)
            } else {
                // Bound .exe missing/moved; let caller trigger rescan or picker.
                return false
            }
        }
        if (!steamAppId.isNullOrBlank() && steamAppId.all { it.isDigit() }) {
            val intent = Intent(DROIDDECK_LAUNCH_ACTION).apply {
                setClassName(ddPkg, DROIDDECK_FRONTEND)
                putExtra("app_id", steamAppId)
                putExtra("game_source", "steam")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return launchDroidDeck(context)
    }

    fun resolveDroidDeckGuestPath(context: Context, hostPath: String): String {
        DroidDeckBridge.resolvePath(context, hostPath)?.let { return it.guestPath }
        return toDroidDeckGuestPath(hostPath)
    }

    fun resolveDroidDeckWindowsPath(context: Context, hostPath: String): String {
        DroidDeckBridge.resolvePath(context, hostPath)?.let { return it.windowsPath }
        val guestDest = toDroidDeckGuestPath(hostPath)
        return "Z:\\" + guestDest.trimStart('/').replace('/', '\\')
    }

    fun installerTargetWinPath(context: Context, installRoot: String, gameTitle: String): String {
        val cleanName = cleanFolderName(gameTitle)
        val destHost = File(installRoot.trimEnd('/'), cleanName).absolutePath
        return resolveDroidDeckWindowsPath(context, destHost)
    }

    private fun innoLangName(langCode: String): String = when (langCode.take(2).lowercase()) {
        "es" -> "spanish"
        "pt" -> "portuguese"
        "fr" -> "french"
        "de" -> "german"
        "it" -> "italian"
        "ru" -> "russian"
        "pl" -> "polish"
        else -> "english"
    }

    private fun writeInnoInf(
        context: Context,
        setupFile: File,
        cleanTitle: String,
        winDest: String,
        lang: String,
    ): String? {
        val dir = setupFile.parentFile ?: return null
        val infFile = File(dir, "hydra-install.inf")
        val content = buildString {
            appendLine("[Setup]")
            appendLine("Lang=$lang")
            appendLine("Dir=$winDest")
            appendLine("Group=$cleanTitle")
            appendLine("NoIcons=1")
            appendLine("Tasks=")
        }
        return runCatching {
            infFile.writeText(content)
            resolveDroidDeckWindowsPath(context, infFile.absolutePath)
        }.getOrNull()
    }

    private fun installerArgs(
        context: Context,
        setupFile: File,
        installRoot: String,
        gameTitle: String,
        installerKind: String,
        mode: String,
        langCode: String,
    ): Array<String> {
        val isSilent = mode == "silent"
        if (setupFile.extension.equals("msi", ignoreCase = true) || installerKind == "msi") {
            return if (isSilent) arrayOf("/qn", "/norestart") else arrayOf("/passive", "/norestart")
        }
        val winDest = installerTargetWinPath(context, installRoot, gameTitle)
        if (installerKind == "nsis") {
            return if (isSilent) arrayOf("/S", "/D=$winDest") else arrayOf("/D=$winDest")
        }
        val lang = innoLangName(langCode)
        val infWin = writeInnoInf(context, setupFile, cleanFolderName(gameTitle), winDest, lang)
        return buildList {
            if (isSilent) {
                add("/VERYSILENT")
                add("/SUPPRESSMSGBOXES")
                add("/SP-")
            }
            if (infWin != null) add("/LOADINF=$infWin")
            add("/DIR=$winDest")
            add("/NOICONS")
            add("/NORESTART")
            add("/LANG=$lang")
        }.toTypedArray()
    }

    fun launchInstallerInDroidDeck(
        context: Context,
        setupExePath: String,
        installRoot: String = defaultDownloadDir(),
        gameTitle: String = File(setupExePath).parentFile?.name ?: "Game",
        installerKind: String = "repack_inno",
        mode: String = "guided",
        shop: String? = null,
        objectId: String? = null,
        langCode: String = "en",
    ): Boolean {
        if (!isDroidDeckInstalled(context)) return false
        val rawFile = File(setupExePath)
        val setupFile = runCatching { rawFile.canonicalFile }.getOrDefault(rawFile)
        if (setupFile.isFile && supportsDroidDeckDirectInstaller(context)) {
            val ddPkg = activeDroidDeckPackage(context)
            val uri = fileProviderUri(context, setupFile)
            val args = installerArgs(context, setupFile, installRoot, gameTitle, installerKind, mode, langCode)
            val intent = Intent(DROIDDECK_RUN_INSTALLER_ACTION).apply {
                setClassName(ddPkg, DROIDDECK_FRONTEND)
                if (uri != null) {
                    data = uri
                }
                putExtra(DROIDDECK_EXTRA_PROGRAM, setupFile.absolutePath)
                putExtra(DROIDDECK_EXTRA_WINDOW, mode != "silent")
                if (args.isNotEmpty()) {
                    putExtra(DROIDDECK_EXTRA_ARGS, args)
                }
                setupFile.parentFile?.absolutePath?.let { putExtra(DROIDDECK_EXTRA_DIR, it) }
                if (!shop.isNullOrBlank()) putExtra(DROIDDECK_EXTRA_HYDRA_SHOP, shop)
                if (!objectId.isNullOrBlank()) putExtra(DROIDDECK_EXTRA_HYDRA_OBJECT_ID, objectId)
                putExtra(DROIDDECK_EXTRA_CALLBACK_PACKAGE, context.packageName)
                putExtra(DROIDDECK_EXTRA_RETURN_ON_FAILURE, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        copyToClipboard(context, "Hydra Repack Installer", setupFile.absolutePath, silent = true)
        return launchDroidDeck(context)
    }

    fun openInExternalRunner(context: Context, packageName: String, targetPath: String): Boolean {
        copyToClipboard(context, "Hydra Target Path", targetPath)
        val file = File(targetPath)
        if (packageName == ZARCHIVER_PACKAGE && file.exists()) {
            val uri = fileProviderUri(context, file)
            if (uri != null) {
                val mime = if (file.isDirectory) "resource/folder" else "*/*"
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    setPackage(packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (runCatching { context.startActivity(viewIntent) }.isSuccess) return true
            }
        }
        val pm = context.packageManager
        val launch = pm.getLaunchIntentForPackage(packageName)
            ?: pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    fun openFolderInFileManager(context: Context, folderPath: String): Boolean {
        copyToClipboard(context, "Hydra Game Folder", folderPath)
        if (isPackageInstalled(context, ZARCHIVER_PACKAGE)) {
            if (openInExternalRunner(context, ZARCHIVER_PACKAGE, folderPath)) return true
        }
        val file = File(folderPath)
        if (file.exists()) {
            val uri = fileProviderUri(context, file)
            if (uri != null) {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "resource/folder")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (runCatching { context.startActivity(intent) }.isSuccess) return true
            }
        }
        return false
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
