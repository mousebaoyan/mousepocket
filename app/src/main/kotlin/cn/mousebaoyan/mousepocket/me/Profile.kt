package cn.mousebaoyan.mousepocket.me

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Background
import cn.mousebaoyan.mousepocket.core.Frame
import cn.mousebaoyan.mousepocket.core.MySettings
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.UserStatus
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.Typing
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Drawing
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.ask
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.selectable
import coil3.compose.AsyncImage
import kotlinx.serialization.json.JsonObject

private val BACKDROPS = mapOf("mist" to "晨雾", "paper" to "纸笺", "waves" to "海浪", "sunrise" to "日出", "stars" to "星空", "aurora" to "极光", "shimmer" to "流光", "gilded" to "鎏金")
private val FRAMES = mapOf(
    "teal" to "青环", "apricot" to "杏环", "flow" to "流转", "breath" to "呼吸", "laurel" to "桂冠", "sprout" to "新芽",
    "gilt" to "金边", "trophy" to "奖杯", "wreath" to "花环", "confetti" to "彩带", "medal" to "纪念章",
)
private val FACES = listOf("📚", "💪", "🎯", "✍️", "☕", "🌙", "😴", "🤯", "🎉", "🍀", "🏖️", "🐭")

/** One's own card as others see it, and under it all that can be changed of it. */
@Composable
fun ProfileBody() {
    val context = LocalContext.current
    val pocket = context.pocket
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val id = me?.id ?: return
    val user by rememberKept(Keys.user(id))
    val settings by rememberKept(Keys.settings)
    val refresh = rememberRefresh(id) { together({ pocket.refreshSettings() }, { pocket.people.open(id) }) }
    var asking by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pocket.act {
            if (!pocket.pictures.wear(uri)) return@act pocket.say("无法使用这张图片，请选择其他图片")
            pocket.say("头像已更新")
            pocket.seenAnew(id)
        }
    }
    val shown = user?.value
    val mine = settings?.value
    if (shown == null || mine == null) return Unfetched(refresh)
    /** [seen] is what others will see of it, there before the forum has said so. */
    fun change(body: JsonObject, settings: MySettings.() -> MySettings, seen: User.() -> User = { this }) {
        asking = null
        pocket.act {
            pocket.sync.act {
                update(Keys.user(id)) { it.seen() }
                setForum(body, Keys.user(id), change = settings)
            }
            pocket.seenAnew(id)
        }
    }
    Portrait(shown, shown.display_name, shown.avatar_url, id, standingOf(shown.level, shown.role, shown.title), Modifier.padding(horizontal = SIDE, vertical = 6.dp).clip(CARD).background(colors.card))
    Card(title = "资料") {
        Go("头像", { asking = "avatar" }, note = if (mine.avatar_custom) "自定义" else "跟随 QQ")
        Go("名字", { asking = "name" }, note = shown.display_name)
        Go("个性签名", { asking = "bio" }, note = shown.bio.ifBlank { "未填写" })
        Go("状态", { asking = "status" }, note = mine.user_status?.let { "${it.emoji} ${it.text}" } ?: "未设置")
        if (mine.title_badges.isNotEmpty()) Go("头衔", { asking = "title" }, note = mine.title_badges.find { it.id == mine.title_badge_id }?.name ?: "跟随 QQ")
    }
    Card(title = "背景") {
        Tiles(listOf<String?>(null) + mine.unlocked.backgrounds.filter { it in BACKDROPS }, mine.background, { BACKDROPS[it] ?: "无" }, { key -> change(json("background" to key), { copy(background = key) }) { copy(background = key?.let { Background(preset = it) }) } }) { key ->
            if (key == null) Mark(Icons.Close, 20.dp, colors.soft) else AsyncImage("file:///android_asset/backdrops/$key.webp", null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
    Card(title = "头像框") {
        Tiles(listOf<String?>(null) + mine.unlocked.frames.filter { it in FRAMES }, mine.frame, { FRAMES[it] ?: "无" }, { key -> change(json("frame" to key), { copy(frame = key) }) { copy(frame = key?.let { Frame(it) }) } }) { key ->
            Avatar(shown.display_name, shown.avatar_url, id, 42.dp)
            if (key != null) Drawing("frames/$key.svg", Modifier.requiredSize(42.dp * 1.24f))
        }
    }
    Words("等级提升后可使用更多背景和头像框", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), Type.small, colors.soft)
    when (asking) {
        "avatar" -> Sheet({ asking = null }, "头像") {
            SheetItem("从相册选择", { asking = null; pick.ask(context, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Icons.Image)
            if (mine.avatar_custom) SheetItem("使用 QQ 头像", {
                asking = null
                pocket.act {
                    pocket.forum.write("DELETE", "/me/avatar")
                    pocket.say("已改为使用 QQ 头像")
                    pocket.seenAnew(id)
                }
            }, Icons.Refresh)
        }
        "name" -> Typing("名字", "不超过 24 个字", shown.display_name, 24, { asking = null }, extra = if (mine.custom_name != null) "使用 QQ 昵称" to { change(json("custom_name" to null), { copy(custom_name = null) }) } else null) { name ->
            change(json("custom_name" to name), { copy(custom_name = name) }) { copy(display_name = name) }
        }
        "bio" -> Typing("个性签名", "不超过 60 个字", shown.bio, 60, { asking = null }, extra = if (mine.custom_bio != null) "使用 QQ 签名" to { change(json("custom_bio" to null), { copy(custom_bio = null) }) } else null) { bio ->
            change(json("custom_bio" to bio), { copy(custom_bio = bio) }) { copy(bio = bio) }
        }
        "status" -> StatusSheet(mine.user_status, { asking = null }) { status ->
            change(json("user_status" to status?.let { json("emoji" to it.emoji, "text" to it.text, "until" to it.until) }), { copy(user_status = status) }) { copy(user_status = status) }
        }
        "title" -> Sheet({ asking = null }, "头衔") {
            SheetPick("QQ 群的专属头衔", mine.title_badge_id == null, { change(json("title_badge_id" to null), { copy(title_badge_id = null) }) })
            for (badge in mine.title_badges) SheetPick(badge.name, badge.id == mine.title_badge_id, { change(json("title_badge_id" to badge.id), { copy(title_badge_id = badge.id) }) { copy(title = badge.name) } }, metalOf(badge.tier))
        }
    }
}

/** Oneself as the forum has one now, wherever that shows. The first sends what was changed before it asks. */
private suspend fun Pocket.seenAnew(id: Int) {
    people.open(id)
    together({ account.refresh() }, { refreshSettings() })
}

/** Looks side by side, the one in use marked; null is none. */
@Composable
private fun Tiles(keys: List<String?>, picked: String?, name: (String?) -> String, onPick: (String?) -> Unit, look: @Composable (String?) -> Unit) {
    LazyRow(Modifier.fillMaxWidth().cell(), contentPadding = PaddingValues(EDGE), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(keys) { key ->
            val on = key == picked
            Column(
                Modifier.clip(RoundedCornerShape(14.dp)).selectable(on, role = Role.RadioButton) { onPick(key) }.padding(bottom = 2.dp), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(68.dp).clip(RoundedCornerShape(14.dp)).background(colors.bubble).border(if (on) 2.dp else 0.dp, if (on) colors.teal else Color.Transparent, RoundedCornerShape(14.dp)), Alignment.Center) { look(key) }
                Words(name(key), style = Type.tiny, color = if (on) colors.teal else colors.soft, weight = if (on) FontWeight.SemiBold else null)
            }
        }
    }
}

/** A face and a few words beside one's name, for as long as they are true. */
@Composable
private fun StatusSheet(now: UserStatus?, onClose: () -> Unit, onDone: (UserStatus?) -> Unit) {
    val text = rememberTextFieldState(now?.text.orEmpty())
    var face by remember { mutableStateOf(now?.emoji ?: FACES[0]) }
    var until by remember { mutableStateOf(now?.until) }
    // One that ends keeps doing so when only its words are changed.
    val ends = remember { listOf("不清除" to null) + listOfNotNull(now?.until?.let { moment(it, now()) to it }) + listOf(1, 3, 7).map { "$it 天后" to now() + it * 86_400L } }
    Sheet(onClose, "状态", foot = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            if (now != null) Pill("清除状态", { onDone(null) }, Modifier.weight(1f), Look.QUIET, wide = true)
            Pill("保存", { onDone(UserStatus(face, text.text.toString().trim(), until)) }, Modifier.weight(1f), enabled = text.text.isNotBlank(), wide = true)
        }
    }) {
        Column(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(12.dp)) {
            FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 6) {
                for (item in FACES + listOfNotNull(now?.emoji?.takeIf { it !in FACES })) Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp)).background(if (item == face) colors.tealWash else Color.Transparent).selectable(item == face, role = Role.RadioButton) { face = item }, Alignment.Center,
                ) { Words(item, style = Type.title.copy(fontSize = 22.sp)) }
            }
            Field(text, "如「夏令营冲刺中」", Modifier.fillMaxWidth(), only = InputTransformation.maxLengthTrim(30))
            Column {
                Words("自动清除", style = Type.small, color = colors.soft)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((label, at) in ends) Chip(label, until == at, { until = at }) }
            }
        }
    }
}
