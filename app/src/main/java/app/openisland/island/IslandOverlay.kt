package app.openisland.island

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.openisland.core.ChargingActivity
import app.openisland.core.ChronoActivity
import app.openisland.core.Expanded
import app.openisland.core.FlashlightActivity
import app.openisland.core.Focus
import app.openisland.core.IslandController
import app.openisland.core.IslandStore
import app.openisland.core.LiveActivity
import app.openisland.core.LiveUpdateActivity
import app.openisland.core.MediaActivity
import app.openisland.core.NavigationActivity
import app.openisland.core.NotificationItem
import app.openisland.core.ProgressActivity
import app.openisland.core.TransientEvent
import android.os.SystemClock
import app.openisland.settings.BurnInLevel
import app.openisland.settings.Gesture
import app.openisland.settings.GestureAction
import app.openisland.settings.IdleMode
import app.openisland.settings.IslandSettings
import app.openisland.settings.IslandStyle
import app.openisland.settings.IslandTheme
import app.openisland.settings.SettingsRepository
import kotlin.math.abs

/** Root of the overlay window. */
@Composable
fun IslandOverlay(host: IslandWindowHost) {
    val s by SettingsRepository.settings.collectAsState()
    val activities by IslandStore.activities.collectAsState()
    val notification by IslandStore.notification.collectAsState()
    val transient by IslandStore.transient.collectAsState()
    val expanded by IslandStore.expanded.collectAsState()
    val hiddenUntil by IslandStore.hiddenUntil.collectAsState()
    val foreground by IslandStore.foregroundPackage.collectAsState()
    val landscape by IslandStore.landscape.collectAsState()
    val statusBarVisible by IslandStore.statusBarVisible.collectAsState()
    val locked by IslandStore.locked.collectAsState()
    val calibrating by IslandStore.calibrating.collectAsState()
    val stepAsideUntil by IslandStore.stepAsideUntil.collectAsState()

    val focus = IslandController.focus(s, transient, notification, activities)
    val alarm = transient is TransientEvent.TimerFinished
    val hiddenByRule = hiddenUntil > 0 ||
        (landscape && s.hideInLandscape) ||
        (s.hideInFullscreen && !statusBarVisible) ||
        (foreground != null && foreground in s.hiddenApps) ||
        (locked && !s.showOnLockScreen) ||
        (stepAsideUntil > 0 && expanded == null)
    val idleHidden = focus is Focus.Idle && expanded == null && s.idleMode == IdleMode.HIDDEN
    val visible = alarm || calibrating || (!hiddenByRule && !idleHidden)

    // Burn-in protection: only for content that sits unchanged in the collapsed island.
    val persistent = expanded == null && !calibrating && (focus is Focus.Activity ||
        (focus is Focus.Idle && s.idleMode != IdleMode.PILL && s.idleMode != IdleMode.HIDDEN))
    val (contentAlpha, reduceEffects) = rememberBurnIn(s, displayKey(focus, expanded), persistent)

    // Collapse cards when the island gets hidden.
    LaunchedEffect(hiddenByRule) { if (hiddenByRule && !alarm) IslandStore.collapse() }

    val artColor = mediaFor(focus, expanded, activities)?.artColor
    val musicOpen = (expanded as? Expanded.Activity)?.let { activities[it.id] is MediaActivity } == true
    val colors = rememberIslandColors(s, artColor, tintFromArt = musicOpen)

    // Window sizing: grow once to a roomy fixed size before anything animates, let the animation run
    // inside it, and shrink back to hugging the island only after it has settled. IslandFrame places
    // the island in the same layout pass as the resize, so it never shows up in the wrong spot.
    val key = displayKey(focus, expanded)
    val isOpen = expanded != null
    LaunchedEffect(key, isOpen, visible) {
        if (isOpen) {
            host.setMode(WindowMode.EXPANDED_ENVELOPE)
        } else {
            host.ensureRoom(WindowMode.COMPACT_ENVELOPE)
            kotlinx.coroutines.delay(durationMs(s, 650).toLong())
            host.setMode(WindowMode.TIGHT)
        }
    }
    val placement by host.placement.collectAsState()

    IslandThemeProvider(s, colors) {
      IslandFrame(placement, onOutsideTap = { if (isOpen) IslandStore.collapse() }, onPlaced = { l, t, r, b -> host.onIslandPlaced(l, t, r, b) }) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(durationMs(s, 200))) + scaleIn(initialScale = 0.6f, animationSpec = islandSpring(s)),
            exit = fadeOut(tween(durationMs(s, 160))) + scaleOut(targetScale = 0.6f, animationSpec = tween(durationMs(s, 180))),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                IslandSurface(
                    s, focus, expanded, activities, notification, colors, interactive = true,
                    contentAlpha = contentAlpha, reduceEffects = reduceEffects, highlight = calibrating,
                )
                val secondary = (focus as? Focus.Activity)?.secondary
                if (expanded == null && secondary != null) {
                    Spacer(Modifier.width(6.dp))
                    SecondaryBubble(secondary, s, colors)
                }
            }
        }
      }
    }
}

