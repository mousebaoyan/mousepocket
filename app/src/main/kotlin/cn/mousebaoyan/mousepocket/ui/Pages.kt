package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Page
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.pocket
import kotlinx.coroutines.launch

/** A list fetched as it is scrolled through. It isn't kept, but is still there on coming back to its page from another, for whoever was shown it. */
@Stable
class Pages<T>(private val pocket: Pocket, val key: (T) -> Any, private val fetch: suspend (cursor: String?) -> Page<T>) : ViewModel() {
    /** Null until the first have come. */
    var items by mutableStateOf<List<T>?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var next: String? = null
    private var busy = false

    init {
        more()
    }

    fun more() {
        if (busy || items != null && next == null) return
        busy = true
        viewModelScope.launch {
            try {
                val page = fetch(next)
                // What was put in front meanwhile has the last ones of a page come again.
                items = (items.orEmpty() + page.items).distinctBy(key)
                next = page.next_cursor
                error = null
            } catch (e: Unreachable) {
                error = pocket.why(e)
            } catch (e: ApiException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun <T> rememberPages(name: String, key: (T) -> Any, fetch: suspend (cursor: String?) -> Page<T>): Pages<T> {
    val pocket = LocalContext.current.pocket
    return viewModel(key = "$name ${rememberSignIn().who}") { Pages(pocket, key, fetch) }
}

/** Its items, the next page as its end comes near, and [none] where there are none. */
fun <T> LazyListScope.paged(pages: Pages<T>, none: String, row: @Composable (T) -> Unit) {
    val items = pages.items
    itemsIndexed(items.orEmpty(), { _, item -> pages.key(item) }) { i, item ->
        if (i >= items!!.size - 5) LaunchedEffect(items.size) { pages.more() }
        Box(Modifier.slice(i == 0, i == items.lastIndex)) { row(item) }
    }
    tail(pages, none)
}

/** After its items: what kept the next ones, that the first are on their way, or [none]. */
fun <T> LazyListScope.tail(pages: Pages<T>, none: String) {
    val items = pages.items
    when {
        pages.error != null -> item("error") { Blank(pages.error!!, action = "重试", onAction = pages::more, mouse = items == null) }
        items == null -> item("loading") { Loading { pages.error != null } }
        items.isEmpty() -> item("none") { Blank(none, mouse = false) }
    }
}

/**
 * Goes first in a list whose beginning changes. A list stays by the first row it shows, so what came in
 * before that would be above it, out of sight for whoever is at the top; before this nothing comes in.
 */
fun LazyListScope.top() = item("top") { Spacer(Modifier.height(1.dp)) }

fun LazyGridScope.top() = item("top", { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(1.dp)) }

/** A list of its own for each of [what] it may show, so that another one starts at its top. */
@Composable
fun rememberListOf(vararg what: Any?): LazyListState = rememberSaveable(*what, saver = LazyListState.Saver) { LazyListState() }
