package com.hydralauncher.android.ui.screens

import android.view.InputDevice
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.HydraLocale
import com.hydralauncher.android.ui.i18n.HydraSupportedLanguages
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.input.BindRightStickScroll
import com.hydralauncher.android.ui.input.ControllerTextField
import com.hydralauncher.android.ui.input.GamepadDiagEvent
import com.hydralauncher.android.ui.input.GamepadDiagnosticsBus
import com.hydralauncher.android.ui.input.RequestInitialFocus
import com.hydralauncher.android.ui.input.hydraFocusable
import com.hydralauncher.android.ui.input.rememberLazyListFocusCoordinator
import com.hydralauncher.android.ui.theme.HydraColors
import java.util.Locale

@Composable
fun GamepadDiagnosticsOverlay(
    isCompact: Boolean,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val closeFocus = remember { FocusRequester() }
    val axes by GamepadDiagnosticsBus.axes.collectAsState()
    val history = remember { mutableStateListOf<GamepadDiagEvent>() }

    val connectedDevices: List<String> = remember {
        InputDevice.getDeviceIds().toList().mapNotNull { id ->
            val d = InputDevice.getDevice(id) ?: return@mapNotNull null
            val src = d.sources
            val isPad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (isPad) "${d.name} (VID:%04X PID:%04X)".format(d.vendorId, d.productId) else null
        }
    }

    DisposableEffect(Unit) {
        GamepadDiagnosticsBus.active = true
        onDispose { GamepadDiagnosticsBus.active = false }
    }

    LaunchedEffect(Unit) {
        GamepadDiagnosticsBus.events.collect { ev ->
            history.add(0, ev)
            if (history.size > 14) history.removeAt(history.lastIndex)
        }
    }

    RequestInitialFocus(closeFocus, Unit)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC060608))
            .padding(if (isCompact) 10.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.98f else 0.78f)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.SportsEsports, null, tint = HydraColors.TealBright, modifier = Modifier.size(20.dp))
                    Text(
                        if (isEs) "Diagnóstico de mando" else "Gamepad Diagnostics",
                        color = HydraColors.Muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            shape = RoundedCornerShape(8.dp),
                            cornerRadius = 8.dp,
                            focusRequester = closeFocus,
                            onClick = onDismiss,
                        )
                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(if (isEs) "Cerrar (B)" else "Close (B)", color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (isCompact) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DetectedDevicesCard(isEs, connectedDevices)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StickVisualizer("L-Stick", axes.lx, axes.ly)
                        StickVisualizer("R-Stick", axes.rx, axes.ry)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TriggerBar("LT", axes.lt)
                            TriggerBar("RT", axes.rt)
                        }
                    }
                    EventsHistoryPanel(isEs, history, Modifier.weight(1f))
                }
            } else {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1.1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        DetectedDevicesCard(isEs, connectedDevices)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StickVisualizer("L-Stick", axes.lx, axes.ly)
                            StickVisualizer("R-Stick", axes.rx, axes.ry)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TriggerBar("LT", axes.lt)
                                TriggerBar("RT", axes.rt)
                            }
                        }
                        Text(
                            if (isEs) "Pulsa botones o mueve sticks/gatillos para comprobar entradas en tiempo real."
                            else "Press buttons or move sticks/triggers to verify live inputs.",
                            color = HydraColors.Subtle,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                    EventsHistoryPanel(isEs, history, Modifier.weight(0.9f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun DetectedDevicesCard(isEs: Boolean, connectedDevices: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(HydraColors.Surface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            if (isEs) "Mandos detectados (${connectedDevices.size})" else "Detected Gamepads (${connectedDevices.size})",
            color = HydraColors.TealBright,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        if (connectedDevices.isEmpty()) {
            Text(
                if (isEs) "Ningún mando detectado — pulsa cualquier botón para probar." else "No gamepad detected — press any button to test.",
                color = HydraColors.Subtle,
                fontSize = 11.sp,
            )
        } else {
            connectedDevices.forEach { d ->
                Text(d, color = HydraColors.Body, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun EventsHistoryPanel(
    isEs: Boolean,
    history: List<GamepadDiagEvent>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (isEs) "Últimos eventos de botones" else "Recent Button Events",
            color = HydraColors.Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(HydraColors.Surface)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (history.isEmpty()) {
                item {
                    Text(
                        if (isEs) "Esperando entradas..." else "Waiting for input...",
                        color = HydraColors.Subtle,
                        fontSize = 11.sp,
                    )
                }
            } else {
                items(history, key = { it.seq }) { ev ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "${ev.action.padEnd(4)}  ${ev.keyName} (${ev.keyCode})",
                            color = if (ev.action == "DOWN") HydraColors.TealBright else HydraColors.Subtle,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickVisualizer(label: String, x: Float, y: Float) {
    val accent = HydraColors.TealBright
    val border = HydraColors.BorderStrong
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(HydraColors.Surface)
                .border(1.dp, border, RoundedCornerShape(10.dp)),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.4f
                drawCircle(color = border, radius = r, center = Offset(cx, cy), style = Stroke(width = 1.5f))
                drawLine(color = border, start = Offset(cx - r, cy), end = Offset(cx + r, cy), strokeWidth = 1f)
                drawLine(color = border, start = Offset(cx, cy - r), end = Offset(cx, cy + r), strokeWidth = 1f)
                val px = cx + x.coerceIn(-1f, 1f) * r
                val py = cy + y.coerceIn(-1f, 1f) * r
                drawCircle(color = accent, radius = 6.dp.toPx(), center = Offset(px, py))
            }
        }
        Text(
            "$label ${String.format(Locale.US, "%.2f,%.2f", x, y)}",
            color = HydraColors.Body,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun TriggerBar(label: String, value: Float) {
    val v = value.coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text("${(v * 100).toInt()}%", color = HydraColors.TealBright, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        LinearProgressIndicator(
            progress = { v },
            color = HydraColors.TealBright,
            trackColor = HydraColors.DarkBackground,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
        )
    }
}

@Composable
fun LanguagePickerOverlay(
    currentPrefCode: String,
    isCompact: Boolean,
    dismissEditSignal: Pair<Int, Int>,
    onEditingTextChange: (Boolean) -> Unit,
    onSelect: (code: String, displayName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = S
    val isEs = s.lang == AppLang.ES
    val listState = rememberLazyListState()
    val listCoord = rememberLazyListFocusCoordinator(listState)
    val closeFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }

    val sysCode = remember { HydraLocale.resolveLangCode("auto") }
    val sysName = remember(sysCode) { HydraLocale.languageInfo(sysCode).nativeName }
    val allEntries = remember(sysName, isEs) {
        val autoLabel = if (isEs) "Sistema ($sysName)" else "System ($sysName)"
        listOf(Triple("auto", autoLabel, "AUTO")) +
            HydraSupportedLanguages.map { Triple(it.code, it.nativeName, it.code) }
    }
    val filtered = remember(allEntries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allEntries
        else allEntries.filter { (code, name, tag) ->
            name.lowercase().contains(q) || code.lowercase().contains(q) || tag.lowercase().contains(q)
        }
    }

    BindRightStickScroll(listState)
    RequestInitialFocus(closeFocus, Unit)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC060608))
            .padding(if (isCompact) 10.dp else 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.96f else 0.64f)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(14.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Language, null, tint = HydraColors.TealBright, modifier = Modifier.size(20.dp))
                    Text(
                        "${s.languageLabel} (${HydraSupportedLanguages.size})",
                        color = HydraColors.Muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .hydraFocusable(
                            shape = RoundedCornerShape(8.dp),
                            cornerRadius = 8.dp,
                            focusRequester = closeFocus,
                            downFocus = searchFocus,
                            onUpDown = { d -> d < 0 },
                            onLeftRight = { true },
                            onClick = onDismiss,
                        )
                        .background(HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("${s.close} (B)", color = HydraColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            ControllerTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = if (isEs) "Buscar idioma (ej. Español, 日本語, pt-BR)..." else "Filter languages (e.g. English, Español, 日本語, pt-BR)...",
                focusRequester = searchFocus,
                upFocus = closeFocus,
                onUpDown = { d -> if (d > 0 && filtered.isNotEmpty()) listCoord.moveTo(0, filtered.size) else false },
                onLeftRight = { true },
                dismissEditingSignal = dismissEditSignal,
                modifier = Modifier.fillMaxWidth(),
                onEditingChanged = onEditingTextChange,
                onExitDirection = { dir ->
                    if (dir > 0 && filtered.isNotEmpty()) listCoord.moveTo(0, filtered.size)
                    else runCatching { closeFocus.requestFocus() }
                },
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(filtered, key = { _, it -> it.first }) { idx, (code, name, tag) ->
                    val selected = currentPrefCode.equals(code, ignoreCase = true)
                    var focused by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .hydraFocusable(
                                shape = RoundedCornerShape(8.dp),
                                cornerRadius = 8.dp,
                                scaleOnFocus = 1.012f,
                                focusRequester = listCoord.requesterFor(idx),
                                onUpDown = { d ->
                                    when {
                                        d < 0 && idx == 0 -> runCatching { searchFocus.requestFocus() }.isSuccess
                                        d < 0 -> listCoord.moveTo(idx - 1, filtered.size)
                                        d > 0 && idx + 1 < filtered.size -> listCoord.moveTo(idx + 1, filtered.size)
                                        else -> true
                                    }
                                },
                                onLeftRight = { true },
                                onFocusStateChanged = { focused = it },
                                onClick = { onSelect(code, name) },
                            )
                            .background(
                                when {
                                    selected -> HydraColors.TealSoft
                                    focused -> HydraColors.SurfaceFocused
                                    else -> HydraColors.Surface
                                },
                                RoundedCornerShape(8.dp),
                            )
                            .border(
                                1.dp,
                                if (selected) HydraColors.Teal else HydraColors.Border,
                                RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (selected) {
                                Icon(Icons.Default.Check, null, tint = HydraColors.TealBright, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                name,
                                color = if (selected) HydraColors.TealBright else HydraColors.Muted,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                        Text(
                            tag,
                            color = HydraColors.Subtle,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}