/**
 * Lays out the island at the top of the window. In a wrap-content window it is exactly the island's
 * size; in a fixed-size window it fills the window and puts the island at the top, aligned like the
 * window itself. It decides in the same layout pass as a window resize, so nothing jumps.
 * Taps on the empty area around the island call [onOutsideTap].
 */
@Composable
private fun IslandFrame(
    placement: IslandWindowHost.Placement,
    onOutsideTap: () -> Unit,
    onPlaced: (Int, Int, Int, Int) -> Unit,
    content: @Composable () -> Unit,
) {
    val bounds = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) } // read only on tap
    val outsideTap by rememberUpdatedState(onOutsideTap)
    androidx.compose.ui.layout.Layout(
        content = content,
        modifier = Modifier.pointerInput(Unit) {
            detectTapGestures(onTap = { if (!bounds[0].contains(it)) outsideTap() })
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val pw = placeables.maxOfOrNull { it.width } ?: 0
        val ph = placeables.maxOfOrNull { it.height } ?: 0
        val top = if (placement.fixed) placement.y else 0
        // Never 0×0: a zero-size window stops getting updates from the system.
        val w = maxOf(constraints.minWidth, pw, 1)
        val h = maxOf(constraints.minHeight, ph + top, 1)
        layout(w, h) {
            if (placeables.none { it.width > 0 }) onPlaced(0, 0, 0, 0)
            placeables.forEach { p ->
                val x = when {
                    // Drawing window covers the screen: put the island exactly where it belongs.
                    placement.fixed -> when (placement.gravity) {
                        android.view.Gravity.LEFT -> placement.x
                        android.view.Gravity.RIGHT -> w - placement.x - p.width
                        else -> (w - p.width) / 2 + placement.x
                    }
                    placement.gravity == android.view.Gravity.LEFT -> 0
                    placement.gravity == android.view.Gravity.RIGHT -> w - p.width
                    else -> (w - p.width) / 2
                }
                bounds[0] = androidx.compose.ui.geometry.Rect(x.toFloat(), top.toFloat(), (x + p.width).toFloat(), (top + p.height).toFloat())
                onPlaced(x, top, x + p.width, top + p.height)
                p.place(x, top)
            }
        }
    }
}

/** Returns (content alpha, reduce decorative effects) for the burn-in protection setting. */
@Composable
private fun rememberBurnIn(s: IslandSettings, key: String, applies: Boolean): Pair<Float, Boolean> {
    val enabled = applies && s.burnInProtection
    var since by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(key) { since = SystemClock.elapsedRealtime() }
    val touch by IslandStore.lastTouch.collectAsState()
    val now = rememberElapsed(2000, enabled)
    var target = 1f
    var reduce = false
    if (enabled) {
        val (startMs, rampMs, floor) = when (s.burnInLevel) {
            BurnInLevel.SUBTLE -> Triple(120_000L, 180_000L, 0.75f)
            BurnInLevel.BALANCED -> Triple(60_000L, 120_000L, 0.55f)
            BurnInLevel.ENHANCED -> Triple(20_000L, 60_000L, 0.35f)
        }
        val idle = now - maxOf(since, touch)
        val t = ((idle - startMs).toFloat() / rampMs).coerceIn(0f, 1f)
        target = 1f - (1f - floor) * t
        reduce = s.burnInLevel != BurnInLevel.SUBTLE && idle > startMs
    }
    val alpha by animateFloatAsState(target, tween(if (target < 1f) 1500 else 250), label = "burnin")
    return alpha to reduce
}

private fun mediaFor(focus: Focus, expanded: Expanded?, activities: Map<String, LiveActivity>): MediaActivity? {
    (expanded as? Expanded.Activity)?.let { return activities[it.id] as? MediaActivity }
    return (focus as? Focus.Activity)?.activity as? MediaActivity
}

@Composable
fun IslandThemeProvider(s: IslandSettings, colors: IslandColors, content: @Composable () -> Unit) {
    val scheme = if (s.theme == IslandTheme.LIGHT) {
        lightColorScheme(primary = colors.accent, surface = colors.background, onSurface = colors.text)
    } else {
        darkColorScheme(primary = colors.accent, surface = colors.background, onSurface = colors.text)
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalIslandText provides colors.text, content = content)
    }
}

private data class Display(val key: String, val focus: Focus, val expanded: Expanded?)

