package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.pocket
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LOOK_MS = 500L
private const val READ_MS = 2000L
private const val IDLE_MS = 3 * 60_000L
private const val REPORT_MS = 60_000L

/**
 * Counts what is read here the way the site's own pages do (鼠洞's design §8.9): a floor half in sight,
 * or filling half the screen, for two seconds; and the time, while the page moves now and then. Told
 * to the site each minute and on leaving.
 */
private class Reader(private val pocket: Pocket, private val threadId: Int) {
    private val looked = HashMap<Int, Long>()
    private val fresh = sortedSetOf<Int>()
    private var millis = 0L
    private var told = System.currentTimeMillis()
    private var moved = System.currentTimeMillis()
    private var at = -1

    fun look(list: LazyListState, floorOf: (Any) -> Int?, known: Set<Int>) {
        val now = System.currentTimeMillis()
        val place = list.firstVisibleItemIndex * 100_000 + list.firstVisibleItemScrollOffset
        if (place != at) moved = now
        at = place
        val info = list.layoutInfo
        val top = info.viewportStartOffset
        val bottom = info.viewportEndOffset - info.afterContentPadding
        for (item in info.visibleItemsInfo) {
            val floor = floorOf(item.key) ?: continue
            if (floor in known || floor in fresh) continue
            val shown = minOf(item.offset + item.size, bottom) - maxOf(item.offset, top)
            if (shown * 2 < item.size && shown * 2 < bottom - top) continue
            val time = (looked[floor] ?: 0) + LOOK_MS
            looked[floor] = time
            if (time >= READ_MS) fresh += floor
        }
        if (now - moved < IDLE_MS) millis += LOOK_MS
        if (now - told > REPORT_MS) tell()
    }

    fun tell() {
        val seconds = (millis / 1000).toInt()
        if (fresh.isEmpty() && seconds < 5) return
        val floors = merge(fresh.map { it to it })
        fresh.clear()
        millis = 0
        told = System.currentTimeMillis()
        // Of the app, not the page: leaving is when most is told.
        pocket.scope.launch { pocket.threads.read(threadId, floors, seconds.coerceAtMost(120)) }
    }
}

/** [floorOf] a list item's key; [known] were read before and don't count again. */
@Composable
fun TrackReading(threadId: Int, list: LazyListState, known: Set<Int>, floorOf: (Any) -> Int?) {
    val pocket = LocalContext.current.pocket
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val before by rememberUpdatedState(known)
    val floor by rememberUpdatedState(floorOf)
    LaunchedEffect(threadId) {
        val reader = Reader(pocket, threadId)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (true) {
                    delay(LOOK_MS)
                    reader.look(list, floor, before)
                }
            } finally {
                reader.tell()
            }
        }
    }
}
