package cn.mousebaoyan.mousepocket.forum

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Still
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Whole
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import coil3.compose.AsyncImage
import java.io.IOException
import kotlinx.serialization.Serializable

/** Pictures picked with the system's own picker, which needs no permission. */
@Composable
fun rememberPicturePicker(composer: Composer): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(9), composer::attach)
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** The phone's own camera; what it takes is among the phone's pictures as well. */
@Composable
fun rememberCamera(composer: Composer): () -> Unit {
    val context = LocalContext.current
    var going by rememberSaveable { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = going ?: return@rememberLauncherForActivityResult
        going = null
        if (taken) composer.attach(listOf(uri)) else context.contentResolver.delete(uri, null, null)
    }
    return {
        val uri = context.newPicture("image/jpeg")
        going = uri
        launcher.launch(uri)
    }
}

/** Pictures pasted, dropped here or sent by the keyboard are added like any others. */
@Composable
fun Modifier.takesPictures(composer: Composer): Modifier = contentReceiver(
    remember(composer) {
        ReceiveContentListener { content ->
            if (!content.hasMediaType(MediaType.Image)) return@ReceiveContentListener content
            val images = mutableListOf<Uri>()
            content.consume { item -> item.uri?.let(images::add) == true }.also { composer.attach(images) }
        }
    },
)

@Composable
fun Pictures(composer: Composer, modifier: Modifier = Modifier) {
    if (composer.images.isEmpty()) return
    LazyRow(modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // The same one may be there twice, so none has a key.
        items(composer.images) { image ->
            Box(Modifier.size(68.dp).clip(RoundedCornerShape(12.dp)).background(colors.bubble)) {
                AsyncImage(image.source, "图片", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (image.going) CircularProgressIndicator(Modifier.align(Alignment.Center).size(24.dp), colors.teal, 2.5.dp)
                image.error?.let { Words(it, Modifier.fillMaxSize().background(colors.paper.copy(alpha = 0.85f)).padding(5.dp), Type.tiny, colors.clay) }
                Box(
                    Modifier.align(Alignment.TopEnd).size(28.dp).clickable(role = Role.Button, onClickLabel = "移除这张图片") { composer.images -= image }.padding(5.dp)
                        .background(colors.ink.copy(alpha = 0.7f), CircleShape),
                    Alignment.Center,
                ) { Mark(Icons.Close, 11.dp, colors.paper, "移除这张图片") }
            }
        }
    }
}

@Composable
fun Mentions(composer: Composer) {
    if (composer.suggested.isEmpty()) return
    LazyRow(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(composer.suggested, key = { it.id }) { user ->
            Row(
                Modifier.clip(CircleShape).background(colors.bubble).clickable { composer.mention(user) }.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Avatar(user, 26.dp)
                Words(user.display_name, style = Type.small, lines = 1)
            }
        }
    }
}

/**
 * The line at the foot of a thread, ready at any time. [blocked] is why this person can't reply;
 * [start] has the keyboard up as it opens. A null [anonymous] is nobody's to say here.
 */
@Composable
fun ReplyBar(
    composer: Composer, replyingTo: String?, onForget: () -> Unit, onSend: () -> Unit, focus: FocusRequester,
    blocked: String?, start: Boolean, anonymous: Boolean?, canChoose: Boolean, onAnonymous: (Boolean) -> Unit,
) {
    var full by remember { mutableStateOf(false) }
    val pick = rememberPicturePicker(composer)
    val signIn = rememberSignIn()
    val focusManager = LocalFocusManager.current
    Column(Modifier.fillMaxWidth().background(colors.paper).imePadding().navigationBarsPadding()) {
        Rule()
        AnimatedVisibility(replyingTo != null) {
            Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Words("回复 ${replyingTo.orEmpty()}", Modifier.weight(1f), Type.small, colors.soft, lines = 1)
                Tap(Icons.Close, "取消回复", onForget, size = 16.dp, color = colors.soft)
            }
        }
        if (blocked != null) {
            Words(blocked, Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 15.dp), Type.small, colors.soft)
            return@Column
        }
        var started by rememberSaveable { mutableStateOf(!start) }
        LaunchedEffect(Unit) {
            if (!started) focus.requestFocus()
            started = true
        }
        Column(Modifier.padding(horizontal = 12.dp)) {
            Mentions(composer)
            Pictures(composer)
        }
        if (canChoose && !composer.isBlank) {
            Row(Modifier.padding(horizontal = 10.dp)) {
                Pill(if (anonymous == true) "匿名回复" else "实名回复", { onAnonymous(anonymous != true) }, look = if (anonymous == true) Look.PICKED else Look.QUIET, icon = if (anonymous == true) Icons.EyeOff else Icons.Eye)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            Tap(Icons.Image, "添加图片", { signIn.then(pick) }, color = colors.soft)
            Field(
                composer.text, if (anonymous == true) "匿名回复" else "回复内容",
                Modifier.weight(1f).focusRequester(focus).takesPictures(composer).onFocusChanged {
                    if (it.isFocused && !signIn.signedIn) {
                        focusManager.clearFocus()
                        signIn.then { focus.requestFocus() }
                    }
                },
                lines = 6,
                trail = {
                    if (composer.text.text.length > 40 || '\n' in composer.text.text) Tap(Icons.Open, "全屏编辑", { full = true }, size = 18.dp, color = colors.soft)
                },
            )
            Box(Modifier.size(48.dp), Alignment.Center) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(if (composer.ready) colors.teal else colors.bubble)
                        .clickable(enabled = composer.ready, role = Role.Button, onClickLabel = "发送", onClick = onSend),
                    Alignment.Center,
                ) { Mark(Icons.Send, 20.dp, if (composer.ready) colors.onTeal else colors.soft, "发送") }
            }
        }
    }
    if (full) Whole({ full = false }) {
        FullEditor(composer, "回复", if (anonymous == true) "匿名回复" else "回复", { full = false }) { full = false; onSend() }
    }
}

