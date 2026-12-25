package cn.mousebaoyan.mousepocket.forum

import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.mousebaoyan.mousepocket.pocket
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LOOK_MS = 500L

/** Counts what is read of a thread while its page is in front. [floorOf] a list item's key, null of what isn't one or was read before; [typed] is what is being written. */
@Composable
fun TrackReading(threadId: Int, list: LazyListState, typed: () -> CharSequence, floorOf: (Any) -> Int?) {
    val pocket = LocalContext.current.pocket
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val floor by rememberUpdatedState(floorOf)
    val words by rememberUpdatedState(typed)
    LaunchedEffect(threadId) {
        // Of the app, not the page: leaving is when most is told.
        val reading = Reading { floors, seconds -> pocket.scope.launch { pocket.threads.read(threadId, floors, seconds) } }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            reading.start(SystemClock.elapsedRealtime())
            try {
                while (true) {
                    delay(LOOK_MS)
                    val place = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
                    reading.look(SystemClock.elapsedRealtime(), list.floorsInSight(floor), place to words())
                }
            } finally {
                reading.stop(SystemClock.elapsedRealtime())
            }
        }
    }
}

/** Those half in sight, or filling half the screen. */
private fun LazyListState.floorsInSight(floorOf: (Any) -> Int?): List<Int> {
    val top = layoutInfo.viewportStartOffset
    val bottom = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    return layoutInfo.visibleItemsInfo.filter { item ->
        val shown = minOf(item.offset + item.size, bottom) - maxOf(item.offset, top)
        shown * 2 >= minOf(item.size, bottom - top)
    }.mapNotNull { floorOf(it.key) }
}
