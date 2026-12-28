package com.hydralauncher.android.ui.input

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.hydralauncher.android.ui.i18n.AppLang
import com.hydralauncher.android.ui.i18n.S
import com.hydralauncher.android.ui.theme.HydraColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

object HydraAudioFeedback {
    @Volatile
    var navSoundsEnabled: Boolean = false

    fun playFocusTick(view: View) {
        if (navSoundsEnabled) {
            runCatching { view.playSoundEffect(SoundEffectConstants.NAVIGATION_DOWN) }
        }
    }

    fun playConfirm(view: View) {
        if (navSoundsEnabled) {
            runCatching { view.playSoundEffect(SoundEffectConstants.CLICK) }
        }
    }
}

/**
 * Tracks whether any Hydra controller element currently holds focus.
 * Allows MainActivity to self-heal immediately if touch, overlay dismissal,
 * or activity resume ever leaves focus empty.
 */
object HydraFocusTracker {
    @Volatile
    private var focusedCount: Int = 0

    val hasFocus: Boolean
        get() = focusedCount > 0

    fun onFocusChanged(focused: Boolean) {
        focusedCount = if (focused) {
            focusedCount + 1
        } else {
            (focusedCount - 1).coerceAtLeast(0)
        }
    }

    fun reset() {
        focusedCount = 0
    }
}

/**
 * Deterministic vertical focus coordinator for LazyColumn lists.
 * Guarantees Up/Down movement across off-screen items without Compose's 2D spatial
 * focus search dropping focus or escaping into adjacent panes.
 */
class LazyListFocusCoordinator(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val itemIndexOffset: Int = 0,
) {
    private val requesters = mutableMapOf<Int, FocusRequester>()

    fun requesterFor(index: Int): FocusRequester =
        requesters.getOrPut(index) { FocusRequester() }

    fun moveTo(index: Int, count: Int): Boolean {
        if (index < 0 || index >= count) return false
        val targetListItem = index + itemIndexOffset
        val layoutInfo = listState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetListItem }
        val fullyVisible = visible != null &&
            visible.offset >= layoutInfo.viewportStartOffset &&
            visible.offset + visible.size <= layoutInfo.viewportEndOffset
        val existing = requesters[index]
        if (fullyVisible && existing != null && runCatching { existing.requestFocus() }.isSuccess) {
            return true
        }
        scope.launch {
            runCatching { listState.scrollToItem(targetListItem) }
            repeat(4) {
                withFrameNanos { }
                val req = requesters[index]
                if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                    return@launch
                }
            }
        }
        return true
    }
}

@Composable
fun rememberLazyListFocusCoordinator(
    listState: LazyListState,
    itemIndexOffset: Int = 0,
): LazyListFocusCoordinator {
    val scope = rememberCoroutineScope()
    return remember(listState, itemIndexOffset) {
        LazyListFocusCoordinator(listState, scope, itemIndexOffset)
    }
}

/**
 * Deterministic horizontal focus coordinator for LazyRow bars (filter bars, quick pills,
 * horizontal carousels). Eliminates the "stuck at right viewport edge" bug (e.g. NSFW chip)
 * by scrolling off-screen or clipped items into full view before requesting focus.
 */
class LazyRowFocusCoordinator(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
) {
    private val requesters = mutableMapOf<Int, FocusRequester>()

    fun requesterFor(index: Int): FocusRequester =
        requesters.getOrPut(index) { FocusRequester() }

    fun moveTo(index: Int, count: Int): Boolean {
        if (index < 0 || index >= count) return false
        val layoutInfo = listState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        val fullyVisible = visible != null &&
            visible.offset >= layoutInfo.viewportStartOffset &&
            visible.offset + visible.size <= layoutInfo.viewportEndOffset
        val existing = requesters[index]
        if (fullyVisible && existing != null && runCatching { existing.requestFocus() }.isSuccess) {
            return true
        }
        scope.launch {
            runCatching { listState.scrollToItem(index) }
            repeat(4) {
                withFrameNanos { }
                val req = requesters[index]
                if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                    return@launch
                }
            }
        }
        return true
    }

    /**
     * Handles Left/Right inside a LazyRow. Returns false at index 0 moving Left so focus
     * can naturally step into the left navigation rail; clamps at the right end.
     */
    fun handleHorizontal(index: Int, delta: Int, count: Int, allowLeftExit: Boolean = true): Boolean {
        if (delta < 0) {
            if (index > 0) return moveTo(index - 1, count)
            return !allowLeftExit
        } else {
            if (index + 1 < count) return moveTo(index + 1, count)
            return true
        }
    }
}

@Composable
fun rememberLazyRowFocusCoordinator(listState: LazyListState): LazyRowFocusCoordinator {
    val scope = rememberCoroutineScope()
    return remember(listState) { LazyRowFocusCoordinator(listState, scope) }
}

