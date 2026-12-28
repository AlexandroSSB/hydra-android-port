package com.hydralauncher.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydralauncher.android.core.DroidDeckBridge
import com.hydralauncher.android.core.DroidDeckCapabilities
import com.hydralauncher.android.core.DroidDeckGameInfo
import com.hydralauncher.android.core.HydraRepository
import com.hydralauncher.android.core.LibraryGame
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerStepperRow
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyListFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DroidDeckCompatTabContent(
    repo: HydraRepository,
    game: LibraryGame,
    listState: LazyListState,
    isCompact: Boolean,
    isEs: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    tabFocus: FocusRequester? = null,
    firstItemFocus: FocusRequester? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val folderPath = remember(game.executablePath, game.installedPath) {
        game.executablePath?.takeIf { it.isNotBlank() }?.let { File(it).parent }
            ?: game.installedPath?.takeIf { it.isNotBlank() }
    }

    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var caps by remember { mutableStateOf<DroidDeckCapabilities?>(null) }
    var info by remember { mutableStateOf<DroidDeckGameInfo?>(null) }

    var protonId by remember { mutableStateOf("") }
    var fexPreset by remember { mutableStateOf("") }
    var syncBackend by remember { mutableStateOf("") }
    var resolution by remember { mutableStateOf("") }
    var noSteam by remember { mutableStateOf(false) }
    var directController by remember { mutableStateOf(true) }
    var mangoapp by remember { mutableStateOf(true) }
    var launchOptions by remember { mutableStateOf("") }
    var envMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(game.id, folderPath) {
        loading = true
        withContext(Dispatchers.IO) {
            caps = DroidDeckBridge.listCapabilities(ctx)
            info = if (!folderPath.isNullOrBlank()) {
                DroidDeckBridge.getGameInfo(ctx, folder = folderPath, shop = game.shop, objectId = game.objectId)
            } else {
                DroidDeckBridge.getGameInfo(ctx, shop = game.shop, objectId = game.objectId)
            }
        }
        info?.let { g ->
            protonId = g.protonId.orEmpty()
            fexPreset = g.fexPreset.orEmpty()
            syncBackend = g.syncBackend.orEmpty()
            resolution = g.resolution.orEmpty()
            noSteam = g.noSteam
            directController = g.directController
            mangoapp = g.mangoapp
            launchOptions = g.launchOptions
            envMap = g.env
        }
        loading = false
    }

    val protonChoices = remember(caps) {
        listOf("" to (if (isEs) "Predeterminado" else "Default")) +
            caps?.protons.orEmpty().map { it.id to it.name }
    }
    val fexChoices = remember(caps) {
        val list = caps?.fexPresets.orEmpty().map { it.id to it.label }
        if (list.isEmpty()) listOf("" to "Default") else list
    }
    val syncChoices = remember(caps) {
        listOf("") + caps?.syncBackends.orEmpty().ifEmpty { listOf("ntsync", "fsync", "esync", "wineserver") }
    }
    val resChoices = remember(caps) {
        listOf("") + caps?.resolutions.orEmpty()
    }

    fun stepChoice(list: List<String>, current: String, delta: Int): String {
        if (list.isEmpty()) return current
        val idx = list.indexOf(current).coerceAtLeast(0)
        return list[(idx + delta + list.size) % list.size]
    }

    fun applyConfig() {
        val targetFolder = info?.folder ?: folderPath
        saving = true
        scope.launch {
            val updated = withContext(Dispatchers.IO) {
                DroidDeckBridge.setGameConfig(
                    context = ctx,
                    folder = targetFolder,
                    shop = game.shop,
                    objectId = game.objectId,
                    protonId = protonId,
                    fexPreset = fexPreset,
                    syncBackend = syncBackend,
                    resolution = resolution,
                    noSteam = noSteam,
                    directController = directController,
                    mangoapp = mangoapp,
                    launchOptions = launchOptions,
                    env = envMap,
                )
            }
            saving = false
            if (updated != null && updated.found) {
                info = updated
                repo.showToast(if (isEs) "Configuración sincronizada con DroidDeck" else "Saved to DroidDeck")
            } else {
                repo.showToast(if (isEs) "Juego no indexado en DroidDeck todavía" else "Game not indexed in DroidDeck yet")
            }
        }
    }

    if (loading) {
        Box(modifier = Modifier.fillMaxWidth().height(if (isCompact) 245.dp else 240.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = HydraColors.Teal, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        }
        return
    }

    val bridgeMissing = caps == null
    if (bridgeMissing) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 245.dp else 240.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(HydraColors.Surface)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.SportsEsports, null, tint = HydraColors.Warning, modifier = Modifier.size(24.dp))
                Text(
                    if (isEs) "Puente DroidDeck no disponible. Actualiza DroidDeck para ajustar Proton, FEX y HUD por juego."
                    else "DroidDeck bridge unavailable. Update DroidDeck to configure per-game Proton, FEX, and HUD.",
                    color = HydraColors.Body,
                    fontSize = 12.sp,
                )
            }
        }
        return
    }

    val presetChips = listOf(
        "DXVK_HUD" to "fps",
        "PROTON_USE_WINED3D" to "1",
        "VKD3D_CONFIG" to "dxr11",
        "PROTON_LOG" to "1",
    )

    val listCoord = rememberLazyListFocusCoordinator(listState)
    val protonFocus = firstItemFocus ?: listCoord.requesterFor(0)
    val fexFocus = remember { FocusRequester() }
    val syncFocus = remember { FocusRequester() }
    val resFocus = remember { FocusRequester() }
    val toggleReqs = remember { List(3) { FocusRequester() } }
    val argsFocus = remember { FocusRequester() }
    val envReqs = remember { List(4) { FocusRequester() } }
    val saveFocus = remember { FocusRequester() }

    BindRightStickScroll(listState)

    LazyColumn(
        state = listState,
        modifier = Modifier.height(if (isCompact) 245.dp else 240.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "compat_proton") {
            val label = protonChoices.firstOrNull { it.first == protonId }?.second ?: protonId.ifEmpty { if (isEs) "Predeterminado" else "Default" }
            ControllerStepperRow(
                label = if (isEs) "Versión de Proton" else "Proton Version",
                valueText = label,
                subtitle = if (info?.found == true) "Scope: ${info?.scope}" else (if (isEs) "No indexado aún" else "Not indexed yet"),
                focusRequester = protonFocus,
                upFocus = tabFocus,
                downFocus = fexFocus,
                onStep = { d -> protonId = stepChoice(protonChoices.map { it.first }, protonId, d) },
            )
        }
        item(key = "compat_fex") {
            val label = fexChoices.firstOrNull { it.first == fexPreset }?.second ?: fexPreset.ifEmpty { "Default" }
            ControllerStepperRow(
                label = if (isEs) "Perfil FEX" else "FEX Preset",
                valueText = label,
                subtitle = if (isEs) "Emulación x86_64" else "x86_64 translation preset",
                focusRequester = fexFocus,
                upFocus = protonFocus,
                downFocus = syncFocus,
                onStep = { d -> fexPreset = stepChoice(fexChoices.map { it.first }, fexPreset, d) },
            )
        }
        item(key = "compat_sync") {
            ControllerStepperRow(
                label = if (isEs) "Backend Sync" else "Sync Backend",
                valueText = syncBackend.ifEmpty { if (isEs) "Auto" else "Auto" }.uppercase(),
                subtitle = "NTSYNC / FSYNC / ESYNC / WINESERVER",
                focusRequester = syncFocus,
                upFocus = fexFocus,
                downFocus = resFocus,
                onStep = { d -> syncBackend = stepChoice(syncChoices, syncBackend, d) },
            )
        }
        item(key = "compat_res") {
            ControllerStepperRow(
                label = if (isEs) "Resolución" else "Resolution",
                valueText = resolution.ifEmpty { if (isEs) "Nativa" else "Native" },
                subtitle = if (isEs) "Escala o tamaño fijo" else "Scale or fixed output",
                focusRequester = resFocus,
                upFocus = syncFocus,
                downFocus = toggleReqs[0],
                onStep = { d -> resolution = stepChoice(resChoices, resolution, d) },
            )
        }
        item(key = "compat_toggles") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToggleChip(
                    label = if (isEs) "HUD MangoApp (global): ${if (mangoapp) "ON" else "OFF"}" else "MangoApp HUD (global): ${if (mangoapp) "ON" else "OFF"}",
                    active = mangoapp,
                    focusRequester = toggleReqs[0],
                    upFocus = resFocus,
                    downFocus = argsFocus,
                    rightFocus = toggleReqs[1],
                ) { mangoapp = !mangoapp }
                ToggleChip(
                    label = if (isEs) "Sin cliente Steam: ${if (noSteam) "ON" else "OFF"}" else "NoSteam Direct: ${if (noSteam) "ON" else "OFF"}",
                    active = noSteam,
                    focusRequester = toggleReqs[1],
                    upFocus = resFocus,
                    downFocus = argsFocus,
                    leftFocus = toggleReqs[0],
                    rightFocus = toggleReqs[2],
                ) { noSteam = !noSteam }
                ToggleChip(
                    label = if (isEs) "Mando directo: ${if (directController) "ON" else "OFF"}" else "DirectController: ${if (directController) "ON" else "OFF"}",
                    active = directController,
                    focusRequester = toggleReqs[2],
                    upFocus = resFocus,
                    downFocus = argsFocus,
                    leftFocus = toggleReqs[1],
                ) { directController = !directController }
            }
        }
        item(key = "compat_args") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (isEs) "Opciones de lanzamiento" else "Launch Options", color = HydraColors.Body, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                ControllerTextField(
                    value = launchOptions,
                    onValueChange = { launchOptions = it },
                    placeholder = "-dx11 -skipintro",
                    dismissEditingSignal = dismissEditSignal,
                    focusRequester = argsFocus,
                    upFocus = toggleReqs[0],
                    downFocus = envReqs[0],
                    modifier = Modifier.fillMaxWidth(),
                    onEditingChanged = onEditingTextChange,
                )
            }
        }
        item(key = "compat_env_chips") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (isEs) "Variables de entorno rápidas" else "Quick Environment Presets", color = HydraColors.Body, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presetChips.forEachIndexed { idx, (k, v) ->
                        val active = envMap[k] == v
                        ToggleChip(
                            label = "$k=$v",
                            active = active,
                            focusRequester = envReqs[idx],
                            upFocus = argsFocus,
                            downFocus = saveFocus,
                            leftFocus = if (idx > 0) envReqs[idx - 1] else null,
                            rightFocus = if (idx < presetChips.lastIndex) envReqs[idx + 1] else null,
                        ) {
                            envMap = if (active) envMap - k else envMap + (k to v)
                        }
                    }
                }
            }
        }
        item(key = "compat_save") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionBtn(
                    Icons.Default.Check,
                    if (saving) (if (isEs) "Guardando..." else "Saving...") else (if (isEs) "Aplicar en DroidDeck" else "Apply to DroidDeck"),
                    HydraColors.TealBright,
                    enabled = !saving,
                    focusRequester = saveFocus,
                    upFocus = envReqs[0],
                ) { applyConfig() }
            }
        }
    }
}

@Composable
private fun ToggleChip(
    label: String,
    active: Boolean,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    leftFocus: FocusRequester? = null,
    rightFocus: FocusRequester? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .hydraFocusable(
                shape = RoundedCornerShape(8.dp),
                cornerRadius = 8.dp,
                focusRequester = focusRequester,
                upFocus = upFocus,
                downFocus = downFocus,
                leftFocus = leftFocus,
                rightFocus = rightFocus,
                onClick = onClick,
            )
            .background(if (active) HydraColors.TealSoft else HydraColors.Surface, RoundedCornerShape(8.dp))
            .border(1.dp, if (active) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            label,
            color = if (active) HydraColors.TealBright else HydraColors.Body,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
