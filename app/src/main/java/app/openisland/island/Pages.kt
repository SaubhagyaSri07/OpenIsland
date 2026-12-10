package app.openisland.island

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.openisland.core.Expanded
import app.openisland.core.IslandStore
import app.openisland.core.LiveActivity
import app.openisland.core.NotificationItem
import app.openisland.settings.IslandSettings

/** One swipeable page of the open island. */
private sealed class Page(val key: String) {
    class Activity(val id: String) : Page("a:$id")
    class Notification(val notificationKey: String) : Page("n:$notificationKey")
    data object Shortcuts : Page("shortcuts")

    fun toExpanded(): Expanded = when (this) {
        is Activity -> Expanded.Activity(id)
        is Notification -> Expanded.Notification(notificationKey)
        Shortcuts -> Expanded.QuickPanel
    }
}

private fun pageKey(e: Expanded): String = when (e) {
    is Expanded.Activity -> "a:${e.id}"
    is Expanded.Notification -> "n:${e.key}"
    else -> "shortcuts"
}

/**
 * The open island as swipeable pages: every live activity (music, navigation, timers…) in priority
 * order, the current notification, and the shortcuts page. Dots show where you are.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun IslandPages(
    e: Expanded,
    s: IslandSettings,
    colors: IslandColors,
    activities: Map<String, LiveActivity>,
    notification: NotificationItem?,
    interactive: Boolean,
) {
    val pages: List<Page> = remember(activities, notification?.key, s.integrationOrder, s.integrationEnabled, s.ignoredMediaApps) {
        IslandStore.sortedActivities(activities, s).map { Page.Activity(it.id) } +
            listOfNotNull(notification?.let { Page.Notification(it.key) }) +
            Page.Shortcuts
    }
    val currentPages by rememberUpdatedState(pages)
    val target = pageKey(e)
    val pagerState = rememberPagerState(initialPage = pages.indexOfFirst { it.key == target }.coerceAtLeast(0)) { pages.size }

    // Opened at a specific page from outside (tapping the side bubble, a gesture): go there.
    LaunchedEffect(target, pages.size) {
        val idx = currentPages.indexOfFirst { it.key == target }
        if (idx >= 0 && idx != pagerState.currentPage) pagerState.animateScrollToPage(idx)
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            app.openisland.core.EventLog.log(
                if (scrolling) "pages scrolling" else "pages stopped at ${pagerState.currentPage} (${"%.2f".format(pagerState.currentPageOffsetFraction)})"
            )
        }
    }

    // Swiping tells the island which card is open, so auto-collapse and notification timing follow it.
    if (interactive) {
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { index ->
                app.openisland.core.EventLog.log("page $index of ${currentPages.size}")
                val page = currentPages.getOrNull(index) ?: return@collect
                val open = IslandStore.expanded.value ?: return@collect
                val next = page.toExpanded()
                if (pageKey(open) != page.key) IslandStore.expand(next)
            }
        }
    }

    Column(Modifier.fillMaxWidth().animateContentSize(islandSpring(s))) {
        HorizontalPager(
            state = pagerState,
            key = { i -> currentPages.getOrNull(i)?.key ?: i },
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().then(if (app.openisland.BuildConfig.DEBUG) Modifier.pagerTouchLog() else Modifier),
        ) { i ->
            Box(Modifier.fillMaxWidth()) {
                when (val p = currentPages.getOrNull(i)) {
                    is Page.Activity -> activities[p.id]?.let { ActivityCard(it, s, colors) }
                    is Page.Notification -> notification?.takeIf { it.key == p.notificationKey }?.let { NotificationCard(it, colors) }
                    Page.Shortcuts -> QuickPanel(s, colors)
                    null -> Unit
                }
            }
        }
        if (pages.size > 1) PageDots(pages.size, pagerState.currentPage, colors)
    }
}

@Composable
private fun PageDots(count: Int, current: Int, colors: IslandColors) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { i ->
            val width by animateDpAsState(if (i == current) 16.dp else 6.dp, label = "dot")
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .width(width)
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (i == current) colors.text else colors.textDim.copy(alpha = 0.4f))
            )
        }
    }
}

/** Debug builds: logs what touches reach the pages and who claimed them. */
private fun Modifier.pagerTouchLog(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var moves = 0
        var claimedBefore = 0
        var claimedAfter = 0
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.firstOrNull() ?: break
            if (!c.pressed) break
            moves++
            if (c.isConsumed) claimedBefore++
            val after = awaitPointerEvent(PointerEventPass.Final)
            after.changes.firstOrNull()?.let { if (it.isConsumed) claimedAfter++ }
            if (after.changes.firstOrNull()?.pressed == false) break
        }
        app.openisland.core.EventLog.log("pages touch: $moves moves, claimed above $claimedBefore, claimed inside $claimedAfter")
    }
}