private fun displayKey(focus: Focus, expanded: Expanded?): String = expanded?.let {
    when (it) {
        is Expanded.Activity, is Expanded.Notification, Expanded.QuickPanel -> "e:pages"
        else -> "e:" + it::class.java.simpleName
    }
} ?: when (focus) {
    Focus.Idle -> "idle"
    is Focus.Activity -> "a:" + focus.activity.id
    is Focus.Notification -> "n:" + focus.item.key
    is Focus.Transient -> "t:" + focus.event::class.java.simpleName
}

/**
 * The island body: shape, colours, gestures and the animated content. Also used (non-interactive)
 * for the live preview in the settings app.
 */
@Composable
fun IslandSurface(
    s: IslandSettings,
    focus: Focus,
    expanded: Expanded?,
    activities: Map<String, LiveActivity>,
    notification: NotificationItem?,
    colors: IslandColors,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    contentAlpha: Float = 1f,
    reduceEffects: Boolean = false,
    highlight: Boolean = false,
) {
    val isExpanded = expanded != null
    val h = s.collapsedHeightDp.dp
    val collapsedCorner = when (s.style) {
        IslandStyle.ROUNDED -> minOf(s.cornerRadiusDp.dp * 0.4f, h / 2)
        else -> minOf(s.cornerRadiusDp.dp, maxOf(h, if (focus is Focus.Notification) 50.dp else h) / 2)
    }
    val corner by animateDpAsState(
        if (isExpanded) s.expandedCornerRadiusDp.dp else collapsedCorner,
        islandSpring(s), label = "corner"
    )
    // A bouncy spring overshoots its target; heading to 0 dp it dips below zero, which Compose rejects.
    val safeCorner = corner.coerceAtLeast(0.dp)
    val shape = if (s.style == IslandStyle.NOTCH) {
        RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = safeCorner, bottomEnd = safeCorner)
    } else RoundedCornerShape(safeCorner)

    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val expandedWidth = minOf(s.expandedWidthDp.dp, screenW - 16.dp)

    var m = modifier
    if (s.style == IslandStyle.FLOATING) m = m.padding(10.dp).shadow(14.dp, shape, clip = false)
    m = m.clip(shape).let { b -> colors.backgroundBrush?.let { b.background(it) } ?: b.background(colors.background) }
    if (highlight) {
        m = m.border(2.dp, colors.accent, shape)
    } else if (s.borderEnabled || s.style == IslandStyle.OUTLINE) {
        val bw = if (s.borderEnabled) s.borderWidthDp.dp else 1.5.dp
        val bc = if (s.borderEnabled) Color(s.borderColor) else colors.accent.copy(alpha = 0.7f)
        m = m.border(bw, bc.copy(alpha = bc.alpha * contentAlpha), shape)
    }
    if (interactive) m = m.islandGestures(s, isExpanded)

    Box(m) {
      CompositionLocalProvider(LocalReduceEffects provides reduceEffects) {
        AnimatedContent(
            modifier = Modifier.graphicsLayer { alpha = contentAlpha },
            targetState = Display(displayKey(focus, expanded), focus, expanded),
            contentKey = { it.key },
            contentAlignment = Alignment.TopCenter,
            transitionSpec = {
                // New content fades in a beat after the shape starts growing, from the top centre;
                // old content fades out quickly so the two never pile up.
                (fadeIn(tween(durationMs(s, 260), delayMillis = durationMs(s, 90), easing = LinearOutSlowInEasing)) +
                    scaleIn(
                        initialScale = 0.94f,
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f),
                        animationSpec = tween(durationMs(s, 380), easing = FastOutSlowInEasing),
                    ))
                    .togetherWith(fadeOut(tween(durationMs(s, 120), easing = FastOutLinearInEasing)))
                    .using(SizeTransform(clip = true) { _, _ -> islandSpring(s) })
            },
            label = "island"
        ) { d ->
            val e = d.expanded
            if (e != null) {
                Box(Modifier.width(expandedWidth)) {
                    ExpandedBody(e, s, colors, activities, notification, interactive)
                }
            } else {
                CompactContent(d.focus, s, colors)
            }
        }
      }
    }
}

@Composable
private fun ExpandedBody(
    e: Expanded,
    s: IslandSettings,
    colors: IslandColors,
    activities: Map<String, LiveActivity>,
    notification: NotificationItem?,
    interactive: Boolean,
) {
    when (e) {
        is Expanded.Activity, is Expanded.Notification, Expanded.QuickPanel ->
            IslandPages(e, s, colors, activities, notification, interactive)
        Expanded.Volume -> VolumeCard(colors)
        Expanded.Brightness -> BrightnessCard(colors)
        Expanded.Flashlight -> FlashlightCard(colors)
        Expanded.Widget -> WidgetCard(s, colors)
        Expanded.Timer -> TimerCard(s, colors)
    }
}