/**
 * Deterministic 2D focus coordinator for LazyVerticalGrid screens (Catalogue, Library).
 * Guarantees smooth Up/Down scrolling across off-screen rows and deterministic upward exit
 * from the top row straight into the filter/search bar.
 */
class LazyGridFocusCoordinator(
    private val gridState: LazyGridState,
    private val scope: CoroutineScope,
    var columns: Int,
) {
    private val requesters = mutableMapOf<Int, FocusRequester>()

    fun requesterFor(index: Int): FocusRequester =
        requesters.getOrPut(index) { FocusRequester() }

    fun moveTo(index: Int, count: Int): Boolean {
        if (index < 0 || index >= count) return false
        val layoutInfo = gridState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        val fullyVisible = visible != null &&
            visible.offset.y >= layoutInfo.viewportStartOffset &&
            visible.offset.y + visible.size.height <= layoutInfo.viewportEndOffset
        val existing = requesters[index]
        if (fullyVisible && existing != null && runCatching { existing.requestFocus() }.isSuccess) {
            return true
        }
        scope.launch {
            runCatching { gridState.scrollToItem(index) }
            repeat(4) {
                withFrameNanos { }
                val req = requesters[index]
                if (req != null && runCatching { req.requestFocus() }.isSuccess) {
                    return@launch
                }
            }
        }
        return true
    }

    fun handleVertical(index: Int, delta: Int, count: Int, onExitTop: () -> Boolean): Boolean {
        val cols = columns.coerceAtLeast(1)
        return if (delta < 0) {
            if (index < cols) {
                onExitTop()
            } else {
                moveTo(index - cols, count)
            }
        } else {
            val next = index + cols
            when {
                next < count -> moveTo(next, count)
                index / cols < (count - 1) / cols -> moveTo(count - 1, count)
                else -> true
            }
        }
    }

    fun handleHorizontal(index: Int, delta: Int, count: Int, allowLeftExit: Boolean = true): Boolean {
        val cols = columns.coerceAtLeast(1)
        val col = index % cols
        return if (delta < 0) {
            if (col > 0) moveTo(index - 1, count) else !allowLeftExit
        } else {
            if (col + 1 < cols && index + 1 < count) moveTo(index + 1, count) else true
        }
    }
}

@Composable
fun rememberLazyGridFocusCoordinator(
    gridState: LazyGridState,
    columns: Int,
): LazyGridFocusCoordinator {
    val scope = rememberCoroutineScope()
    return remember(gridState) { LazyGridFocusCoordinator(gridState, scope, columns) }.also {
        it.columns = columns
    }
}

data class GamepadDiagEvent(
    val keyName: String,
    val keyCode: Int,
    val action: String,
    val deviceName: String,
    val seq: Long,
)

data class GamepadAxesSnapshot(
    val lx: Float = 0f,
    val ly: Float = 0f,
    val rx: Float = 0f,
    val ry: Float = 0f,
    val lt: Float = 0f,
    val rt: Float = 0f,
    val deviceName: String = "",
)

object GamepadDiagnosticsBus {
    @Volatile
    var active: Boolean = false

    private var seqCounter = 0L
    private val _events = MutableSharedFlow<GamepadDiagEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<GamepadDiagEvent> = _events

    private val _axes = MutableStateFlow(GamepadAxesSnapshot())
    val axes: StateFlow<GamepadAxesSnapshot> = _axes.asStateFlow()

    fun emitKey(ev: KeyEvent) {
        if (!active) return
        val name = KeyEvent.keyCodeToString(ev.keyCode).removePrefix("KEYCODE_")
        val act = if (ev.action == KeyEvent.ACTION_DOWN) "DOWN" else "UP"
        val dev = ev.device?.name ?: "Input"
        _events.tryEmit(GamepadDiagEvent(name, ev.keyCode, act, dev, ++seqCounter))
    }

    fun emitMotion(ev: MotionEvent) {
        if (!active) return
        val dev = ev.device
        val hasRz = dev?.getMotionRange(MotionEvent.AXIS_RZ, ev.source) != null
        val rx = if (hasRz) ev.getAxisValue(MotionEvent.AXIS_Z) else ev.getAxisValue(MotionEvent.AXIS_RX)
        val ry = if (hasRz) ev.getAxisValue(MotionEvent.AXIS_RZ) else ev.getAxisValue(MotionEvent.AXIS_RY)
        val lt = maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
        val rt = maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))
        _axes.value = GamepadAxesSnapshot(
            lx = ev.getAxisValue(MotionEvent.AXIS_X),
            ly = ev.getAxisValue(MotionEvent.AXIS_Y),
            rx = rx,
            ry = ry,
            lt = lt,
            rt = rt,
            deviceName = dev?.name ?: "Gamepad",
        )
    }
}

