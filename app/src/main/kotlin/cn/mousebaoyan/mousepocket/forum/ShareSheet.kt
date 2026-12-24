package cn.mousebaoyan.mousepocket.forum

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.plain
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Code
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.PocketTheme
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Tick
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.share
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A few floors as one picture, which people in a QQ group read without opening anything
 * (docs/experience.md §5.6). Who said it is left out unless asked for.
 */
@Composable
fun ShareSheet(thread: ThreadDetail?, floors: List<Floor>, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shown = remember(floors) { floors.filter { it.post.gone() == null } }
    var picked by remember { mutableStateOf(setOfNotNull(shown.firstOrNull()?.post?.floor)) }
    var names by remember { mutableStateOf(false) }
    var drawing by remember { mutableStateOf(false) }
    val layer = rememberGraphicsLayer()
    Sheet(onClose, if (drawing) "生成图片" else "选择楼层", full = true) {
        if (!drawing) {
            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp)) {
                items(shown, key = { it.post.floor }) { floor ->
                    val on = floor.post.floor in picked
                    Row(
                        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { picked = if (on) picked - floor.post.floor else (picked + floor.post.floor).take(12).toSet() }.padding(horizontal = 22.dp, vertical = 9.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        Tick(on)
                        Words("${floor.post.author.display_name}：${floor.blocks.plain()}", Modifier.weight(1f), Type.small, lines = 2)
                    }
                }
            }
            Pill("生成图片（${picked.size} 层）", { drawing = true }, Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), enabled = picked.isNotEmpty(), wide = true)
        } else {
            Row(Modifier.padding(horizontal = 22.dp)) { Chip("显示名字", names, { names = !names }) }
            Box(Modifier.weight(1f, fill = false).heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                Box(Modifier.clip(RoundedCornerShape(16.dp)).drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }) {
                    PocketTheme(dark = false) { Picture(thread, shown.filter { it.post.floor in picked }, names) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
                Pill("保存到相册", {
                    scope.launch {
                        context.save(layer.toImageBitmap().asAndroidBitmap())
                        context.pocket.say("已保存到相册")
                        onClose()
                    }
                }, Modifier.weight(1f), look = Look.QUIET, wide = true)
                Pill("分享", {
                    scope.launch {
                        context.share(context.save(layer.toImageBitmap().asAndroidBitmap()))
                        onClose()
                    }
                }, Modifier.weight(1f), wide = true)
            }
        }
    }
}

@Composable
private fun Picture(thread: ThreadDetail?, floors: List<Floor>, names: Boolean) {
    Column(Modifier.width(340.dp).background(colors.paper).padding(20.dp), Arrangement.spacedBy(10.dp)) {
        Words(thread?.title.orEmpty(), style = Type.title, weight = FontWeight.Bold, color = colors.ink)
        val people = floors.map { it.post.author }.distinctBy { it.id to it.number }
        for (floor in floors) {
            val who = people.indexOfFirst { same(it, floor.post.author) }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Words(if (names) floor.post.author.display_name else if (thread != null && same(floor.post.author, thread.author)) "楼主" else "群友 ${who + 1}", style = Type.tiny, color = colors.soft)
                // As on the page: the post itself lies flat, and answers are in bubbles.
                val first = floor.post.floor == 1
                Box(if (first) Modifier else Modifier.background(colors.bubble, RoundedCornerShape(5.dp, 16.dp, 16.dp, 16.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    CompositionLocalProvider(LocalContentColor provides colors.ink, LocalInset provides if (first) null else colors.paper) { BodyView(floor.blocks, spacing = 6) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Mouse(size = 40.dp, asleep = false)
            Column(Modifier.weight(1f)) {
                Words("鼠洞", style = Type.small, weight = FontWeight.SemiBold, color = colors.ink)
                Words(thread?.url.orEmpty().removePrefix("https://"), style = Type.tiny, color = colors.soft, lines = 1)
            }
            Code(thread?.url.orEmpty(), Modifier.size(64.dp))
        }
    }
}

/** Room for one more among the phone's pictures, where other apps find it; no permission is needed for one's own. */
fun Context.newPicture(type: String): Uri {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "mousepocket-${System.currentTimeMillis()}")
        put(MediaStore.Images.Media.MIME_TYPE, type)
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/鼠兜")
    }
    return checkNotNull(contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)) { "No gallery" }
}

suspend fun Context.save(bitmap: Bitmap): Uri = withContext(Dispatchers.IO) {
    val uri = newPicture("image/png")
    contentResolver.openOutputStream(uri)!!.use { bitmap.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
    uri
}
