package cn.mousebaoyan.mousepocket.ui

import android.os.SystemClock
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** For pages that come up where they are rather than from the side. */
const val FADES = "fades"

private val MOVE = spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = 0.0005f)
/** How far a page gives way to the one coming over it, and how dark it gets. */
private const val GIVES = 0.24f
private const val DIMS = 0.14f
/** Those further down are put together again on the way back to them. */
private const val KEPT = 3

/** A page over the four at the bottom. */
private class Layer(val entry: NavEntry<Screen>, at: Float) {
    val key = entry.contentKey
    val fades = entry.metadata[FADES] == true
    val whole = entry.metadata[WHOLE] == true
    /** 1 is out of sight to the right, 0 in its place. */
    val shift = Animatable(at, MOVE.visibilityThreshold!!)
    var leaving by mutableStateOf(false)
}

/**
 * Every page someone has open, one over another (docs/experience.md §14). What is under the top one stays
 * as it was, and the four at the bottom are kept once seen, so that nothing is put together again on the
 * way back or as the tab changes. No two pages show through each other: each has a ground of its own.
 */
@Composable
fun PageStack(navigator: Navigator, pages: (Screen) -> NavEntry<Screen>) {
    val scope = rememberCoroutineScope()
    val stacks = Tab.entries.associateWith { tab ->
        key(tab) {
            rememberDecoratedNavEntries(navigator.stackOf(tab), listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()), pages)
        }
    }
    val over = stacks.getValue(navigator.tab).drop(1)
    val keys = over.map { it.contentKey }
    val layers = remember { mutableStateListOf<Layer>().apply { over.forEach { add(Layer(it, 0f)) } } }
    fun clearUnder(layer: Layer) = layers.removeAll { it.leaving && layers.indexOf(it) < layers.indexOf(layer) }
    var tab by remember { mutableStateOf(navigator.tab) }
    LaunchedEffect(navigator.tab, keys) {
        if (tab != navigator.tab) {
            tab = navigator.tab
            layers.clear()
            over.forEach { layers += Layer(it, 0f) }
            return@LaunchedEffect
        }
        // One brought up from further down comes in like any other.
        val from = layers.indexOfLast { !it.leaving && it.key == keys.lastOrNull() }
        if (from >= 0 && layers.drop(from + 1).any { !it.leaving && it.key in keys }) layers.removeAt(from)
        val here = layers.filter { !it.leaving }
        val gone = here.filter { it.key !in keys }
        val new = over.filter { entry -> here.none { it.key == entry.contentKey } }
        // One that comes in goes over what it takes the place of, which is gone once that is hidden. A page may be put together only once at a time,
        // so one opened again on its way out turns round.
        new.forEach { entry ->
            val back = layers.find { it.key == entry.contentKey }?.also { layers.remove(it); it.leaving = false }
            layers += back ?: Layer(entry, 1f)
        }
        for (layer in gone) {
            layer.leaving = true
            if (new.isEmpty() && layer === here.last()) {
                clearUnder(layer)
                scope.launch {
                    layer.shift.animateTo(1f, MOVE)
                    if (layer.leaving) layers.remove(layer)
                }
            } else if (new.isEmpty()) layers.remove(layer)
        }
    }
    PredictiveBackHandler(navigator.stack.size > 1 || navigator.tab != Tab.TODAY) { progress ->
        val top = layers.lastOrNull { !it.leaving }
        try {
            progress.collect { top?.shift?.snapTo(it.progress * 0.3f) }
            navigator.back()
        } catch (e: CancellationException) {
            scope.launch { top?.shift?.animateTo(0f, MOVE) }
            throw e
        }
    }
    val latest = over.associateBy { it.contentKey }
    val shown = @Composable { from: List<Layer> ->
        from.forEachIndexed { i, layer ->
            // The same page may be open under two of the four, each where it was left.
            key(tab, layer.key) {
                val above = from.getOrNull(i + 1)
                // Its first frame may take a while, and is not part of the way in.
                LaunchedEffect(layer, layer.leaving) {
                    if (layer.leaving) return@LaunchedEffect
                    layer.shift.animateTo(0f, MOVE)
                    clearUnder(layer)
                }
                Page(layer, above) { if (i >= from.size - KEPT) (latest[layer.key] ?: layer.entry).Content() }
            }
        }
    }
    if (isWide()) Beside(navigator, stacks, layers, shown)
    else Box(Modifier.fillMaxSize().clipToBounds()) {
        Page(null, layers.firstOrNull()) { Roots(navigator, stacks, covered = layers.any { !it.leaving }) }
        shown(layers)
    }
}

