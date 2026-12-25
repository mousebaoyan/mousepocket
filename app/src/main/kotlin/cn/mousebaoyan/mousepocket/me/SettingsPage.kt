package cn.mousebaoyan.mousepocket.me

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.EmailSettings
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.MySettings
import cn.mousebaoyan.mousepocket.core.SessionInfo
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.data.Hearing
import cn.mousebaoyan.mousepocket.data.Key
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Theme
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.remind.RingsCard
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.remind.openNotificationSettings
import cn.mousebaoyan.mousepocket.schools.DIRECTIONS
import cn.mousebaoyan.mousepocket.today.SchoolPicks
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.PickRow
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SIDE
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Tick
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Unfold
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.cell
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.copy
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberLook
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.toggleable
import cn.mousebaoyan.mousepocket.ui.upTo
import cn.mousebaoyan.mousepocket.update.AboutBody
import cn.mousebaoyan.mousepocket.update.ChangesBody
import cn.mousebaoyan.mousepocket.update.Update
import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private val PAGES = mapOf(
    "profile" to "个人资料", "privacy" to "隐私", "devices" to "登录设备",
    "remind" to "提醒", "today" to "「今天」页面", "look" to "外观", "who" to "届别和方向", "about" to "关于和更新", "changes" to "更新日志",
)

@Composable
fun SettingsPage(page: String?) {
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(PAGES[page] ?: "设置")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 20.dp)) {
            when (page) {
                "profile" -> ProfileBody()
                "remind" -> Reminders()
                "today" -> TodayChoices()
                "look" -> Looks()
                "privacy" -> Privacy()
                "devices" -> Devices()
                "who" -> Who()
                "about" -> AboutBody()
                "changes" -> ChangesBody()
                else -> Contents()
            }
        }
    }
}

@Composable
private fun Contents() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val update by pocket.updates.state.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf(false) }
    val look = rememberLook()
    val held = remember(look, choices.notify) { !pocket.notices.allowed }
    @Composable
    fun Page(key: String, icon: ImageVector, tone: Tone, note: String? = null, color: Color = colors.soft) = Go(PAGES.getValue(key), { navigator.open(Screen.Settings(key)) }, icon, tone, note, color)
    if (me != null) Card(title = "账号") {
        Page("profile", Icons.Person, Tone.TEAL)
        Page("privacy", Icons.Lock, Tone.SKY)
        Page("devices", Icons.Phone, Tone.PLUM)
    }
    Card(title = "使用") {
        Page("remind", Icons.Bell, Tone.SUN, "无权限".takeIf { held }, colors.red)
        Page("today", Icons.today(null), Tone.ROSE)
        Page("look", Icons.Contrast, Tone.PLUM, choices.theme.label)
        Page("who", Icons.Cap, Tone.TEAL, choices.cohort?.let { "$it 届" } ?: if (choices.landed) "已录取" else "未设置")
    }
    Card(title = "其他") {
        if (update is Update.None) Page("about", Icons.Info, Tone.SKY, BuildConfig.VERSION_NAME) else Page("about", Icons.Info, Tone.SKY, "有新版本", colors.teal)
        if (me != null) Item("退出登录", onClick = { leaving = true }, lead = { Lead(Icons.Leave, Tone.ROSE) }, color = colors.red)
    }
    if (leaving) {
        val waiting by pocket.store.waiting.collectAsStateWithLifecycle()
        val written = waiting.count { it.write.slot == null }
        Ask(
            "退出登录？", "退出", { leaving = false; pocket.account.signOut() }, { leaving = false },
            listOfNotNull(
                "尚有 $written 条回复未发送，退出后将被删除".takeIf { written > 0 },
                "重新登录后，计划和草稿仍可查看",
            ).joinToString("。"),
            danger = true,
        )
    }
}

/** Said under a card, of what is in it. */
@Composable
fun Remark(text: String) = Words(text, Modifier.padding(horizontal = 24.dp).padding(top = 2.dp, bottom = 4.dp), Type.small, colors.soft)

/** What each kind is called on the two sites, whose emails it stands for. */
private class Mails(val forum: List<String> = emptyList(), val clock: List<String> = emptyList())

private val MAILS = mapOf(
    Kind.DEADLINE to Mails(clock = listOf("deadline_soon")),
    Kind.EVENT to null,
    Kind.MOVED to Mails(clock = listOf("deadline_changed")),
    Kind.COLLEGE to Mails(clock = listOf("college_news", "inclusion_result", "feedback_result")),
    Kind.REPLY to Mails(forum = listOf("reply", "mention")),
    Kind.THREAD to Mails(forum = listOf("thread_reply", "watching", "following")),
    Kind.WON to Mails(forum = listOf("solved", "lottery")),
    Kind.LIKES to Mails(forum = listOf("like", "boost", "badge", "level")),
)

