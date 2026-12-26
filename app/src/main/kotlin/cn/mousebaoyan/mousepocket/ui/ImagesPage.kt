package cn.mousebaoyan.mousepocket.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import cn.mousebaoyan.mousepocket.forum.save
import cn.mousebaoyan.mousepocket.pocket
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.maxBitmapSize
import coil3.size.Size
import coil3.toBitmap
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val BAR = 48.dp

/** Pictures by themselves: pinched, tapped twice, passed through, saved. */
@Composable
fun ImagesPage(screen: Screen.Images) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(screen.at) { screen.photos.size }
    var zoomed by remember { mutableStateOf(false) }
    suspend fun bitmap(): Bitmap? =
        (SingletonImageLoader.get(context).execute(context.whole(screen.photos[pager.currentPage].large)) as? SuccessResult)?.image?.toBitmap()
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        // Light on the dark, whatever the page under it has.
        val bars = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { before?.let { bars.isAppearanceLightStatusBars = it } }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, userScrollEnabled = !zoomed) { page -> Zoomable(screen.photos[page], { zoomed = it }) { navigator.back() } }
        Row(
            // Dark enough for the buttons to show on a white picture.
            Modifier.fillMaxWidth().background(Brush.verticalGradient(0.7f to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent)).statusBarsPadding().height(BAR + 24.dp).padding(bottom = 24.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Tap(Icons.Close, "关闭", { navigator.back() }, color = Color.White)
            if (screen.photos.size > 1) Words("${pager.currentPage + 1} / ${screen.photos.size}", color = Color.White, style = Type.small)
            Row {
                fun keep(then: (Uri) -> Unit) {
                    scope.launch {
                        val picture = bitmap() ?: return@launch context.pocket.say("图片尚未加载完成，请稍后重试")
                        context.save(picture)?.let(then)
                    }
                }
                Tap(Icons.Share, "分享", { keep(context::share) }, color = Color.White)
                Tap(Icons.Download, "保存到相册", { keep { context.pocket.say("已保存到相册") } }, color = Color.White)
            }
        }
    }
}

/**
 * A picture with all of its pixels, for zooming in and for keeping: by itself the library fits it to the
 * screen, and to 4096 pixels. One this large may be more than a hardware bitmap takes.
 */
private fun Context.whole(url: String) =
    ImageRequest.Builder(this).data(url).size(Size.ORIGINAL).maxBitmapSize(Size.ORIGINAL).allowHardware(false).build()

@Composable
private fun Zoomable(photo: Photo, onZoom: (Boolean) -> Unit, onTap: () -> Unit) {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    fun again() {
        failed = false
        attempt++
    }
    // By itself with another network, as pages are.
    LaunchedEffect(failed) { if (failed) { context.pocket.listener.network.drop(1).filterNotNull().first(); again() } }
    val slow by produceState(false) { delay(800); value = true }
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var ratio by remember { mutableFloatStateOf(1f) }
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current) + with(LocalDensity.current) { BAR.toPx() }
    // A long screenshot opens as wide as the screen, at its top.
    var usual by remember { mutableFloatStateOf(1f) }
    var gliding by remember { mutableStateOf<Job?>(null) }
    var stopped by remember { mutableStateOf(false) }
    fun hold(at: Offset): Offset {
        val width = minOf(size.width.toFloat(), size.height * ratio) * scale.value
        val height = minOf(size.height.toFloat(), size.width / ratio) * scale.value
        val x = ((width - size.width) / 2).coerceAtLeast(0f)
        val y = ((height - size.height) / 2).coerceAtLeast(0f)
        // The first lines of a long one can be pulled out from under the buttons.
        return Offset(at.x.coerceIn(-x, x), at.y.coerceIn(-y, if (usual > 1f) y + bar else y))
    }
    LaunchedEffect(ratio, size) {
        if (size.height == 0) return@LaunchedEffect
        val fills = size.width / (size.height * ratio)
        usual = if (fills > 1.3f) fills else 1f
        scale.snapTo(usual)
        offset = hold(Offset(0f, Float.MAX_VALUE))
    }
    Box(Modifier.fillMaxSize()) {
        // What the page has of it, until all of it is here.
        if (!shown) AsyncImage(photo.src, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        key(attempt) {
            AsyncImage(
                remember { context.whole(photo.large) }, "图片",
                Modifier.fillMaxSize().onSizeChanged { size = it }
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { if (!stopped) onTap() }, onDoubleTap = { at ->
                            scope.launch {
                                val start = scale.value
                                val to = if (start > usual * 1.05f) usual else usual * 2.5f
                                onZoom(to > usual)
                                // What was tapped stays under the finger.
                                val from = offset
                                val there = at - Offset(size.width / 2f, size.height / 2f)
                                scale.animateTo(to) { offset = hold(there + (from - there) * (value / start)) }
                            }
                        })
                    }
                    .pointerInput(Unit) {
                        val decay = splineBasedDecay<Float>(this)
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            stopped = gliding?.isActive == true
                            gliding?.cancel()
                            val speed = VelocityTracker()
                            // Sideways is the next picture until this one is larger than it opened, and up and down
                            // goes along a long one: known, once and for all, before the pager takes the finger.
                            var way = Offset.Zero
                            var along = if (usual > 1f) null else false
                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                way += pan
                                if (along == null && way.getDistance() > viewConfiguration.touchSlop / 2) along = abs(way.y) > abs(way.x)
                                val fingers = event.calculateCentroid(useCurrent = false)
                                // Nowhere once the last finger has left.
                                if (fingers.isSpecified && (event.changes.size > 1 || along == true || scale.value > usual * 1.01f)) {
                                    event.changes.singleOrNull()?.let { speed.addPosition(it.uptimeMillis, it.position) } ?: speed.resetTracking()
                                    val centre = fingers - Offset(size.width / 2f, size.height / 2f)
                                    val new = (scale.value * zoom).coerceIn(1f, usual * 8f)
                                    val grown = new / scale.value
                                    scope.launch { scale.snapTo(new) }
                                    offset = hold(offset + pan + (offset - centre) * (grown - 1))
                                    onZoom(new > usual * 1.01f)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                            val flung = speed.calculateVelocity().let { Offset(it.x, it.y) }
                            val pace = flung.getDistance()
                            if (pace > 0) gliding = scope.launch {
                                val from = offset
                                AnimationState(0f, pace).animateDecay(decay) { offset = hold(from + flung * (value / pace)) }
                            }
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentScale = ContentScale.Fit,
                onSuccess = {
                    ratio = it.painter.intrinsicSize.run { if (height > 0) width / height else 1f }
                    shown = true
                },
                onError = { failed = true },
            )
        }
        if (!shown && (failed || slow)) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).heightIn(min = 48.dp).padding(horizontal = 18.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Words(if (failed) "大图加载失败" else "正在加载大图", style = Type.small, color = Color.White)
                if (failed) TextAction("重试", ::again, color = Color.White)
            }
        }
    }
}
