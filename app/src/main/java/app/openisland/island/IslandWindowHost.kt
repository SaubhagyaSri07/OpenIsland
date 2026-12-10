package app.openisland.island

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.openisland.core.IslandStore
import app.openisland.settings.IslandAlignment
import app.openisland.settings.IslandSettings
import app.openisland.settings.IslandStyle
import app.openisland.settings.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import app.openisland.settings.Gesture
import app.openisland.core.IslandController
import kotlinx.coroutines.launch

/** Gives a ComposeView living in a WindowManager window the owners Compose expects. */
class OverlayLifecycleOwner : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun create() {
        savedState.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun destroy() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }

    fun attach(view: View) {
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
    }
}

/** Root view that reports touches outside the island and the back key. */
@SuppressLint("ViewConstructor")
private class IslandRootLayout(
    context: Context,
    private val onOutside: () -> Unit,
    private val onBack: () -> Unit,
    private val onInsets: (WindowInsets) -> Unit,
    /** Android took over a touch (ACTION_CANCEL); gets the movement so far and where it started. */
    private val onSystemCancel: (downX: Float, downY: Float, dx: Float, dy: Float) -> Unit = { _, _, _, _ -> },
) : FrameLayout(context) {
    private var moves = 0
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; lastX = ev.x; lastY = ev.y }
            MotionEvent.ACTION_MOVE -> { lastX = ev.x; lastY = ev.y }
            MotionEvent.ACTION_CANCEL -> onSystemCancel(downX, downY, lastX - downX, lastY - downY)
        }
        if (app.openisland.BuildConfig.DEBUG) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { moves = 0; app.openisland.core.EventLog.log("touch down ${ev.x.toInt()},${ev.y.toInt()}") }
                MotionEvent.ACTION_MOVE -> moves++
                MotionEvent.ACTION_UP -> app.openisland.core.EventLog.log("touch up after $moves moves at ${ev.x.toInt()},${ev.y.toInt()}")
                MotionEvent.ACTION_CANCEL -> app.openisland.core.EventLog.log("touch CANCEL after $moves moves")
            }
        }
        if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutside()
            return false
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            onBack()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        onInsets(insets)
        return super.onApplyWindowInsets(insets)
    }
}

/**
 * How big the overlay window is.
 * TIGHT wraps the island exactly, so everything around it stays touchable.
 * The two envelopes are fixed, roomier sizes used while the island animates or is open, so the
 * window doesn't have to be resized on every animation frame (each resize is a round trip to the
 * window manager and makes animations stutter and flicker).
 */
enum class WindowMode { TIGHT, COMPACT_ENVELOPE, EXPANDED_ENVELOPE }

/**
 * Owns the overlay window. Works with either an application overlay (foreground service)
 * or an accessibility overlay (draws above the status bar).
 */