/** One page for all of it: how the phone hears, then each kind with its two switches. */
@Composable
private fun Reminders() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val pocket = context.pocket
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val settings by rememberKept(Keys.settings)
    val emails by rememberKept(Keys.emails)
    val look = rememberLook()
    rememberRefresh(me?.id) {
        if (!pocket.account.signedIn()) return@rememberRefresh
        pocket.refreshSettings()
        pocket.sync.fetch(true, Keys.emails, ask = { pocket.account.onClock { pocket.clock.get<EmailSettings>("/me/email-settings") } }) { put(Keys.emails, it) }
    }
    val allowed = remember(look, choices.notify) { pocket.notices.allowed }
    Card {
        if (allowed) Go("确保提醒准时", { pocket.guide.value = true }, Icons.Phone, about = "检查自启动和省电设置")
        else Go("通知未开启", { pocket.guide.value = true }, Icons.Bell, Tone.ROSE, "无权限", colors.red, "无法收到任何提醒")
    }
    RingsCard()
    val live = choices.hearing == Hearing.LIVE
    val standing = remember(look, choices) { live && pocket.notices.open(Kind.LIVE) }
    Card(title = "消息") {
        Toggle("实时接收消息", "关闭后，仅在打开鼠兜时更新", live) { on ->
            pocket.choices.change { copy(hearing = if (on) Hearing.LIVE else Hearing.NEVER) }
            pocket.hear()
        }
        if (standing) Go("隐藏「后台连接」通知", { context.openNotificationSettings(Kind.LIVE) }, about = "不影响接收消息和提醒", to = To.OUT)
        Toggle("夜间静音", "23 点至 8 点，即将截止的除外", choices.quiet) { pocket.choices.change { copy(quiet = it) }; pocket.hear() }
    }
    val mine = settings?.value
    val clock = emails?.value
    val mailed = mine != null || clock != null
    Row(Modifier.padding(start = 24.dp, end = SIDE + 8.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Words("提醒类型", Modifier.weight(1f).semantics { heading() }, Type.section)
        Words("手机", Modifier.width(48.dp), Type.tiny, colors.soft, align = TextAlign.Center)
        if (mailed) Words("邮件", Modifier.width(48.dp), Type.tiny, colors.soft, align = TextAlign.Center)
    }
    Card(Modifier.padding(top = 0.dp)) {
        for ((kind, mails) in MAILS) {
            val shown = remember(look, choices) { pocket.notices.shows(kind) }
            Row(Modifier.fillMaxWidth().cell().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "设置铃声和震动") { if (allowed) context.openNotificationSettings(kind) else pocket.guide.value = true }.heightIn(min = 56.dp).padding(start = EDGE, top = 9.dp, bottom = 9.dp), Arrangement.Center) {
                    Words(kind.label, style = Type.item)
                }
                Tap("${kind.label}，手机提醒", shown) { on ->
                    if (on) return@Tap pocket.letThrough(kind)
                    pocket.choices.change { copy(muted = muted + kind) }
                    pocket.hear()
                }
                if (mailed) MailTick(kind, mails ?: Mails(), mine, clock)
            }
        }
        if (mine != null) Row(Modifier.fillMaxWidth().cell().padding(start = EDGE, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 9.dp)) {
                Words("每周来信", style = Type.item)
                Words("每周一汇总你收到的阅读和赞", style = Type.small, color = colors.soft)
            }
            Tap("每周来信", mine.weekly_email) { on -> pocket.scope.launch { pocket.setForum(json("weekly_email" to on)) { copy(weekly_email = on) } } }
        }
    }
    Remark("点击名称可设置铃声")
}

