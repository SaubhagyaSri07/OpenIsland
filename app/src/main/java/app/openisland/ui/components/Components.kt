package app.openisland.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.openisland.ui.theme.Accent
import app.openisland.ui.theme.TextDim

@Composable
fun Section(title: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val jump = LocalJump.current
    val isTarget = jump != null && title != null && title.equals(jump.section, ignoreCase = true)
    var contentY by remember { mutableStateOf<Float?>(null) }
    var flash by remember { mutableStateOf(false) }
    if (isTarget) {
        LaunchedEffect(contentY) {
            val y = contentY ?: return@LaunchedEffect
            jump!!.scroll.animateScrollTo((y - 8f).toInt().coerceAtLeast(0))
            flash = true
            jump.done()
            kotlinx.coroutines.delay(1600)
            flash = false
        }
    }
    val flashColor by androidx.compose.animation.animateColorAsState(
        if (flash) MaterialTheme.colorScheme.primary else Color.Transparent, label = "jump"
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(
                if (isTarget) Modifier.onGloballyPositioned { c ->
                    if (contentY == null) contentY = c.positionInRoot().y - jump!!.viewportTop() + jump.scroll.value
                } else Modifier
            )
    ) {
        if (title != null) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                color = TextDim,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp).semantics { heading() }
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(2.dp, flashColor, RoundedCornerShape(22.dp)),
            content = content
        )
        if (footer != null) Footer(footer)
    }
}

/** Short footers show in full; long ones show their first sentence and a "Learn more" link. */
@Composable
private fun Footer(text: String) {
    val firstEnd = text.indexOf(". ").takeIf { it in 20..140 }
    if (text.length <= 140 || firstEnd == null) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = TextDim, modifier = Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp))
        return
    }
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp).animateContentSize()) {
        Text(if (open) text else text.substring(0, firstEnd + 1), style = MaterialTheme.typography.bodySmall, color = TextDim)
        Text(
            if (open) "Show less" else "Learn more",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { open = !open }
                .minimumInteractiveComponentSize()
                .padding(vertical = 4.dp),
        )
    }
}

/** Where a search result should land: the section to scroll to on the screen just opened. */
class JumpTarget(val section: String, val scroll: ScrollState, val viewportTop: () -> Float, val done: () -> Unit)

val LocalJump = staticCompositionLocalOf<JumpTarget?> { null }

/** A scrolling screen body that can scroll to a section picked in search. */
@Composable
fun ScrollScreen(jumpTo: String?, onJumped: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    var top by remember { mutableFloatStateOf(0f) }
    val target = jumpTo?.let { JumpTarget(it, scroll, { top }, onJumped) }
    CompositionLocalProvider(LocalJump provides target) {
        Column(
            modifier
                .fillMaxSize()
                .onGloballyPositioned { top = it.positionInRoot().y }
                .verticalScroll(scroll),
            content = content
        )
    }
}

/** Lets any screen offer "Undo" after a reset; the app shows it as a snackbar. */
object Undo {
    data class Offer(val message: String, val before: app.openisland.settings.IslandSettings)
    val offers = kotlinx.coroutines.flow.MutableSharedFlow<Offer>(extraBufferCapacity = 4)
    fun offer(message: String, before: app.openisland.settings.IslandSettings) { offers.tryEmit(Offer(message, before)) }
}