class IslandWindowHost(private val context: Context, private val windowType: Int) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val owner = OverlayLifecycleOwner()
    private var root: IslandRootLayout? = null
    private var settingsJob: Job? = null
    private var shiftJob: Job? = null
    private var insetsJob: Job? = null
    /** Burn-in protection: the window drifts by 1 dp around its spot every 90 s. */
    private var shiftIndex = 0
    private var focusable = false
    private val density get() = context.resources.displayMetrics.density

    /** Where the island was last laid out inside the window, in px. */
    @Volatile var islandBoundsInWindow: android.graphics.Rect = android.graphics.Rect()

    /** The island's position on screen in px, or null when the window isn't attached. */
    fun islandOnScreen(): android.graphics.Rect? {
        val r = root ?: return null
        val loc = IntArray(2)
        r.getLocationOnScreen(loc)
        return android.graphics.Rect(islandBoundsInWindow).apply { offset(loc[0], loc[1]) }
    }

    val windowMode: WindowMode get() = _mode.value
    val rootVisible: Boolean get() = root?.visibility == View.VISIBLE

    private val _mode = kotlinx.coroutines.flow.MutableStateFlow(WindowMode.TIGHT)
    val mode: kotlinx.coroutines.flow.StateFlow<WindowMode> = _mode

    /** Where the island sits inside an envelope, matching the window's gravity. */
    private val _horizontal = kotlinx.coroutines.flow.MutableStateFlow(Gravity.CENTER_HORIZONTAL)
    val horizontalGravity: kotlinx.coroutines.flow.StateFlow<Int> = _horizontal

    /** Grow to at least [mode] (never shrinks). */
    fun ensureRoom(mode: WindowMode) {
        if (mode.ordinal > _mode.value.ordinal) setMode(mode)
    }

    fun setMode(mode: WindowMode) {
        if (_mode.value == mode && root != null) return
        _mode.value = mode
        applySize(SettingsRepository.current)
        update()
    }

    private fun applySize(s: IslandSettings) {
        val screenW = screenWidth()
        // Wide enough for the open card, the widest pill, or a pill plus its side bubble.
        val contentDp = maxOf(
            minOf(s.expandedWidthDp, screenW / density - 16f),
            s.compactActivityWidthDp + s.collapsedHeightDp + 6f,
            s.collapsedWidthDp,
        )
        val width = ((contentDp + 28f) * density).toInt().coerceAtMost(screenW)
        when (_mode.value) {
            WindowMode.TIGHT -> {
                params.width = WindowManager.LayoutParams.WRAP_CONTENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
            }
            WindowMode.COMPACT_ENVELOPE -> {
                params.width = width
                params.height = ((s.collapsedHeightDp + 90f) * density).toInt()
            }
            WindowMode.EXPANDED_ENVELOPE -> {
                params.width = width
                params.height = (screenHeight() * 0.85f).toInt()
            }
        }
    }

    val isAccessibilityOverlay: Boolean
        get() = windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        windowType,
        BASE_FLAGS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        title = "OpenIsland"
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
    }

    fun attach() {
        if (root != null) return
        owner.create()
        val layout = IslandRootLayout(
            context,
            onOutside = {
                if (SettingsRepository.current.collapseOnOutsideTouch && IslandStore.expanded.value != null) {
                    IslandStore.collapse()
                }
                setFocusable(false)
            },
            onBack = {
                setFocusable(false)
                IslandStore.collapse()
            },
            onInsets = { insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sb = insets.isVisible(WindowInsets.Type.statusBars())
                    if (sb != IslandStore.statusBarVisible.value) app.openisland.core.EventLog.log("status bar ${if (sb) "shown" else "hidden"}")
                    IslandStore.statusBarVisible.value = sb
                }
            },
            onSystemCancel = { x, y, dx, dy -> onSystemTookSwipe(x, y, dx, dy) },
        )
        owner.attach(layout)
        val compose = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { IslandOverlay(host = this@IslandWindowHost) }
        }
        // MATCH_PARENT: wraps the island in a wrap-content window, fills a fixed-size window so the
        // island can be centred in it and taps around it can be caught.
        layout.addView(compose, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        root = layout
        applyPosition(SettingsRepository.current)
        runCatching { wm.addView(layout, params) }.onFailure {
            root = null
            owner.destroy()
            throw it
        }
        IslandStore.overlayAttached.value = true
        updateOrientation(context.resources.configuration)

        settingsJob = IslandStore.scope.launch {
            SettingsRepository.settings
                .combine(IslandStore.landscape) { st, land ->
                    PositionKey(st.offsetXDp, st.offsetYDp, st.alignment, st.autoAlignCutout, st.collapsedHeightDp, st.style, land)
                }
                .distinctUntilChanged()
                .collect { applyPosition(SettingsRepository.current); update() }
        }
        insetsJob = IslandStore.scope.launch {
            launch {
                IslandStore.foregroundPackage.drop(1).distinctUntilChanged().collect {
                    if (!IslandStore.statusBarVisible.value) recheckStatusBar(assumeShown = true)
                }
            }
            while (true) {
                delay(2000)
                if (!IslandStore.statusBarVisible.value) recheckStatusBar(assumeShown = false)
            }
        }
        shiftJob = IslandStore.scope.launch {
            while (true) {
                delay(90_000)
                val s = SettingsRepository.current
                val next = if (s.burnInProtection) (shiftIndex + 1) % SHIFTS.size else 0
                if (next != shiftIndex) {
                    shiftIndex = next
                    applyPosition(s)
                    update()
                }
            }
        }
    }

    /**
     * Android sometimes takes a vertical swipe that starts in the status-bar strip away from us after
     * the first movement (ACTION_CANCEL), so the island never sees the rest of it. When that happens
     * to a swipe that started on the island, treat it as the swipe the person was making.
     */
    private fun onSystemTookSwipe(downX: Float, downY: Float, dx: Float, dy: Float) {
        if (!islandBoundsInWindow.contains(downX.toInt(), downY.toInt())) return
        val min = 4 * density
        val full = 36 * density // longer swipes are already recognised by the island itself
        if (abs(dy) <= abs(dx) || abs(dy) < min || abs(dy) >= full) return
        IslandController.swipe(if (dy > 0) Gesture.SWIPE_DOWN else Gesture.SWIPE_UP, " (taken by system)")
    }

    /**
     * Backup for full-screen detection: the overlay doesn't always get told when the status bar comes
     * back, so re-check when the foreground app changes and every couple of seconds while hidden.
     */
    private fun recheckStatusBar(assumeShown: Boolean) {
        val r = root ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        r.requestApplyInsets()
        if (assumeShown) {
            // A new app is in front: show the island; if that app is full screen, the insets update
            // that follows hides it again.
            IslandStore.statusBarVisible.value = true
        } else {
            val fresh = runCatching { wm.currentWindowMetrics.windowInsets.isVisible(WindowInsets.Type.statusBars()) }.getOrNull()
            if (app.openisland.BuildConfig.DEBUG) {
                app.openisland.core.EventLog.log("status bar recheck: wm=$fresh view=${r.rootWindowInsets?.isVisible(WindowInsets.Type.statusBars())}")
            }
            if (fresh == true) {
                app.openisland.core.EventLog.log("status bar shown (recheck)")
                IslandStore.statusBarVisible.value = true
            }
        }
    }

    private data class PositionKey(
        val x: Float, val y: Float, val alignment: IslandAlignment, val auto: Boolean,
        val height: Float, val style: IslandStyle, val landscape: Boolean,
    )

    fun detach() {
        settingsJob?.cancel()
        shiftJob?.cancel()
        insetsJob?.cancel()
        root?.let { runCatching { wm.removeViewImmediate(it) } }
        root = null
        owner.destroy()
        IslandStore.overlayAttached.value = false
    }

    fun updateOrientation(config: Configuration) {
        IslandStore.landscape.value = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    /** Temporarily make the window focusable so a reply text field can open the keyboard. */
    fun setFocusable(value: Boolean) {
        if (focusable == value) return
        focusable = value
        params.flags = if (value) {
            (BASE_FLAGS and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv())
        } else BASE_FLAGS
        params.softInputMode = if (value) {
            WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        } else WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        update()
    }

    /** Hide the window briefly (e.g. so it isn't captured in a screenshot). */
    fun setVisible(visible: Boolean) {
        root?.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    private fun update() {
        root?.let { runCatching { wm.updateViewLayout(it, params) } }
    }

    private fun applyPosition(s: IslandSettings) {
        val pillH = (s.collapsedHeightDp * density).toInt()
        val screenW = screenWidth()
        val cutout = if (s.autoAlignCutout) topCutout() else null

        var x = (s.offsetXDp * density).toInt()
        var y: Int
        if (cutout != null && !IslandStore.landscape.value) {
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x += cutout.centerX() - screenW / 2
            y = (cutout.centerY() - pillH / 2).coerceAtLeast(0)
        } else {
            params.gravity = Gravity.TOP or when (s.alignment) {
                IslandAlignment.LEFT -> Gravity.START
                IslandAlignment.CENTER -> Gravity.CENTER_HORIZONTAL
                IslandAlignment.RIGHT -> Gravity.END
            }
            if (s.alignment != IslandAlignment.CENTER) x += (12 * density).toInt()
            val statusBar = statusBarHeight()
            y = ((statusBar - pillH) / 2).coerceAtLeast((2 * density).toInt())
        }
        if (s.style == IslandStyle.NOTCH) y = 0
        y += (s.offsetYDp * density).toInt()
        val (dx, dy) = SHIFTS[shiftIndex]
        _horizontal.value = params.gravity and Gravity.HORIZONTAL_GRAVITY_MASK
        applySize(s)
        params.x = x + (dx * density).toInt()
        params.y = (y + (dy * density).toInt()).let { if (s.style == IslandStyle.NOTCH) it.coerceAtLeast(0) else it }
    }

    private fun screenWidth(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) wm.currentWindowMetrics.bounds.width()
        else context.resources.displayMetrics.widthPixels

    private fun screenHeight(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) wm.currentWindowMetrics.bounds.height()
        else context.resources.displayMetrics.heightPixels

    private fun statusBarHeight(): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else (24 * density).toInt()
    }

    private fun topCutout(): Rect? {
        val cutout = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> wm.currentWindowMetrics.windowInsets.displayCutout
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> root?.rootWindowInsets?.displayCutout
            else -> null
        } ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val limit = 200 * density
        return cutout.boundingRects.filter { it.top <= 4 && it.bottom < limit && !it.isEmpty }.minByOrNull { it.top }
    }

    companion object {
        private val SHIFTS = arrayOf(0 to 0, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
        private const val BASE_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
    }
}