/** A ring to tick by itself, where what it is for is named at the head of its row and column. */
@Composable
private fun Tap(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Box(
    Modifier.size(48.dp).clip(CircleShape).toggleable(on, role = Role.Checkbox, onValueChange = onChange).semantics { contentDescription = label }, Alignment.Center,
) { Tick(on) }

@Composable
private fun MailTick(kind: Kind, mails: Mails, mine: MySettings?, clock: EmailSettings?) {
    val pocket = LocalContext.current.pocket
    val theirs = clock?.kinds.orEmpty().filter { it.kind in mails.clock }
    // Those the forum never mails have nothing to turn on.
    val prefs = mails.forum.filter { mine?.notify_prefs?.get(it)?.email != null }
    if (theirs.isEmpty() && prefs.isEmpty()) return Spacer(Modifier.width(48.dp))
    Tap("${kind.label}，邮件提醒", theirs.any { it.enabled } || mine?.notify_email == true && prefs.any { mine.notify_prefs.getValue(it).email == true }) { on ->
        pocket.scope.launch {
            if (prefs.isNotEmpty()) pocket.mailFor(prefs, on)
            if (theirs.isNotEmpty()) pocket.sync.act {
                update(Keys.emails) { e -> e.copy(kinds = e.kinds.map { if (it in theirs) it.copy(enabled = on) else it }) }
                send(Write(toClock = true, method = "PATCH", path = "/me/email-settings", slot = "email ${kind.id}", body = json(*theirs.map { it.kind to on }.toTypedArray())), Keys.emails)
            }
        }
    }
}

/** The forum has a switch over all of its emails; with that off, turning one kind on turns on only that. */
private suspend fun Pocket.mailFor(kinds: List<String>, on: Boolean) = sync.act {
    val mine = get(Keys.settings)?.value ?: return@act
    val before = if (mine.notify_email) mine.notify_prefs else mine.notify_prefs.mapValues { it.value.copy(email = it.value.email?.let { false }) }
    val prefs = before + kinds.associateWith { before.getValue(it).copy(email = on) }
    val changed = prefs.filter { (kind, pref) -> pref != mine.notify_prefs[kind] }.map { (kind, pref) -> kind to json("email" to pref.email) }
    setForum(json("notify_email" to true, "notify_prefs" to json(*changed.toTypedArray()))) { copy(notify_email = true, notify_prefs = prefs) }
}

suspend fun Pocket.setForum(body: JsonObject, change: MySettings.() -> MySettings) = sync.act { setForum(body, change = change) }

/** [over] is what else it changes. */
fun Store.Turn.setForum(body: JsonObject, vararg over: Key<*>, change: MySettings.() -> MySettings) {
    update(Keys.settings) { it.change() }
    send(Write(method = "PATCH", path = "/me", slot = "settings ${body.keys} ${(body["notify_prefs"] as? JsonObject)?.keys}", body = body), Keys.settings, *over)
}

suspend fun Pocket.refreshSettings() = sync.fetch(false, Keys.settings, ask = { forum.get<MySettings>("/me/settings") }) { put(Keys.settings, it) }

/** The blocks of 今天, turned off here. */
@Composable
private fun TodayChoices() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    Card { for (block in choices.blocks) Toggle(block.label, null, block !in choices.hidden) { on -> pocket.choices.change { copy(hidden = if (on) hidden - block else hidden + block) } } }
}

@Composable
private fun Looks() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    Card(title = "显示模式") {
        for (theme in Theme.entries) PickRow(theme.label, choices.theme == theme, { pocket.choices.change { copy(theme = theme) } })
    }
    Card(title = "帖子") {
        TextSize(choices.textScale) { pocket.choices.change { copy(textScale = it) } }
        Toggle("按楼层显示", "逐层排列，不使用气泡", choices.byFloor) { pocket.choices.change { copy(byFloor = it) } }
    }
}

private val SIZES = listOf("小" to 0.9f, "标准" to 1f, "大" to 1.15f, "特大" to 1.3f)

/** How large posts are, with a line of text at that size. */
@Composable
private fun TextSize(scale: Float, onPick: (Float) -> Unit) = Cell(space = 10.dp) {
    Words("字号", style = Type.item)
    Box(Modifier.fillMaxWidth().background(colors.bubble, RoundedCornerShape(14.dp)).heightIn(min = 76.dp).padding(horizontal = 14.dp, vertical = 10.dp), Alignment.CenterStart) {
        Words("报名前请核对材料是否齐全", style = Type.body.copy(fontSize = Type.body.fontSize * scale))
    }
    // Earlier versions had others between these.
    val nearest = SIZES.minBy { abs(it.second - scale) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (size in SIZES) Chip(size.first, size == nearest, { onPick(size.second) }) }
}

@Composable
private fun Privacy() {
    val pocket = LocalContext.current.pocket
    val settings by rememberKept(Keys.settings)
    val refresh = rememberRefresh(Unit) { pocket.refreshSettings() }
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val mine = settings?.value
    if (mine == null) return Unfetched(refresh)
    Card {
        Toggle("我的内容仅成员可见", "访客无法看到你的帖子和回复", mine.hide_from_guests) { on -> pocket.scope.launch { pocket.setForum(json("hide_from_guests" to on)) { copy(hide_from_guests = on) } } }
        Toggle("公开我的点赞和关注列表", null, mine.relations_public) { on -> pocket.scope.launch { pocket.setForum(json("relations_public" to on)) { copy(relations_public = on) } } }
        if (mine.proxy_optional) Toggle("允许把我在群里的提问和回答整理到论坛", "由鼬鼬bot 整理，署你的名字", mine.allow_proxy) { on -> pocket.scope.launch { pocket.setForum(json("allow_proxy" to on)) { copy(allow_proxy = on) } } }
    }
    if (mine.usage_optional) Card { Toggle("帮助改进鼠兜", "仅发送使用情况，不含个人内容", choices.tellsUsage, onChange = pocket::tellUsage) }
    else if (choices.tellsUsage) Remark("鼠兜会发送使用情况用于改进，不含个人内容")
}

