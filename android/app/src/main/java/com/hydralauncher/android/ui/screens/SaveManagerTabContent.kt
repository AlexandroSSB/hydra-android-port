package com.hydralauncher.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydralauncher.android.core.DroidDeckBridge
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.LibraryGame
import com.hydralauncher.android.core.SaveBackupEntry
import com.hydralauncher.android.core.SaveBackupHelper
import com.hydralauncher.android.core.SaveFolderInfo
import com.hydralauncher.android.core.StorageHelper
import com.hydralauncher.android.core.formatBytes
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SaveManagerTabContent(
    repo: HydraRepository,
    game: LibraryGame,
    listState: LazyListState,
    isCompact: Boolean,
    isEs: Boolean,
    tabFocus: FocusRequester? = null,
    firstItemFocus: FocusRequester? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val gameFolder = remember(game.executablePath, game.installedPath) {
        game.executablePath?.takeIf { it.isNotBlank() }?.let { File(it).parent }
            ?: game.installedPath?.takeIf { it.isNotBlank() }
    }

    var prefixPath by remember { mutableStateOf<String?>(null) }
    var bridgeStagedDir by remember { mutableStateOf<File?>(null) }
    var bridgeFileCount by remember { mutableStateOf(0) }
    var bridgeBytes by remember { mutableStateOf(0L) }
    var cloudStatus by remember { mutableStateOf<String?>(null) }
    var folders by remember { mutableStateOf<List<SaveFolderInfo>>(emptyList()) }
    var backups by remember { mutableStateOf<List<SaveBackupEntry>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }

    suspend fun reload() {
        val staged = DroidDeckBridge.stagePrefixSaves(ctx, gameFolder, game.shop, game.objectId)
        withContext(Dispatchers.IO) {
            val info = DroidDeckBridge.getGameInfo(ctx, folder = gameFolder, shop = game.shop, objectId = game.objectId)
            prefixPath = staged?.first?.prefixPath ?: info?.protonPrefix
            bridgeStagedDir = staged?.second
            bridgeFileCount = staged?.first?.fileCount ?: 0
            bridgeBytes = staged?.first?.totalBytes ?: 0L
            folders = SaveBackupHelper.scanSaveFolders(gameFolder, bridgeStagedDir?.absolutePath ?: prefixPath)
            backups = SaveBackupHelper.listBackups(ctx, game.shop, game.objectId)
        }
    }

    LaunchedEffect(game.id, gameFolder) { reload() }
    BindRightStickScroll(listState)

    val exportFocus = firstItemFocus ?: remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }
    val cloudFocus = remember { FocusRequester() }
    val achFocus = remember { FocusRequester() }
    val folderFocus = remember { FocusRequester() }

    LazyColumn(
        state = listState,
        modifier = Modifier.height(if (isCompact) 245.dp else 240.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "saves_status") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(HydraColors.Surface)
                    .border(1.dp, HydraColors.Border, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    when {
                        bridgeStagedDir != null ->
                            if (isEs) "Puente DroidDeck activo: $bridgeFileCount archivos (${formatBytes(bridgeBytes)})"
                            else "DroidDeck bridge active: $bridgeFileCount files (${formatBytes(bridgeBytes)})"
                        prefixPath == null ->
                            if (isEs) "Prefijo Proton: no creado aún en DroidDeck"
                            else "Proton prefix: not created yet in DroidDeck"
                        else ->
                            if (isEs) "Actualiza DroidDeck para acceso directo al prefijo Proton"
                            else "Update DroidDeck to enable direct Proton prefix save bridge"
                    },
                    color = if (bridgeStagedDir != null) HydraColors.TealBright else HydraColors.Warning,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (isEs) "Carpetas: ${folders.size}  •  Copias .zip: ${backups.size}"
                    else "Save folders: ${folders.size}  •  .zip backups: ${backups.size}",
                    color = HydraColors.Body,
                    fontSize = 11.sp,
                )
                cloudStatus?.let { st ->
                    Text(st, color = HydraColors.TealBright, fontSize = 10.sp)
                }
            }
        }

        item(key = "saves_actions") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallActionBtn(
                    Icons.Default.CloudUpload,
                    if (isEs) "Exportar copia .zip" else "Export .zip Backup",
                    HydraColors.TealBright,
                    enabled = !busy && (folders.isNotEmpty() || bridgeStagedDir != null),
                    focusRequester = exportFocus,
                    upFocus = tabFocus,
                    rightFocus = if (backups.isNotEmpty()) restoreFocus else cloudFocus,
                ) {
                    busy = true
                    scope.launch {
                        val toExport = if (bridgeStagedDir != null && File(bridgeStagedDir!!, "drive_c").isDirectory) {
                            listOf(SaveFolderInfo(File(bridgeStagedDir!!, "drive_c").absolutePath, "drive_c", bridgeBytes, System.currentTimeMillis()))
                        } else folders
                        SaveBackupHelper.exportZip(ctx, game.shop, game.objectId, toExport)
                            .onSuccess { entry ->
                                repo.showToast(if (isEs) "Guardado: ${entry.fileName}" else "Saved: ${entry.fileName}")
                                reload()
                            }
                            .onFailure { repo.showToast(it.message ?: "Backup failed") }
                        busy = false
                    }
                }
                val latest = backups.firstOrNull()
                if (latest != null) {
                    SmallActionBtn(
                        Icons.Default.CloudDownload,
                        if (isEs) "Restaurar en DroidDeck" else "Restore to DroidDeck",
                        HydraColors.Warning,
                        enabled = !busy,
                        focusRequester = restoreFocus,
                        upFocus = tabFocus,
                        leftFocus = exportFocus,
                        rightFocus = cloudFocus,
                    ) {
                        busy = true
                        scope.launch {
                            val pushed = DroidDeckBridge.pushPrefixSavesZip(ctx, File(latest.zipPath), gameFolder, game.shop, game.objectId)
                            if (pushed != null) {
                                repo.showToast(
                                    if (isEs) "Restaurados $pushed archivos en DroidDeck"
                                    else "Restored $pushed files into DroidDeck prefix",
                                )
                                reload()
                            } else {
                                val target = File(gameFolder ?: SaveBackupHelper.backupRoot(ctx).absolutePath, "_RestoredSaves")
                                SaveBackupHelper.restoreZip(latest.zipPath, target)
                                    .onSuccess { n ->
                                        repo.showToast(
                                            if (isEs) "Restaurados $n archivos en ${target.name}"
                                            else "Restored $n files to ${target.name}",
                                        )
                                    }
                                    .onFailure { repo.showToast(it.message ?: "Restore failed") }
                            }
                            busy = false
                        }
                    }
                }
                SmallActionBtn(
                    Icons.Default.Sync,
                    if (isEs) "Sincronizar Hydra Cloud v2" else "Sync Hydra Cloud v2",
                    HydraColors.TealBright,
                    enabled = !busy,
                    focusRequester = cloudFocus,
                    upFocus = tabFocus,
                    leftFocus = if (backups.isNotEmpty()) restoreFocus else exportFocus,
                    rightFocus = achFocus,
                ) {
                    busy = true
                    scope.launch {
                        val staged = bridgeStagedDir ?: DroidDeckBridge.stagePrefixSaves(ctx, gameFolder, game.shop, game.objectId)?.second
                        repo.cloudSaveOverview(game.shop, game.objectId, staged?.absolutePath)
                            .onSuccess { ov ->
                                val ok = ov["ok"]?.jsonPrimitive?.booleanOrNull == true
                                if (!ok) {
                                    val err = ov["error"]?.jsonPrimitive?.contentOrNull
                                    cloudStatus = when (err) {
                                        "not_logged_in" -> if (isEs) "Inicia sesión en Hydra Cloud" else "Sign in to Hydra Cloud first"
                                        "no_subscription" -> if (isEs) "Requiere suscripción Hydra Cloud" else "Requires Hydra Cloud subscription"
                                        else -> err
                                    }
                                } else {
                                    repo.cloudSaveSync(game.shop, game.objectId, staged?.absolutePath)
                                        .onSuccess { res ->
                                            val action = res["action"]?.jsonPrimitive?.contentOrNull ?: "synced"
                                            if (staged != null && (action.contains("restore", true) || action.contains("download", true))) {
                                                DroidDeckBridge.pushStagedPrefixDir(ctx, staged, gameFolder, game.shop, game.objectId)
                                            }
                                            cloudStatus = "Hydra Cloud v2: $action"
                                            repo.showToast("Hydra Cloud v2: $action")
                                        }
                                        .onFailure {
                                            cloudStatus = it.message
                                            repo.showToast(it.message ?: "Cloud sync failed")
                                        }
                                }
                            }
                            .onFailure {
                                cloudStatus = it.message
                                repo.showToast(it.message ?: "Cloud overview failed")
                            }
                        busy = false
                    }
                }
                SmallActionBtn(
                    Icons.Default.EmojiEvents,
                    if (isEs) "Escanear logros locales" else "Scan Local Achievements",
                    HydraColors.Muted,
                    enabled = !busy,
                    focusRequester = achFocus,
                    upFocus = tabFocus,
                    leftFocus = cloudFocus,
                    rightFocus = folderFocus,
                ) {
                    busy = true
                    scope.launch {
                        val staged = bridgeStagedDir ?: DroidDeckBridge.stagePrefixSaves(ctx, gameFolder, game.shop, game.objectId)?.second
                        repo.scanLocalAchievements(game.shop, game.objectId, gameFolder, staged?.absolutePath)
                            .onSuccess { count ->
                                repo.showToast(
                                    if (isEs) "Logros desbloqueados detectados: $count"
                                    else "Detected unlocked achievements: $count",
                                )
                            }
                            .onFailure { repo.showToast(it.message ?: "Scan failed") }
                        busy = false
                    }
                }
                SmallActionBtn(
                    Icons.Default.FolderOpen,
                    if (isEs) "Carpeta de copias" else "Open Backups Folder",
                    HydraColors.Muted,
                    focusRequester = folderFocus,
                    upFocus = tabFocus,
                    leftFocus = achFocus,
                ) {
                    StorageHelper.openFolderInFileManager(ctx, SaveBackupHelper.backupRoot(ctx).absolutePath)
                }
            }
        }

        folders.forEachIndexed { idx, f ->
            item(key = "sf_$idx") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(HydraColors.Surface)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(f.label, color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(formatBytes(f.sizeBytes), color = HydraColors.Subtle, fontSize = 10.sp)
                }
            }
        }
    }
}