class ControllerEditHost {
    private var activeOwner: Any? = null
    private var activeDismiss: ((Int) -> Unit)? = null

    val hasActiveOwner: Boolean
        get() = activeOwner != null

    fun activate(owner: Any, onDismiss: (Int) -> Unit) {
        val prevOwner = activeOwner
        val prevDismiss = activeDismiss
        activeOwner = owner
        activeDismiss = onDismiss
        if (prevOwner != null && prevOwner !== owner) {
            prevDismiss?.invoke(0)
        }
    }

    fun clear(owner: Any) {
        if (activeOwner === owner) {
            activeOwner = null
            activeDismiss = null
        }
    }

    fun dismissCurrent(dir: Int): Boolean {
        val d = activeDismiss ?: return false
        d(dir)
        return true
    }
}

val LocalControllerEditHost = compositionLocalOf { ControllerEditHost() }

class ControllerScrollBus {
    private val _scrollEvents = MutableSharedFlow<Float>(extraBufferCapacity = 32)
    val scrollEvents: SharedFlow<Float> = _scrollEvents

    fun emitDelta(px: Float) {
        _scrollEvents.tryEmit(px)
    }
}

val LocalControllerScrollBus = compositionLocalOf { ControllerScrollBus() }

@Composable
fun BindRightStickScroll(scrollableState: ScrollableState, enabled: Boolean = true) {
    val bus = LocalControllerScrollBus.current
    val scope = rememberCoroutineScope()
    DisposableEffect(bus, scrollableState, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val job = scope.launch {
            bus.scrollEvents.collect { deltaPx ->
                coroutineContext.ensureActive()
                try {
                    scrollableState.scrollBy(deltaPx)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // Ignore transient scroll failures when layout swaps mid-frame.
                }
            }
        }
        onDispose { job.cancel() }
    }
}