@Composable
private fun Devices() {
    val pocket = LocalContext.current.pocket
    val now = rememberNow()
    var sessions by remember { mutableStateOf<List<SessionInfo>?>(null) }
    val refresh = rememberRefresh(Unit) { sessions = pocket.forum.get<Items<SessionInfo>>("/me/sessions").items }
    val all = sessions ?: return Unfetched(refresh)
    var more by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val sorted = all.sortedWith(compareBy({ !it.current }, { -it.last_seen_at }))
    val some = if (more) sorted else sorted.upTo(DEVICES)
    Card {
        for (session in some) Item(session.device, about = "最近使用 ${ago(session.last_seen_at, now)}" + (session.ip?.let { "，$it" } ?: ""), lead = { Lead(Icons.Phone, if (session.current) Tone.TEAL else Tone.SKY) }) {
            if (session.current) Words("当前设备", style = Type.small, color = colors.teal)
            else TextAction("下线", { pocket.act { pocket.forum.write("DELETE", "/me/sessions/${session.id}"); refresh.go() } }, color = colors.red)
        }
        if (some.size < sorted.size) Unfold("展开其余 ${sorted.size - some.size} 个", false, { more = true })
        val others = sorted.filter { !it.current }
        if (others.size > 1) Item("下线其他所有设备", onClick = { leaving = true }, lead = { Lead(Icons.Leave, Tone.ROSE) }, color = colors.red)
        if (leaving) Ask("下线其他 ${others.size} 个设备？", "下线", {
            leaving = false
            pocket.act { for (session in others) pocket.forum.write("DELETE", "/me/sessions/${session.id}"); refresh.go() }
        }, { leaving = false }, "这些设备需要重新登录", danger = true)
    }
}

/** How many are listed before the rest is asked for. */
private const val DEVICES = 5

@Composable
private fun Who() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    Card(title = "届别") {
        val current = currentCohort(now())
        val picked = if (choices.landed) 3 else when (choices.cohort) { current -> 0; current + 1 -> 1; else -> 2 }
        cohorts().forEachIndexed { i, (label, note, change) -> PickRow(label, i == picked, { pocket.choices.change(change) }, note, COHORT_ICONS[i].first, COHORT_ICONS[i].second) }
    }
    var picking by remember { mutableStateOf(false) }
    Card(title = "方向") {
        Cell {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (direction in DIRECTIONS) Chip(direction, direction in choices.directions, { pocket.choices.change { copy(directions = if (direction in directions) directions - direction else directions + direction) } })
            }
        }
    }
    Remark(if (choices.landed) "「今天」优先显示相关的提问" else "院校页面默认只显示所选方向的项目")
    // Whoever applies follows colleges instead.
    if (choices.landed) Card { Go("熟悉的学校", { picking = true }, Icons.Cap, note = if (choices.picked.isEmpty()) "未选择" else "${choices.picked.size} 所") }
    if (picking) Sheet({ picking = false }, "熟悉的学校", full = true) {
        SchoolPicks(choices.picked, { name -> pocket.choices.change { copy(picked = if (name in picked) picked - name else picked + name) } }, Modifier.weight(1f, fill = false)) {}
        Pill("完成", { picking = false }, Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp), wide = true)
    }
}

/** In the order of [cohorts]. */
val COHORT_ICONS = listOf(Icons.Flag to Tone.TEAL, Icons.Calendar to Tone.SKY, Icons.Sprout to Tone.PLUM, Icons.Trophy to Tone.SUN)

/** The years someone can be in, with what goes with each; those who have landed are here for others. */
fun cohorts(): List<Triple<String, String, Choices.() -> Choices>> {
    val current = currentCohort(now())
    return listOf(
        Triple("$current 届", "${current - 1} 年保研") { copy(cohort = current, landed = false) },
        Triple("${current + 1} 届", "$current 年保研") { copy(cohort = current + 1, landed = false) },
        Triple("更低年级或仅浏览", "了解往届情况") { copy(cohort = null, landed = false) },
        Triple("已录取", "为学弟学妹解答") { copy(cohort = null, landed = true) },
    )
}