@Serializable
private data class Rendered(val html: String)

/** The whole screen to write on, with what formats it and a look at how it comes out. */
@Composable
fun FullEditor(composer: Composer, title: String, send: String, onClose: () -> Unit, error: String? = null, busy: Boolean = false, onSend: () -> Unit) {
    val pocket = LocalContext.current.pocket
    var preview by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<List<Block>?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(preview, busy) { if (!preview && !busy) focus.requestFocus() }
    LaunchedEffect(preview) {
        if (!preview) return@LaunchedEffect
        shown = null
        failed = null
        try {
            val answer = pocket.forum.write("POST", "/preview", json("markdown" to pocket.pictures.settle(composer.markdown())))
            shown = bodyOf(ApiJson.decodeFromString<Rendered>(answer).html)
        } catch (_: IOException) {
            failed = "网络未连接，无法预览"
        } catch (e: ApiException) {
            failed = e.message
        }
    }
    Column(Modifier.fillMaxSize().background(colors.paper).statusBarsPadding().imePadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.Close, "收起", onClose)
            Words(title, Modifier.weight(1f), Type.title.copy(fontWeight = FontWeight.SemiBold))
            Pill(if (preview) "编辑" else "预览", { preview = !preview }, look = Look.QUIET, enabled = !composer.isBlank)
            Pill(send, onSend, Modifier.padding(start = 8.dp, end = EDGE - 4.dp), enabled = composer.ready && !busy)
        }
        // What is said in passing would be under this.
        error?.let { Words(it, Modifier.fillMaxWidth().background(colors.clayWash).padding(horizontal = EDGE, vertical = 6.dp), Type.small, colors.clay) }
        if (preview) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(EDGE)) {
                failed?.let { Words(it, color = colors.clay) }
                shown?.let { BodyView(it) } ?: if (failed == null) CircularProgressIndicator(Modifier.size(28.dp), colors.teal, 3.dp) else Unit
            }
        } else {
            if (busy && composer.isBlank) CircularProgressIndicator(Modifier.padding(EDGE).size(28.dp), colors.teal, 3.dp)
            Still(busy, Modifier.weight(1f)) {
                Field(
                    composer.text, if (busy) "" else "请输入内容", Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = EDGE, vertical = 8.dp).focusRequester(focus).takesPictures(composer),
                    lines = Int.MAX_VALUE, filled = false, minHeight = 200.dp,
                )
            }
            Still(busy) {
                Column {
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        Mentions(composer)
                        Pictures(composer)
                    }
                    FormatBar(composer)
                }
            }
        }
    }
}

@Composable
fun FormatBar(composer: Composer, modifier: Modifier = Modifier) {
    val pick = rememberPicturePicker(composer)
    val shoot = rememberCamera(composer)
    Rule()
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Tap(Icons.Image, "添加图片", pick)
        Tap(Icons.Camera, "拍照", shoot)
        for ((label, act) in listOf<Pair<String, () -> Unit>>(
            "粗体" to { composer.wrap("**") },
            "标题" to { composer.startLine("## ") },
            "引用" to { composer.startLine("> ") },
            "列表" to { composer.startLine("- ") },
            "剧透" to { composer.wrap("||") },
            "代码" to { composer.wrap("```\n", "\n```") },
            "链接" to { composer.wrap("[", "](https://)") },
        )) {
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = act).padding(horizontal = 11.dp), Alignment.Center) { Words(label, style = Type.small) }
        }
    }
}
