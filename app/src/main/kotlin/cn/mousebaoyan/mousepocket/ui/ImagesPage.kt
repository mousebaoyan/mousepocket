package cn.mousebaoyan.mousepocket.ui

import android.graphics.Bitmap
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import coil3.toBitmap
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Pictures by themselves: pinched, tapped twice, passed through, saved. */
@Composable
fun ImagesPage(screen: Screen.Images) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(screen.at) { screen.urls.size }
    var zoomed by remember { mutableStateOf(false) }
    suspend fun bitmap(): Bitmap? {
        val request = ImageRequest.Builder(context).data(screen.urls[pager.currentPage]).allowHardware(false).build()
        return (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
    }
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        // Light on the dark, whatever the page under it has.
        val bars = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { before?.let { bars.isAppearanceLightStatusBars = it } }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, userScrollEnabled = !zoomed) { page -> Zoomable(screen.urls[page], { zoomed = it }) { navigator.back() } }
        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent))).statusBarsPadding().padding(bottom = 14.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Tap(Icons.Close, "关闭", { navigator.back() }, color = Color.White)
            if (screen.urls.size > 1) Words("${pager.currentPage + 1} / ${screen.urls.size}", color = Color.White, style = Type.small)
            Row {
                Tap(Icons.Share, "分享", {
                    scope.launch {
                        bitmap()?.let { context.share(context.save(it)) }
                    }
                }, color = Color.White)
                Tap(Icons.Download, "保存到相册", { scope.launch { context.pocket.say(if (bitmap()?.let { context.save(it) } != null) "已保存到相册" else "图片尚未加载完成，无法保存") } }, color = Color.White)
            }
        }
    }
}

@Composable
private fun Zoomable(url: String, onZoom: (Boolean) -> Unit, onTap: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var ratio by remember { mutableFloatStateOf(1f) }
    // A long screenshot opens as wide as the screen, at its top.
    var usual by remember { mutableFloatStateOf(1f) }
    fun hold(at: Offset): Offset {
        val width = minOf(size.width.toFloat(), size.height * ratio) * scale.value
        val height = minOf(size.height.toFloat(), size.width / ratio) * scale.value
        val x = ((width - size.width) / 2).coerceAtLeast(0f)
        val y = ((height - size.height) / 2).coerceAtLeast(0f)
        return Offset(at.x.coerceIn(-x, x), at.y.coerceIn(-y, y))
    }
    LaunchedEffect(ratio, size) {
        if (size.height == 0) return@LaunchedEffect
        val fills = size.width / (size.height * ratio)
        usual = if (fills > 1.3f) fills else 1f
        scale.snapTo(usual)
        offset = hold(Offset(0f, Float.MAX_VALUE))
    }
    AsyncImage(
        url, "图片",
        Modifier.fillMaxSize().onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = { at ->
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
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        // Sideways is the next picture until this one is larger than it opened.
                        val along = usual > 1f && abs(pan.y) > abs(pan.x)
                        if (event.changes.size > 1 || along || scale.value > usual * 1.01f) {
                            val centre = event.calculateCentroid(useCurrent = false) - Offset(size.width / 2f, size.height / 2f)
                            val new = (scale.value * zoom).coerceIn(1f, usual * 8f)
                            val grown = new / scale.value
                            scope.launch { scale.snapTo(new) }
                            offset = hold(offset + pan + (offset - centre) * (grown - 1))
                            onZoom(new > usual * 1.01f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationX = offset.x
                translationY = offset.y
            },
        contentScale = ContentScale.Fit,
        onSuccess = { ratio = it.painter.intrinsicSize.run { if (height > 0) width / height else 1f } },
    )
}