/**
 * Retries requesting focus across up to 4 frames so LazyColumn / LazyVerticalGrid
 * items reliably receive initial controller focus immediately on screen entry.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RequestInitialFocus(requester: FocusRequester, vararg keys: Any?, enabled: Boolean = true) {
    val inputModeManager = LocalInputModeManager.current
    LaunchedEffect(enabled, *keys) {
        if (!enabled) return@LaunchedEffect
        repeat(4) { attempt ->
            withFrameNanos { }
            if (attempt > 0) delay(55L)
            inputModeManager.requestInputMode(InputMode.Keyboard)
            val ok = runCatching { requester.requestFocus() }.isSuccess
            if (ok) return@LaunchedEffect
        }
    }
}

class AnalogStickNavigator(
    private val onDirection: (FocusDirection) -> Unit,
    private val onRightStickScroll: (Float) -> Unit,
    private val onTriggerStep: (Int) -> Unit = {},
) {
    private val handler = Handler(Looper.getMainLooper())
    private var activeDir: FocusDirection? = null
    private var heldRepeatCount: Int = 0
    private var lastReleasedDir: FocusDirection? = null
    private var lastReleasedAtMs: Long = 0L
    private var lastStepAtMs: Long = 0L
    private var activeRightY: Float = 0f
    private var ltHeld = false
    private var rtHeld = false

    private val repeatDirRunnable = object : Runnable {
        override fun run() {
            activeDir?.let {
                val now = SystemClock.uptimeMillis()
                val interval = if (heldRepeatCount >= FAST_REPEAT_AFTER) FAST_REPEAT_MS else REPEAT_MS
                if (now - lastStepAtMs >= interval - 10L) {
                    lastStepAtMs = now
                    heldRepeatCount++
                    onDirection(it)
                }
                val nextInterval = if (heldRepeatCount >= FAST_REPEAT_AFTER) FAST_REPEAT_MS else REPEAT_MS
                handler.postDelayed(this, nextInterval)
            }
        }
    }

    private fun curvedScrollDelta(rawY: Float): Float {
        val mag = abs(rawY)
        if (mag <= RIGHT_DEADZONE) return 0f
        val norm = ((mag - RIGHT_DEADZONE) / (1f - RIGHT_DEADZONE)).coerceIn(0f, 1f)
        return sign(rawY) * norm.pow(1.65f) * SCROLL_PX_MAX_PER_TICK
    }

    private val repeatScrollRunnable = object : Runnable {
        override fun run() {
            val delta = curvedScrollDelta(activeRightY)
            if (delta != 0f) {
                onRightStickScroll(delta)
                handler.postDelayed(this, SCROLL_TICK_MS)
            }
        }
    }

    private fun isOpposite(a: FocusDirection?, b: FocusDirection?): Boolean =
        (a == FocusDirection.Left && b == FocusDirection.Right) ||
            (a == FocusDirection.Right && b == FocusDirection.Left) ||
            (a == FocusDirection.Up && b == FocusDirection.Down) ||
            (a == FocusDirection.Down && b == FocusDirection.Up)

    fun handleMotionEvent(event: MotionEvent): Boolean {
        val isGamepad = (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
        if (!isGamepad) return false
        if (event.action == MotionEvent.ACTION_CANCEL) {
            cancel()
            return true
        }
        if (event.action != MotionEvent.ACTION_MOVE) return false

        val now = SystemClock.uptimeMillis()
        val lx = axisWithDeadzone(event, MotionEvent.AXIS_X, DEADZONE)
        val ly = axisWithDeadzone(event, MotionEvent.AXIS_Y, DEADZONE)
        val ax = abs(lx)
        val ay = abs(ly)

        // Hysteresis + 1.25x dominant axis to prevent diagonal chatter near rest/corners.
        var nextDir = when (activeDir) {
            FocusDirection.Left -> if (lx <= -RELEASE_THRESHOLD && ax >= ay * 0.9f) FocusDirection.Left else pickPressedDir(lx, ly)
            FocusDirection.Right -> if (lx >= RELEASE_THRESHOLD && ax >= ay * 0.9f) FocusDirection.Right else pickPressedDir(lx, ly)
            FocusDirection.Up -> if (ly <= -RELEASE_THRESHOLD && ay >= ax * 0.9f) FocusDirection.Up else pickPressedDir(lx, ly)
            FocusDirection.Down -> if (ly >= RELEASE_THRESHOLD && ay >= ax * 0.9f) FocusDirection.Down else pickPressedDir(lx, ly)
            else -> pickPressedDir(lx, ly)
        }

        // Ignore brief spring snap-back into the opposite direction right after releasing the stick.
        if (activeDir == null && nextDir != null && isOpposite(lastReleasedDir, nextDir) && now - lastReleasedAtMs < SNAPBACK_GUARD_MS) {
            nextDir = null
        }

        if (nextDir != activeDir) {
            handler.removeCallbacks(repeatDirRunnable)
            heldRepeatCount = 0
            if (nextDir == null && activeDir != null) {
                lastReleasedDir = activeDir
                lastReleasedAtMs = now
            }
            activeDir = nextDir
            if (nextDir != null) {
                if (now - lastStepAtMs >= MIN_STEP_INTERVAL_MS) {
                    lastStepAtMs = now
                    onDirection(nextDir)
                }
                handler.postDelayed(repeatDirRunnable, INITIAL_REPEAT_MS)
            }
        }

        val dev = event.device
        val hasRz = dev?.getMotionRange(MotionEvent.AXIS_RZ, event.source) != null
        val rightAxis = if (hasRz) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY
        val rightY = axisWithDeadzone(event, rightAxis, RIGHT_DEADZONE)
        val wasScrolling = abs(activeRightY) > RIGHT_DEADZONE
        activeRightY = rightY
        if (abs(rightY) > RIGHT_DEADZONE) {
            if (!wasScrolling) {
                handler.removeCallbacks(repeatScrollRunnable)
                val firstDelta = curvedScrollDelta(rightY)
                if (firstDelta != 0f) onRightStickScroll(firstDelta)
                handler.postDelayed(repeatScrollRunnable, SCROLL_TICK_MS)
            }
        } else if (wasScrolling) {
            handler.removeCallbacks(repeatScrollRunnable)
        }

        val lt = maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE),
        )
        val rt = maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS),
        )
        if (lt > TRIGGER_PRESS && !ltHeld) {
            ltHeld = true
            onTriggerStep(-1)
        } else if (lt < TRIGGER_RELEASE) {
            ltHeld = false
        }
        if (rt > TRIGGER_PRESS && !rtHeld) {
            rtHeld = true
            onTriggerStep(1)
        } else if (rt < TRIGGER_RELEASE) {
            rtHeld = false
        }

        // Only let pure D-pad hat motion pass through if the user is pressing a hat axis;
        // ALWAYS consume analog stick/trigger MotionEvents (even between 0.50 and 0.55 or at rest)
        // so Android's ViewRootImpl.SyntheticJoystickHandler never injects a duplicate DPAD key
        // that would cause 1 -> 3 double-skips.
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val pureHat = (abs(hatX) >= 0.5f || abs(hatY) >= 0.5f) && ax < DEADZONE && ay < DEADZONE
        return !pureHat
    }

    private fun pickPressedDir(x: Float, y: Float): FocusDirection? {
        val ax = abs(x)
        val ay = abs(y)
        return when {
            ax >= PRESS_THRESHOLD && ax >= ay * DOMINANT_RATIO -> if (x < 0f) FocusDirection.Left else FocusDirection.Right
            ay >= PRESS_THRESHOLD && ay >= ax * DOMINANT_RATIO -> if (y < 0f) FocusDirection.Up else FocusDirection.Down
            else -> null
        }
    }

    fun cancel() {
        handler.removeCallbacks(repeatDirRunnable)
        handler.removeCallbacks(repeatScrollRunnable)
        activeDir = null
        heldRepeatCount = 0
        activeRightY = 0f
        ltHeld = false
        rtHeld = false
    }

    private fun axisWithDeadzone(event: MotionEvent, axis: Int, deadzone: Float): Float {
        val v = event.getAxisValue(axis)
        return if (abs(v) < deadzone) 0f else v
    }

    companion object {
        private const val DEADZONE = 0.22f
        private const val PRESS_THRESHOLD = 0.55f
        private const val RELEASE_THRESHOLD = 0.30f
        private const val DOMINANT_RATIO = 1.25f
        private const val RIGHT_DEADZONE = 0.20f
        private const val TRIGGER_PRESS = 0.65f
        private const val TRIGGER_RELEASE = 0.25f
        private const val INITIAL_REPEAT_MS = 250L
        private const val REPEAT_MS = 100L
        private const val FAST_REPEAT_MS = 70L
        private const val FAST_REPEAT_AFTER = 4
        private const val MIN_STEP_INTERVAL_MS = 85L
        private const val SNAPBACK_GUARD_MS = 125L
        private const val SCROLL_TICK_MS = 16L
        private const val SCROLL_PX_MAX_PER_TICK = 46f
    }
}

/**
 * Clean, artifact-free console hover/focus modifier.
 * Uses `drawWithContent` to draw a crisp outer teal halo + sharp white inner ring
 * (eliminating muddy Android `shadow()` textures and clipped double borders).
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.hydraFocusable(
    shape: Shape = RoundedCornerShape(10.dp),
    cornerRadius: Dp = 10.dp,
    onClick: () -> Unit,
    enabled: Boolean = true,
    scaleOnFocus: Float = 1.03f,
    focusTint: Color = Color(0x16FFFFFF),
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    leftFocus: FocusRequester? = null,
    rightFocus: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    onFocusStateChanged: ((Boolean) -> Unit)? = null,
    onLeftRight: ((Int) -> Boolean)? = null,
    onUpDown: ((Int) -> Boolean)? = null,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    var itemSize by remember { mutableStateOf(IntSize.Zero) }
    var consumedUpDown by remember { mutableStateOf(false) }
    var consumedLeftRight by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused && enabled) scaleOnFocus else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "focusScale",
    )
    val glowAlpha by animateFloatAsState(
        targetValue = if (focused && enabled) 1f else 0f,
        animationSpec = tween(75),
        label = "focusGlow",
    )
    val idleBorder by animateColorAsState(
        targetValue = if (focused && enabled) Color.Transparent else HydraColors.Border,
        animationSpec = tween(75),
        label = "idleBorder",
    )
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val horizPadPx = with(density) { 20.dp.toPx() }
    val vertPadPx = with(density) { 42.dp.toPx() }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLeftRight by rememberUpdatedState(onLeftRight)
    val latestOnUpDown by rememberUpdatedState(onUpDown)

    LaunchedEffect(enabled) {
        if (!enabled && focused) {
            focused = false
            HydraFocusTracker.onFocusChanged(false)
            onFocusStateChanged?.invoke(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (focused) {
                focused = false
                HydraFocusTracker.onFocusChanged(false)
            }
        }
    }

    val base = if (focusRequester != null) this.focusRequester(focusRequester) else this

    base
        .zIndex(if (focused && enabled) 10f else 0f)
        .onSizeChanged { itemSize = it }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            clip = false
        }
        .bringIntoViewRequester(requester)
        .drawWithContent {
            drawContent()
            val cr = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
            if (glowAlpha > 0.01f) {
                if (focusTint.alpha > 0f) {
                    drawRoundRect(
                        color = focusTint.copy(alpha = focusTint.alpha * glowAlpha),
                        cornerRadius = cr,
                    )
                }
                val outerPad = 2.dp.toPx()
                drawRoundRect(
                    color = HydraColors.FocusOuter.copy(alpha = 0.72f * glowAlpha),
                    topLeft = Offset(-outerPad, -outerPad),
                    size = Size(size.width + outerPad * 2f, size.height + outerPad * 2f),
                    cornerRadius = CornerRadius(cornerRadius.toPx() + outerPad, cornerRadius.toPx() + outerPad),
                    style = Stroke(width = 3.dp.toPx()),
                )
                val inset = 1.dp.toPx()
                val innerW = size.width - inset * 2f
                val innerH = size.height - inset * 2f
                if (innerW > 0f && innerH > 0f) {
                    drawRoundRect(
                        color = HydraColors.FocusRing.copy(alpha = glowAlpha),
                        topLeft = Offset(inset, inset),
                        size = Size(innerW, innerH),
                        cornerRadius = CornerRadius((cornerRadius.toPx() - inset).coerceAtLeast(0f)),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            } else if (idleBorder.alpha > 0f) {
                val inset = 0.5.dp.toPx()
                val w = size.width - inset * 2f
                val h = size.height - inset * 2f
                if (w > 0f && h > 0f) {
                    drawRoundRect(
                        color = idleBorder,
                        topLeft = Offset(inset, inset),
                        size = Size(w, h),
                        cornerRadius = cr,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
        }
        .clip(shape)
        .focusProperties {
            canFocus = enabled
            if (upFocus != null) up = upFocus
            if (downFocus != null) down = downFocus
            if (leftFocus != null) left = leftFocus
            if (rightFocus != null) right = rightFocus
        }
        .onFocusChanged { state ->
            val nowFocused = state.isFocused && enabled
            val wasFocused = focused
            focused = nowFocused
            if (nowFocused != wasFocused) {
                HydraFocusTracker.onFocusChanged(nowFocused)
                onFocusStateChanged?.invoke(nowFocused)
            }
            if (nowFocused && !wasFocused) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                HydraAudioFeedback.playFocusTick(view)
                onFocused?.invoke()
                scope.launch {
                    val rect = if (itemSize.width > 0 && itemSize.height > 0) {
                        Rect(
                            left = -horizPadPx,
                            top = -vertPadPx,
                            right = itemSize.width + horizPadPx,
                            bottom = itemSize.height + vertPadPx,
                        )
                    } else {
                        null
                    }
                    runCatching { requester.bringIntoView(rect) }
                }
            }
        }
        .onPreviewKeyEvent { event ->
            if (!enabled) return@onPreviewKeyEvent false
            val kc = event.nativeKeyEvent.keyCode
            if (event.type == KeyEventType.KeyDown) {
                when (kc) {
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_A,
                    -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            HydraAudioFeedback.playConfirm(view)
                            latestOnClick()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        val handled = latestOnLeftRight?.invoke(-1) == true
                        consumedLeftRight = handled
                        handled
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val handled = latestOnLeftRight?.invoke(1) == true
                        consumedLeftRight = handled
                        handled
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        val handled = latestOnUpDown?.invoke(-1) == true
                        consumedUpDown = handled
                        handled
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        val handled = latestOnUpDown?.invoke(1) == true
                        consumedUpDown = handled
                        handled
                    }
                    else -> false
                }
            } else if (event.type == KeyEventType.KeyUp) {
                when (kc) {
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_A,
                    -> true
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    KeyEvent.KEYCODE_DPAD_RIGHT,
                    -> consumedLeftRight.also { consumedLeftRight = false }
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN,
                    -> consumedUpDown.also { consumedUpDown = false }
                    else -> false
                }
            } else {
                false
            }
        }
        .clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { latestOnClick() },
        )
}

/**
 * Two-state controller-safe text input.
 * - Browse mode (`editing == false`): plain focusable box so D-pad / Left Stick
 *   navigate cleanly around it without trapping focus or popping up the keyboard.
 * - Edit mode (`editing == true`): entered via A / tap / `pendingEdit` / `editingTrigger`,
 *   mounts `BasicTextField` + shows keyboard, and exits cleanly via B, D-pad Up/Down,
 *   Enter/Search, IME hide, focus loss, or owner replacement.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControllerTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    imeAction: ImeAction = ImeAction.Done,
    passwordMask: Boolean = false,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    leftFocus: FocusRequester? = null,
    rightFocus: FocusRequester? = null,
    onUpDown: ((Int) -> Boolean)? = null,
    onLeftRight: ((Int) -> Boolean)? = null,
    pendingEdit: Boolean = false,
    onPendingEditConsumed: () -> Unit = {},
    editingTrigger: Int = 0,
    dismissEditingSignal: Pair<Int, Int> = Pair(0, 0),
    onFocused: (() -> Unit)? = null,
    onEditingChanged: (Boolean) -> Unit = {},
    onSubmit: (() -> Unit)? = null,
    onExitDirection: ((Int) -> Unit)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val editHost = LocalControllerEditHost.current
    val ownerToken = remember { Any() }
    val browseFocus = focusRequester ?: remember { FocusRequester() }
    val inputFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val imeVisible = WindowInsets.isImeVisible

    var editing by remember { mutableStateOf(false) }
    var browseFocused by remember { mutableStateOf(false) }
    var hadInputFocus by remember { mutableStateOf(false) }
    var sawImeVisible by remember { mutableStateOf(false) }
    var lastTrigger by remember { mutableIntStateOf(editingTrigger) }
    var lastDismiss by remember { mutableIntStateOf(dismissEditingSignal.first) }
    var tfv by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }

    LaunchedEffect(value, editing) {
        if (!editing && tfv.text != value) {
            tfv = TextFieldValue(value, TextRange(value.length))
        }
    }

    val latestOnSubmit by rememberUpdatedState(onSubmit)
    val latestOnExitDirection by rememberUpdatedState(onExitDirection)
    val latestOnEditingChanged by rememberUpdatedState(onEditingChanged)
    val latestOnPendingEditConsumed by rememberUpdatedState(onPendingEditConsumed)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    fun restoreBrowseFocus() {
        scope.launch {
            withFrameNanos { }
            runCatching { browseFocus.requestFocus() }
        }
    }

    fun enterEdit() {
        if (editing) return
        browseFocused = false
        hadInputFocus = false
        sawImeVisible = false
        tfv = TextFieldValue(value, TextRange(value.length))
        editing = true
        latestOnEditingChanged(true)
    }

    fun exitEdit(direction: Int = 0, submit: Boolean = false) {
        if (!editing) return
        editHost.clear(ownerToken)
        keyboard?.hide()
        editing = false
        hadInputFocus = false
        sawImeVisible = false
        latestOnEditingChanged(false)
        when {
            submit -> {
                val cb = latestOnSubmit
                if (cb != null) cb() else restoreBrowseFocus()
            }
            direction != 0 -> latestOnExitDirection?.invoke(direction) ?: restoreBrowseFocus()
            else -> restoreBrowseFocus()
        }
    }

    DisposableEffect(editing, editHost) {
        if (editing) {
            editHost.activate(ownerToken) { dir -> exitEdit(direction = dir, submit = false) }
        }
        onDispose {
            editHost.clear(ownerToken)
        }
    }

    LaunchedEffect(pendingEdit) {
        if (pendingEdit) {
            latestOnPendingEditConsumed()
            enterEdit()
        }
    }

    LaunchedEffect(editingTrigger) {
        if (editingTrigger > lastTrigger) {
            lastTrigger = editingTrigger
            enterEdit()
        }
    }

    LaunchedEffect(dismissEditingSignal.first) {
        if (dismissEditingSignal.first > lastDismiss) {
            lastDismiss = dismissEditingSignal.first
            if (editing) {
                exitEdit(direction = dismissEditingSignal.second, submit = false)
            }
        }
    }

    LaunchedEffect(editing, imeVisible) {
        if (editing) {
            if (imeVisible) {
                sawImeVisible = true
            } else if (sawImeVisible) {
                exitEdit(direction = 0, submit = false)
            }
        }
    }

    LaunchedEffect(editing) {
        if (editing) {
            repeat(3) { attempt ->
                withFrameNanos { }
                if (attempt > 0) delay(40L)
                if (runCatching { inputFocus.requestFocus() }.isSuccess) {
                    keyboard?.show()
                    return@LaunchedEffect
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            editHost.clear(ownerToken)
            if (editing) {
                keyboard?.hide()
                latestOnEditingChanged(false)
            }
        }
    }

    val shape = RoundedCornerShape(8.dp)
    if (!editing) {
        val displayValue = if (passwordMask && value.isNotEmpty()) {
            "•".repeat(value.length.coerceAtMost(24))
        } else {
            value
        }
        Row(
            modifier = modifier
                .height(42.dp)
                .hydraFocusable(
                    shape = shape,
                    cornerRadius = 8.dp,
                    scaleOnFocus = 1.012f,
                    focusRequester = browseFocus,
                    upFocus = upFocus,
                    downFocus = downFocus,
                    leftFocus = leftFocus,
                    rightFocus = rightFocus,
                    onUpDown = onUpDown,
                    onLeftRight = onLeftRight,
                    onFocused = onFocused,
                    onFocusStateChanged = { browseFocused = it },
                    onClick = { enterEdit() },
                )
                .background(if (browseFocused) HydraColors.SurfaceFocused else HydraColors.Surface, shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    leadingIcon,
                    null,
                    tint = if (browseFocused) HydraColors.TealBright else HydraColors.Subtle,
                    modifier = Modifier.size(18.dp),
                )
            }
            val isEs = S.lang == AppLang.ES
            Text(
                text = when {
                    displayValue.isNotEmpty() -> displayValue
                    browseFocused -> "$placeholder  (${if (isEs) "Pulsa A para escribir" else "Press A to type"})"
                    else -> placeholder
                },
                color = if (displayValue.isNotEmpty()) HydraColors.Muted else HydraColors.Subtle,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (browseFocused) {
                Text(
                    text = if (isEs) "A Escribir" else "A Type",
                    color = HydraColors.TealBright,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    } else {
        Row(
            modifier = modifier
                .height(42.dp)
                .clip(shape)
                .background(HydraColors.SurfaceFocused)
                .border(2.dp, HydraColors.TealBright, shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, null, tint = HydraColors.TealBright, modifier = Modifier.size(18.dp))
            }
            BasicTextField(
                value = tfv,
                onValueChange = { next ->
                    tfv = next
                    if (next.text != value) {
                        latestOnValueChange(next.text)
                    }
                },
                singleLine = true,
                visualTransformation = if (passwordMask) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = TextStyle(color = HydraColors.Muted, fontSize = 13.sp),
                cursorBrush = SolidColor(HydraColors.TealBright),
                keyboardOptions = KeyboardOptions(imeAction = imeAction),
                keyboardActions = KeyboardActions(
                    onSearch = { exitEdit(submit = true) },
                    onDone = { exitEdit(submit = true) },
                    onGo = { exitEdit(submit = true) },
                    onSend = { exitEdit(submit = true) },
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(inputFocus)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            hadInputFocus = true
                        } else if (hadInputFocus && editing) {
                            exitEdit(direction = 0, submit = false)
                        }
                    }
                    .onPreviewKeyEvent { event ->
                        val kc = event.nativeKeyEvent.keyCode
                        if (event.type == KeyEventType.KeyDown) {
                            when (kc) {
                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    exitEdit(direction = 1)
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_UP -> {
                                    exitEdit(direction = -1)
                                    true
                                }
                                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_ESCAPE -> {
                                    exitEdit(direction = 0)
                                    true
                                }
                                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                    exitEdit(submit = true)
                                    true
                                }
                                else -> false
                            }
                        } else if (event.type == KeyEventType.KeyUp) {
                            when (kc) {
                                KeyEvent.KEYCODE_DPAD_DOWN,
                                KeyEvent.KEYCODE_DPAD_UP,
                                KeyEvent.KEYCODE_BUTTON_B,
                                KeyEvent.KEYCODE_ESCAPE,
                                KeyEvent.KEYCODE_ENTER,
                                KeyEvent.KEYCODE_NUMPAD_ENTER,
                                -> true
                                else -> false
                            }
                        } else {
                            false
                        }
                    },
                decorationBox = { inner ->
                    if (tfv.text.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = HydraColors.Subtle,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                },
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(HydraColors.TealSoft)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { exitEdit(submit = latestOnSubmit != null) },
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    if (S.lang == AppLang.ES) "B Listo" else "B Done",
                    color = HydraColors.TealBright,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Controller-friendly `< Value >` stepper row: D-pad Left/Right or A cycles value cleanly.
 */
