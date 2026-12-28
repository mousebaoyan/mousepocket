package cn.mousebaoyan.mousepocket.forum

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Still
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.ask
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.quick
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.said
import coil3.compose.AsyncImage
import java.io.IOException

/** Pictures picked with the system's own picker, which needs no permission. */
@Composable
fun rememberPicturePicker(composer: Composer): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(AT_ONCE), composer::attach)
    return { launcher.ask(context, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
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
        context.newPicture("image/jpeg")?.let { uri ->
            going = uri
            launcher.ask(context, uri)
        }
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
                    Modifier.align(Alignment.TopEnd).size(28.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "移除这张图片") { composer.images -= image }.padding(5.dp)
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

/** As whom something is written, for whoever writes it to see: their own face, or a mouse where nobody is to know. */
@Composable
fun Face(who: Writer?, seed: Int, size: Dp, modifier: Modifier = Modifier) {
    val said = if (who == null) "未登录" else if (who.anonymous) "匿名" else "以「${who.display_name}」的身份"
    Crossfade(who, modifier.said(said), quick(), label = "face") {
        if (it == null) Lead(Icons.Person, Tone.TEAL, size, colors.bubble) else Avatar(it, size, seed = seed)
    }
}

/**
 * The line at the foot of a thread, ready at any time: [who] is as whom it goes out. [blocked] is why this person can't reply;
 * [start] has the keyboard up as it opens. [onAnonymous] is there where it is theirs to say whether they are named, and [onFull] has a whole page for it,
 * under which this lies [covered].
 */
@Composable
fun ReplyBar(
    composer: Composer, who: Writer?, seed: Int, replyingTo: String?, onForget: () -> Unit, onSend: () -> Unit, focus: FocusRequester,
    blocked: String?, start: Boolean, onAnonymous: ((Boolean) -> Unit)?, covered: Boolean, onFull: () -> Unit,
) {
    val signIn = rememberSignIn()
    val focusManager = LocalFocusManager.current
    val place = rememberKeyboardPlace { focus.requestFocus() }
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(colors.paper)) {
        Rule()
        AnimatedVisibility(replyingTo != null) {
            Row(Modifier.fillMaxWidth().padding(start = EDGE, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Words("回复 ${replyingTo.orEmpty()}", Modifier.weight(1f), Type.small, colors.soft, lines = 1)
                Tap(Icons.Close, "取消回复", onForget, size = 16.dp, color = colors.soft)
            }
        }
        if (blocked != null) {
            Words(blocked, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = EDGE, vertical = 15.dp), Type.small, colors.soft)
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
        fun send() {
            // What was sent is to be seen.
            place.close()
            focusManager.clearFocus()
            onSend()
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            Box(Modifier.height(48.dp), Alignment.Center) { Face(who, seed, 34.dp) }
            Field(
                composer.text, if (who?.anonymous == true) "匿名回复" else "回复内容",
                Modifier.weight(1f).padding(vertical = 2.dp).focusRequester(focus).takesPictures(composer).onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused && !signIn.signedIn) {
                        focusManager.clearFocus()
                        signIn.then { focus.requestFocus() }
                    }
                },
                lines = 6, only = GoesOn,
            )
            Box(Modifier.size(48.dp), Alignment.Center) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(if (composer.ready) colors.teal else colors.bubble)
                        .clickable(enabled = composer.ready, role = Role.Button, onClickLabel = "发送", onClick = ::send),
                    Alignment.Center,
                ) { Mark(Icons.Send, 20.dp, if (composer.ready) colors.onTeal else colors.soft, "发送") }
            }
        }
        AnimatedVisibility((focused || place.panel != null) && !isCramped(), enter = expandVertically(quick()) + fadeIn(quick()), exit = shrinkVertically(quick()) + fadeOut(quick())) {
            Tools(composer, place, roomy = false) {
                Anonymity(who, onAnonymous)
                Tap(Icons.Grow, "展开编辑", { place.close(); onFull() }, color = colors.soft, size = 20.dp)
            }
        }
        KeyboardRoom(place, composer, leaves = !covered)
    }
}

/** Whether they are named, where that is theirs to say. */
@Composable
fun Anonymity(who: Writer?, onAnonymous: ((Boolean) -> Unit)?) {
    if (onAnonymous != null) Chip("匿名", who?.anonymous == true, { onAnonymous(who?.anonymous != true) })
}

/** The whole page to write on; how it comes out is a tab away. [about] is what this is, and [trail] is at the end of its tools. */
@Composable
fun FullEditor(
    composer: Composer, send: String, onClose: () -> Unit, modifier: Modifier = Modifier, about: String? = null, error: String? = null, busy: Boolean = false,
    trail: @Composable RowScope.() -> Unit = {}, onSend: () -> Unit,
) {
    val pocket = LocalContext.current.pocket
    val focused = LocalFocusManager.current
    var preview by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<List<Block>?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val place = rememberKeyboardPlace { focus.requestFocus() }
    LaunchedEffect(preview, busy) { if (!preview && !busy) focus.requestFocus() }
    LaunchedEffect(preview) {
        if (!preview) return@LaunchedEffect
        place.close()
        focused.clearFocus()
        shown = null
        failed = null
        if (composer.isBlank) return@LaunchedEffect run { failed = "暂无内容" }
        try {
            shown = bodyOf(pocket.threads.preview(pocket.pictures.settle(composer.markdown())))
        } catch (_: IOException) {
            failed = "网络未连接，无法预览"
        } catch (e: ApiException) {
            failed = e.message
        }
    }
    Column(modifier.fillMaxSize().background(colors.paper).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.Shrink, "收起", onClose, size = 20.dp)
            Tabs(remember { listOf("编辑", "预览") }, if (preview) 1 else 0, { preview = it == 1 }, Modifier.weight(1f), ground = colors.paper)
            Pill(send, onSend, Modifier.padding(start = 12.dp, end = EDGE - 4.dp), enabled = composer.ready && !busy)
        }
        about?.takeUnless { isCramped() }?.let { Words(it, Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 6.dp), Type.small, colors.soft, lines = 1) }
        // What is said in passing would be under this.
        error?.let { Words(it, Modifier.fillMaxWidth().background(colors.clayWash).padding(horizontal = EDGE, vertical = 6.dp), Type.small, colors.clay) }
        if (preview) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(EDGE)) {
                failed?.let { Words(it, color = colors.soft) }
                shown?.let { BodyView(it) } ?: if (failed == null) CircularProgressIndicator(Modifier.size(28.dp), colors.teal, 3.dp) else Unit
            }
        } else {
            if (busy && composer.isBlank) CircularProgressIndicator(Modifier.padding(EDGE).size(28.dp), colors.teal, 3.dp)
            Still(busy, Modifier.weight(1f)) {
                Field(
                    composer.text, if (busy) "" else "请输入内容", Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = EDGE, vertical = 8.dp).focusRequester(focus).takesPictures(composer),
                    lines = Int.MAX_VALUE, filled = false, minHeight = 200.dp, only = GoesOn,
                )
            }
            Still(busy) {
                Column {
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        Mentions(composer)
                        Pictures(composer)
                    }
                    Rule()
                    if (!isCramped()) Tools(composer, place, roomy = true, trail = trail)
                    KeyboardRoom(place, composer)
                }
            }
        }
    }
}
