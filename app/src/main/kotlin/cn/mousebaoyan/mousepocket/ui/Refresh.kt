package cn.mousebaoyan.mousepocket.ui

import android.system.ErrnoException
import android.system.OsConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Forbidden
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** For how long someone may be away from a page and still find it as they left it. */
private const val AWAY = 5 * 60

/** Fetching what a page shows. What is kept shows meanwhile, and stays when this fails. */
@Stable
class Refresh(private val pocket: Pocket, private val scope: CoroutineScope, private val block: suspend () -> Unit) {
    var busy by mutableStateOf(false)
        private set
    /** Why the last one failed, for people. */
    var error by mutableStateOf<String?>(null)
        private set
    /** There is no such thing, or not for this person, so asking again is no use. */
    var gone by mutableStateOf(false)
        private set
    /** It is for members, and nobody is signed in. */
    var closed by mutableStateOf(false)
        private set
    private var left: Long? = null

    fun leave() {
        left = now()
    }

    /** From another page or from outside the app. A new day counts as a visit to 鼠洞 only once something is asked of it. */
    fun back() {
        val left = left ?: return
        if (now() - left > AWAY || now().beijingDay() != left.beijingDay()) go()
    }

    fun go() {
        if (busy) return
        busy = true
        gone = false
        closed = false
        scope.launch {
            try {
                block()
                error = null
            } catch (e: Unreachable) {
                Journal.failed("page: not refreshed", e)
                error = pocket.why(e)
            } catch (e: ApiException) {
                error = e.message
                gone = e.status == 404 || e.status == 403
                closed = e.status == 401
                // The session has ended, then, or the account is frozen, which asking who this is finds out.
                if ((closed || e.status == 403) && pocket.signIn.signedIn) pocket.scope.launch { pocket.account.refresh() }
            } finally {
                busy = false
            }
        }
    }
}

/** Why nothing comes from a site just now, for people. */
fun Pocket.why(e: Unreachable): String = when {
    listener.barred.value || e.forbidden -> "手机设置禁止鼠兜联网"
    listener.network.value != null -> "${e.site.holds}暂时无法更新"
    else -> "网络未连接"
}

/** Some makers' switches for each app's network are none of the system's, which says nothing of them. */
private val Unreachable.forbidden get() = generateSequence<Throwable>(this) { it.cause }.any { it is Forbidden || it is ErrnoException && (it.errno == OsConstants.EACCES || it.errno == OsConstants.EPERM) }

/** Runs [block] when the page opens, when [key] or who is signed in changes, when someone comes back to it after a while, and when asked again; what failed, as soon as they are back or there is another network. */
@Composable
fun rememberRefresh(key: Any?, block: suspend () -> Unit): Refresh {
    val pocket = LocalContext.current.pocket
    val scope = rememberCoroutineScope()
    val refresh = remember(key, rememberSignIn().who) { Refresh(pocket, scope, block) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(refresh) {
        // One put together ahead of being opened doesn't ask for anything yet.
        lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.STARTED) }
        refresh.go()
        combine(pocket.listener.network, pocket.context.visible) { network, seen -> network.takeIf { seen } }.distinctUntilChanged().drop(1)
            .collect { if (it != null && refresh.error != null && !refresh.gone && !refresh.closed) refresh.go() }
    }
    LifecycleResumeEffect(refresh) {
        refresh.back()
        onPauseOrDispose { refresh.leave() }
    }
    return refresh
}

/** In place of what a page shows while nothing of it is kept: grey shapes, or why there is nothing. Signing in fetches it anew. */
@Composable
fun Unfetched(refresh: Refresh) {
    val error = refresh.error
    val pocket = LocalContext.current.pocket
    when {
        error == null || refresh.busy -> Loading { refresh.error != null }
        refresh.closed && !pocket.signIn.signedIn -> Blank(error, action = "登录", onAction = { pocket.signIn.then {} })
        else -> Blank(error, action = if (refresh.gone) null else "重试", onAction = refresh::go)
    }
}

private val GAP = 60.dp

/**
 * Pulled down, the page itself goes along with the finger, and in the room that makes above it the mouse
 * looks out of its hole; both stay until all is fetched.
 */
@Composable
fun Pullable(refresh: Refresh, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val state = rememberPullToRefreshState()
    val haptics = LocalHapticFeedback.current
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(refresh.busy) { if (!refresh.busy) pulled = false }
    val far by remember { derivedStateOf { state.distanceFraction >= 1f } }
    val some by remember { derivedStateOf { state.distanceFraction > 0f } }
    LaunchedEffect(far) { if (far && !pulled) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    Box(
        // Fetching by itself, as when a page opens, isn't announced.
        modifier.fillMaxSize().clipToBounds().pullToRefresh(pulled && refresh.busy, state, threshold = 76.dp) { pulled = true; refresh.go() },
    ) {
        if (some) Box(Modifier.fillMaxWidth().height(GAP).graphicsLayer { translationY = GAP.toPx() * (state.distanceFraction - 1).coerceAtMost(0f) }, Alignment.BottomCenter) {
            Mouse(size = 48.dp, out = state.distanceFraction.coerceIn(0f, 1f), asleep = false)
        }
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = GAP.toPx() * state.distanceFraction }, content = content)
    }
}

/** The tab already open is picked once more: back to the top of [list], or once there, fetched anew. */
@Composable
fun PickedAgain(tab: Tab, list: LazyListState, refresh: Refresh, on: Boolean = true) {
    val navigator = LocalNavigator.current
    val listens by rememberUpdatedState(on)
    LaunchedEffect(navigator, list, refresh) {
        navigator.again.collectLatest {
            if (it != tab || !listens) return@collectLatest
            if (!list.canScrollBackward) return@collectLatest refresh.go()
            // From far down only the last of the way is shown.
            if (list.firstVisibleItemIndex > 12) list.scrollToItem(12)
            list.animateScrollToItem(0)
        }
    }
}

/** Says that what shows is from earlier, and why. Of what was never fetched the page itself says so, but for one that has [other] things to show. */
@Composable
fun Stale(refresh: Refresh, keptAt: Long?, other: Boolean = false) {
    val error = refresh.error ?: return
    if (keptAt == null && !other) return
    val waiting by LocalContext.current.pocket.store.waiting.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxWidth().background(colors.bubble).clickable(onClickLabel = "重试", onClick = refresh::go).padding(horizontal = EDGE, vertical = 5.dp)) {
        // A space goes between a number and the characters around it.
        val time = keptAt?.let { ago(it, now()) }?.let { (if (it.first().isDigit()) " $it" else it) + if (it.last().isDigit()) " " else "" }
        Words(error + time?.let { "，当前显示${it}的内容" }.orEmpty() + if (waiting.isEmpty()) "" else "，${waiting.size} 项改动待同步", style = Type.tiny, color = colors.soft)
    }
}