private fun fire(s: IslandSettings, g: Gesture) {
    val binding = s.gesture(g)
    app.openisland.core.EventLog.log("gesture ${g.name} -> ${binding.action.name}")
    if (binding.action == GestureAction.NONE) return
    IslandController.haptic()
    IslandController.perform(binding)
}

private fun Modifier.islandGestures(s: IslandSettings, expanded: Boolean): Modifier = this
    // Any touch keeps an open card alive.
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Press || event.type == PointerEventType.Release) IslandStore.touch()
            }
        }
    }
    .pointerInput(s.gestures, expanded) {
        val doubleTap = s.gesture(Gesture.DOUBLE_TAP).action != GestureAction.NONE && !expanded
        val longPress = s.gesture(Gesture.LONG_PRESS).action != GestureAction.NONE
        detectTapGestures(
            onTap = {
                if (expanded) {
                    IslandController.haptic()
                    IslandStore.collapse()
                } else fire(s, Gesture.TAP)
            },
            onDoubleTap = if (doubleTap) ({ _: Offset -> fire(s, Gesture.DOUBLE_TAP) }) else null,
            onLongPress = if (longPress) ({ _: Offset -> fire(s, Gesture.LONG_PRESS) }) else null,
        )
    }
    .pointerInput(s.gestures, expanded) {
        // Swipes, measured from where the finger went down to where it lifted, so a quick flick with
        // few touch points still counts. Skipped when something inside (pages, seek bar) scrolled,
        // and after a long press.
        val threshold = 36.dp.toPx()
        val longPressMs = viewConfiguration.longPressTimeoutMillis
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var last = down.position
            var childScrolled = false
            var swiping = false
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val moved = change.positionChangeIgnoreConsumed() != Offset.Zero
                if (change.isConsumed && moved && !swiping) childScrolled = true
                last = change.position
                if (!change.pressed) break
                // Past the touch slop and nothing inside took it: this is a swipe on the island, so
                // claim it (stops the same touch from also counting as a tap).
                if (!childScrolled && moved && (last - down.position).getDistance() > viewConfiguration.touchSlop) {
                    swiping = true
                    change.consume()
                }
            }
            val held = (SystemClock.uptimeMillis() - down.uptimeMillis)
            val d = last - down.position
            val far = maxOf(abs(d.x), abs(d.y)) >= threshold
            if (far && (childScrolled || held >= longPressMs)) {
                app.openisland.core.EventLog.log("swipe ${d.x.toInt()},${d.y.toInt()} px left to ${if (childScrolled) "the card" else "long press"}")
            }
            if (childScrolled || held >= longPressMs || !far) return@awaitEachGesture
            app.openisland.core.EventLog.log("swipe ${d.x.toInt()},${d.y.toInt()} px" + if (expanded) " (open)" else "")
            val g = if (abs(d.y) > abs(d.x)) {
                if (d.y < 0) Gesture.SWIPE_UP else Gesture.SWIPE_DOWN
            } else {
                if (d.x < 0) Gesture.SWIPE_LEFT else Gesture.SWIPE_RIGHT
            }
            if (expanded && g != Gesture.SWIPE_UP) return@awaitEachGesture
            IslandController.swipe(g)
        }
    }

@Composable
private fun SecondaryBubble(a: LiveActivity, s: IslandSettings, colors: IslandColors) {
    val h: Dp = s.collapsedHeightDp.dp
    val icon = h * 0.58f
    Box(
        Modifier
            .size(h)
            .clip(CircleShape)
            .background(colors.background)
            .pointerInput(a.id) {
                detectTapGestures(onTap = {
                    IslandController.haptic()
                    IslandStore.expand(Expanded.Activity(a.id))
                })
            },
        contentAlignment = Alignment.Center
    ) {
        when (a) {
            is MediaActivity -> BitmapImage(a.art, icon, 50.dp, fallback = Icons.Rounded.MusicNote, tint = colors.accent)
            is ChronoActivity -> {
                val (g, t) = chronoGlyph(a)
                Icon(g, null, tint = t, modifier = Modifier.size(icon))
            }
            is NavigationActivity -> BitmapImage(a.maneuverIcon, icon, 4.dp, fallback = Icons.Rounded.Navigation, tint = Blue)
            is ProgressActivity -> ProgressRing(if (a.indeterminate) null else a.fraction, colors.accent, colors.surface, icon)
            is LiveUpdateActivity -> BitmapImage(a.appIcon, icon, 50.dp, fallback = Icons.Rounded.Sensors, tint = colors.accent)
            is ChargingActivity -> Icon(Icons.Rounded.Bolt, null, tint = Green, modifier = Modifier.size(icon))
            is FlashlightActivity -> Icon(Icons.Rounded.FlashlightOn, null, tint = Yellow, modifier = Modifier.size(icon))
        }
    }
}