@Composable
fun ControllerStepperRow(
    label: String,
    valueText: String,
    subtitle: String? = null,
    focusRequester: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    onUpDown: ((Int) -> Boolean)? = null,
    onStep: (Int) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hydraFocusable(
                shape = RoundedCornerShape(8.dp),
                cornerRadius = 8.dp,
                scaleOnFocus = 1.015f,
                focusRequester = focusRequester,
                upFocus = upFocus,
                downFocus = downFocus,
                onUpDown = onUpDown,
                onFocusStateChanged = { focused = it },
                onLeftRight = { delta ->
                    onStep(delta)
                    true
                },
                onClick = { onStep(1) },
            )
            .background(if (focused) HydraColors.SurfaceFocused else HydraColors.SurfaceElevated, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                label,
                color = HydraColors.Muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    color = HydraColors.Subtle,
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(HydraColors.DarkBackground)
                .border(1.dp, if (focused) HydraColors.Teal else HydraColors.Border, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Icon(Icons.Default.ChevronLeft, null, tint = if (focused) HydraColors.Teal else HydraColors.Subtle, modifier = Modifier.size(16.dp))
            Text(
                valueText,
                color = if (focused) HydraColors.TealBright else HydraColors.Muted,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Default.ChevronRight, null, tint = if (focused) HydraColors.Teal else HydraColors.Subtle, modifier = Modifier.size(16.dp))
        }
    }
}

data class ControllerHint(
    val button: String,
    val label: String,
)

@Composable
fun ControllerHintBar(
    hints: List<ControllerHint>,
    focusedLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(HydraColors.DarkBackground)
            .border(width = 1.dp, color = HydraColors.Border)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!focusedLabel.isNullOrBlank()) {
            Text(
                text = focusedLabel,
                color = HydraColors.TealBright,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            )
        } else {
            Box(modifier = Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            hints.forEach { hint ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(HydraColors.SurfaceHover)
                            .border(1.dp, HydraColors.BorderStrong, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = hint.button,
                            color = HydraColors.Muted,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Text(
                        text = hint.label,
                        color = HydraColors.Subtle,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