@Composable
fun RowBase(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Accent,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(iconTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = iconTint, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else TextDim)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextDim)
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, icon: ImageVector? = null, enabled: Boolean = true) {
    // The whole row is one switch for TalkBack and touch; the Switch itself only shows the state.
    Box(Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        RowBase(title, subtitle, icon, enabled = enabled) {
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
fun NavRow(title: String, subtitle: String? = null, icon: ImageVector? = null, iconTint: Color = Accent, value: String? = null, onClick: () -> Unit) {
    RowBase(title, subtitle, icon, iconTint, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Long values shorten with "…" so the row's own title never gets squeezed onto two lines.
            if (value != null) Text(
                value, style = MaterialTheme.typography.bodyMedium, color = TextDim,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
            Icon(Icons.Rounded.ChevronRight, null, tint = TextDim)
        }
    }
}

/** Slider that only commits when the user lets go, so the overlay isn't re-laid out on every pixel. */
@Composable
fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    format: (Float) -> String = { "%.0f".format(it) },
    steps: Int = 0,
    live: Boolean = false,
) {
    var local by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(format(local), style = MaterialTheme.typography.bodyMedium, color = TextDim)
        }
        Slider(
            value = local,
            onValueChange = { local = it; if (live) onChange(it) },
            onValueChangeFinished = { onChange(local) },
            valueRange = range,
            steps = steps,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, title: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(8.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { o ->
                FilterChip(
                    selected = o == selected,
                    onClick = { onSelect(o) },
                    label = { Text(label(o)) },
                    leadingIcon = if (o == selected) ({ Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }) else null,
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(50),
                )
            }
        }
    }
}

val SWATCHES = listOf(
    0xFF8AA4FF, 0xFF0A84FF, 0xFF64D2FF, 0xFF30D158, 0xFFFFD60A, 0xFFFF9F0A,
    0xFFFF453A, 0xFFFF375F, 0xFFBF5AF2, 0xFFFFFFFF, 0xFF8E8E93, 0xFF000000,
).map { it.toInt() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorRow(title: String, selected: Int, onSelect: (Int) -> Unit, swatches: List<Int> = SWATCHES) {
    var showHex by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { showHex = true }) { Text("#%06X".format(selected and 0xFFFFFF)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            swatches.forEach { c ->
                val isSel = (c or 0xFF000000.toInt()) == (selected or 0xFF000000.toInt())
                Box(
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .selectable(selected = isSel, role = Role.RadioButton) { onSelect(c) }
                        .semantics { contentDescription = "Colour #%06X".format(c and 0xFFFFFF) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .border(if (isSel) 3.dp else 1.dp, if (isSel) Accent else Color(0x33808080), CircleShape)
                    )
                }
            }
        }
    }
    if (showHex) HexDialog(selected, onDismiss = { showHex = false }, onPick = { onSelect(it); showHex = false })
}

@Composable
private fun HexDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var text by remember { mutableStateOf("%08X".format(initial)) }
    val parsed = text.removePrefix("#").let { t ->
        when (t.length) {
            6 -> t.toLongOrNull(16)?.let { (it or 0xFF000000L).toInt() }
            8 -> t.toLongOrNull(16)?.toInt()
            else -> null
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom colour") },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = text, onValueChange = { text = it.take(9) }, singleLine = true,
                    label = { Text("Hex (RRGGBB or AARRGGBB)") }
                )
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(parsed?.let { Color(it) } ?: Color.Transparent))
            }
        },
        confirmButton = { TextButton(enabled = parsed != null, onClick = { parsed?.let(onPick) }) { Text("Use") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Row that opens a radio-list dialog. */
@Composable
fun <T> PickerRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    icon: ImageVector? = null,
    subtitle: ((T) -> String?)? = null,
) {
    var open by remember { mutableStateOf(false) }
    NavRow(title, icon = icon, value = label(selected), onClick = { open = true })
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(options) { o ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .selectable(selected = o == selected, role = Role.RadioButton) { onSelect(o); open = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = o == selected, onClick = null)
                            Column {
                                Text(label(o))
                                subtitle?.invoke(o)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = TextDim) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } }
        )
    }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

/**
 * A list you can reorder by dragging each row's handle. TalkBack users get "Move up" / "Move down"
 * actions on each row instead.
 */
@Composable
fun <T> ReorderableList(
    items: List<T>,
    label: (T) -> String,
    onMove: (from: Int, to: Int) -> Unit,
    row: @Composable (item: T, handle: Modifier, dragging: Boolean) -> Unit,
) {
    var dragIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<Int, Int>() }
    val currentItems by rememberUpdatedState(items)
    val move by rememberUpdatedState(onMove)
    Column {
        items.forEachIndexed { i, item ->
            val dragging = dragIndex == i
            if (i > 0) Divider()
            Box(
                Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (dragging) dragOffset else 0f
                        shadowElevation = if (dragging) 12f else 0f
                    }
                    .background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                    .onSizeChanged { heights[i] = it.height }
                    .semantics(mergeDescendants = false) {
                        customActions = buildList {
                            if (i > 0) add(CustomAccessibilityAction("Move ${label(item)} up") { move(i, i - 1); true })
                            if (i < items.size - 1) add(CustomAccessibilityAction("Move ${label(item)} down") { move(i, i + 1); true })
                        }
                    }
            ) {
                val handle = Modifier.pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragIndex = i; dragOffset = 0f },
                        onDragEnd = { dragIndex = null; dragOffset = 0f },
                        onDragCancel = { dragIndex = null; dragOffset = 0f },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffset += amount.y
                            val cur = dragIndex ?: return@detectDragGestures
                            val down = heights[cur + 1] ?: heights[cur] ?: return@detectDragGestures
                            val up = heights[cur - 1] ?: heights[cur] ?: return@detectDragGestures
                            if (dragOffset > down / 2f && cur < currentItems.size - 1) {
                                move(cur, cur + 1); dragIndex = cur + 1; dragOffset -= down
                            } else if (dragOffset < -up / 2f && cur > 0) {
                                move(cur, cur - 1); dragIndex = cur - 1; dragOffset += up
                            }
                        },
                    )
                }
                row(item, handle, dragging)
            }
        }
    }
}