/** [own] is null for the four. While something is [above] it, and on its way out, a page is there to look at, not to touch or hear. */
@Composable
private fun Page(own: Layer?, above: Layer?, content: @Composable () -> Unit) {
    val under = above != null && !above.leaving
    val shut = under || own?.leaving == true
    fun covered() = above?.let { 1 - it.shift.value } ?: 0f
    Surface(
        Modifier.fillMaxSize().graphicsLayer {
            val shift = own?.shift?.value ?: 0f
            if (own?.fades == true) alpha = 1 - shift
            else translationX = size.width * (shift - if (above?.fades == true) 0f else GIVES * covered())
        }.drawWithContent {
            val covered = covered()
            // Wholly behind another there is nothing of it to draw.
            if (covered >= 1f) return@drawWithContent
            if (own != null && !own.fades && own.shift.value > 0f) {
                val wide = 14.dp.toPx()
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.07f)), -wide, 0f), Offset(-wide, 0f), Size(wide, size.height))
            }
            drawContent()
            if (covered > 0f && above?.fades != true) drawRect(Color.Black, alpha = covered * DIMS)
        }.then(if (shut) Modifier.clearAndSetSemantics { }.untouched() else Modifier),
        color = colors.paper, contentColor = colors.ink,
    ) {
        CompositionLocalProvider(LocalLifecycleOwner provides rememberLifecycleOwner(if (under) Lifecycle.State.STARTED else Lifecycle.State.RESUMED), content)
    }
}

/** How long nothing has to be touched for the moment to be a quiet one. */
private const val QUIET = 900L

/**
 * The four at the bottom: only the one that is open has a place, the others wait as they were left. Those not
 * opened yet are put together in quiet moments, of what is on the phone, so that opening one takes no time.
 */
@Composable
private fun Roots(navigator: Navigator, stacks: Map<Tab, List<NavEntry<Screen>>>, covered: Boolean) {
    var made by remember { mutableStateOf(setOf(navigator.tab)) }
    if (navigator.tab !in made) made += navigator.tab
    val touched = remember { longArrayOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) {
        for (tab in Tab.entries) {
            do delay(QUIET / 2) while (SystemClock.uptimeMillis() - touched[0] < QUIET)
            made += tab
        }
    }
    Column(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    touched[0] = SystemClock.uptimeMillis()
                }
            }
        },
    ) {
        Box(Modifier.weight(1f)) {
            for (tab in Tab.entries) if (tab in made) key(tab) {
                val here = tab == navigator.tab
                val state = if (!here) Lifecycle.State.CREATED else if (covered) Lifecycle.State.STARTED else Lifecycle.State.RESUMED
                CompositionLocalProvider(LocalLifecycleOwner provides rememberLifecycleOwner(state)) {
                    Box(if (here) Modifier.fillMaxSize() else Modifier.layout { page, constraints -> page.measure(constraints); layout(constraints.maxWidth, constraints.maxHeight) {} }) { stacks.getValue(tab).first().Content() }
                }
            }
        }
        if (!LocalWide.current) TabBar(navigator)
    }
}

/** With room for two, one of the four on the left, and on the right what was opened from it (docs/experience.md §16). */
@Composable
private fun Beside(navigator: Navigator, stacks: Map<Tab, List<NavEntry<Screen>>>, layers: List<Layer>, shown: @Composable (List<Layer>) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalWide provides true) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                SideRail(navigator.tab)
                VerticalDivider(color = colors.line)
                Box(Modifier.weight(0.42f).fillMaxHeight().background(colors.ground).navigationBarsPadding()) {
                    CompositionLocalProvider(LocalNavigator provides remember(navigator) { navigator.besideWhatItOpens() }) { Roots(navigator, stacks, covered = false) }
                }
                VerticalDivider(color = colors.line)
                Box(Modifier.weight(0.58f).fillMaxHeight().clipToBounds(), Alignment.Center) {
                    Mouse()
                    shown(layers.filter { !it.whole })
                }
            }
        }
        shown(layers.filter { it.whole })
    }
}
