package cn.mousebaoyan.mousepocket.me

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.EmailSettings
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.MySettings
import cn.mousebaoyan.mousepocket.core.Rings
import cn.mousebaoyan.mousepocket.core.SessionInfo
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.remind.inWords
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.data.Hearing
import cn.mousebaoyan.mousepocket.data.Key
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Theme
import cn.mousebaoyan.mousepocket.data.TodayBlock
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.CalendarChoice
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.remind.RingsBody
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.remind.openNotificationSettings
import cn.mousebaoyan.mousepocket.schools.DIRECTIONS
import cn.mousebaoyan.mousepocket.today.SchoolPicks
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Folds
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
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
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private val PAGES = mapOf(
    "profile" to "个人资料", "privacy" to "隐私", "devices" to "登录设备",
    "remind" to "提醒", "rings" to "截止和活动提醒", "today" to "「今天」页面", "look" to "外观", "who" to "届别和方向", "about" to "关于和更新", "changes" to "更新日志",
)

@Composable
fun SettingsPage(page: String?) {
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar(PAGES[page] ?: "设置")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 20.dp)) {
            when (page) {
                "profile" -> ProfileBody()
                "remind" -> Reminders()
                "rings" -> RingsBody()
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
        Page("remind", Icons.Bell, Tone.SUN, if (held) "无权限" else choices.hearing.label, if (held) colors.red else colors.soft)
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
                "鼠洞和鼠钟将同时退出登录，此账号保存在本机的内容也将删除",
                "计划和进度保存在鼠钟，重新登录后仍可查看",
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
    Kind.DAILY to null,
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
        if (allowed) Go("手机设置", { pocket.guide.value = true }, Icons.Phone, note = "通知已开启", about = "检查自启动和省电")
        else Go("通知未开启", { pocket.guide.value = true }, Icons.Bell, Tone.ROSE, "无权限", colors.red, "无法收到任何提醒")
        Go("截止和活动提醒", { navigator.open(Screen.Settings("rings")) }, Icons.Clock, Tone.SUN, about = "提醒时间、再次提醒和准时提醒")
    }
    Card(title = "接收方式") {
        for (hearing in Hearing.entries) PickRow(hearing.label, choices.hearing == hearing, { pocket.choices.change { copy(hearing = hearing) }; pocket.scope.launch { pocket.listener.start() } }, hearing.about)
    }
    Remark("截止提醒由本机闹钟发出，不受此项影响")
    val standing = remember(look, choices) { choices.hearing == Hearing.LIVE && pocket.notices.open(Kind.LIVE) }
    if (standing) Card { Go("隐藏「后台连接」通知", { context.openNotificationSettings(Kind.LIVE) }, about = "在打开的页面中关闭这一类通知，新消息和提醒不受影响", to = To.OUT) }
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
                    val about = when (kind) {
                        Kind.DEADLINE -> Rings.DEADLINE.inWords(choices.rings.deadline, true)
                        Kind.EVENT -> Rings.EVENT.inWords(choices.rings.event, false)
                        else -> kind.about
                    }
                    if (about.isNotEmpty()) Words(about, style = Type.small, color = colors.soft)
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
                Words("每周一汇总你上周的分享被阅读和获赞的次数", style = Type.small, color = colors.soft)
            }
            Tap("每周来信", mine.weekly_email) { on -> pocket.scope.launch { pocket.setForum(json("weekly_email" to on)) { copy(weekly_email = on) } } }
        }
    }
    Remark("点击名称可设置铃声和震动。邮件发送至你的 QQ 邮箱")
    Card(title = "提醒方式") {
        if (mailed) Toggle("手机已提醒的不再发送邮件", "关闭后，手机和邮件均会提醒", !choices.mailToo) { on ->
            pocket.choices.change { copy(mailToo = !on) }
            pocket.scope.launch { pocket.listener.start() }
        }
        Toggle("锁屏时显示内容", "关闭后仅显示「有人回复了你」", choices.showOnLock) { pocket.choices.change { copy(showOnLock = it) } }
        val quiet = choices.quietFrom != choices.quietTo
        Toggle("夜间静音", "夜间仅显示提醒，不发出声音，12 小时内截止的除外", quiet) { pocket.choices.change { if (it) copy(quietFrom = 23, quietTo = 8) else copy(quietFrom = 0, quietTo = 0) } }
        Folds(quiet) {
            Row(Modifier.fillMaxWidth().cell().padding(horizontal = EDGE, vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Hour(choices.quietFrom, "静音开始时间", listOf(20, 21, 22, 23, 0, 1, 2)) { pocket.choices.change { copy(quietFrom = it) } }
                Words("至", color = colors.soft)
                Hour(choices.quietTo, "静音结束时间", listOf(5, 6, 7, 8, 9, 10, 11)) { pocket.choices.change { copy(quietTo = it) } }
            }
        }
        CalendarChoice()
    }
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

@Composable
private fun Hour(hour: Int, title: String, hours: List<Int>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Pill("$hour 点", { open = true }, look = Look.QUIET)
    if (open) Sheet({ open = false }, title) {
        FlowRow(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(8.dp)) { for (item in hours) Chip("$item 点", item == hour, { open = false; onPick(item) }) }
    }
}

/** The blocks of 今天, turned off here and dragged into the order someone wants. */
@Composable
private fun TodayChoices() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var order by remember { mutableStateOf(choices.blocks) }
    var held by remember { mutableStateOf<TodayBlock?>(null) }
    var pulled by remember { mutableFloatStateOf(0f) }
    val height = with(LocalDensity.current) { ROW.toPx() }
    fun move(block: TodayBlock, by: Int) {
        val from = order.indexOf(block)
        val to = (from + by).coerceIn(order.indices)
        if (to == from) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    fun keep() = pocket.choices.change { copy(order = if (order == copy(order = emptyList()).blocks) emptyList() else order) }
    Remark("无内容的部分不会显示。拖动右侧图标可调整顺序")
    Card {
        for (block in order) key(block) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = ROW).zIndex(if (held == block) 1f else 0f).offset { IntOffset(0, if (held == block) pulled.roundToInt() else 0) }.cell().padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { Toggle(block.label, null, block !in choices.hidden) { on -> pocket.choices.change { copy(hidden = if (on) hidden - block else hidden + block) } } }
                Box(
                    Modifier.size(48.dp).semantics {
                        contentDescription = "${block.label}的位置"
                        customActions = listOf(CustomAccessibilityAction("上移") { move(block, -1); keep(); true }, CustomAccessibilityAction("下移") { move(block, 1); keep(); true })
                    }.pointerInput(block) {
                        detectVerticalDragGestures(onDragStart = { held = block; pulled = 0f }, onDragEnd = { held = null; keep() }, onDragCancel = { held = null; keep() }) { change, by ->
                            change.consume()
                            pulled += by
                            val steps = (pulled / height).roundToInt()
                            if (steps != 0) { move(block, steps); pulled -= steps * height }
                        }
                    },
                    Alignment.Center,
                ) { Mark(Icons.Drag, 20.dp, colors.soft) }
            }
        }
    }
}

private val ROW = 60.dp

@Composable
private fun Looks() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    Card(title = "显示模式") {
        for (theme in Theme.entries) PickRow(theme.label, choices.theme == theme, { pocket.choices.change { copy(theme = theme) } })
        if (Build.VERSION.SDK_INT >= 31) Toggle("跟随壁纸配色", "截止时间和倒计时仍为陶土色", choices.wallpaper) { pocket.choices.change { copy(wallpaper = it) } }
    }
    Card(title = "帖子") {
        TextSize(choices.textScale) { pocket.choices.change { copy(textScale = it) } }
        Toggle("按楼层显示", "逐层排列并显示楼层号，适合逐条阅读", choices.byFloor) { pocket.choices.change { copy(byFloor = it) } }
    }
}

/** From 85% to 150% by steps of 5%, with a line of text at that size. */
@Composable
private fun TextSize(scale: Float, onPick: (Float) -> Unit) {
    val state = rememberSliderState(scale, steps = 12, trackRange = 0.85f..1.5f)
    val picked = (state.value * 20).roundToInt() / 20f
    Cell(space = 4.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Words("字号", style = Type.item)
            Words("${(picked * 100).roundToInt()}%", style = Type.small.copy(fontFeatureSettings = "tnum"), color = colors.soft)
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).background(colors.bubble, RoundedCornerShape(14.dp)).heightIn(min = 76.dp).padding(horizontal = 14.dp, vertical = 10.dp), Alignment.CenterStart) {
            Words("报名前请核对材料是否齐全，并留意截止时间", style = Type.body.copy(fontSize = Type.body.fontSize * picked))
        }
        Slider(state, { state.value = it; onPick((it * 20).roundToInt() / 20f) }, colors = SliderDefaults.colors(colors.teal, colors.teal, Color.Transparent, colors.line, Color.Transparent))
    }
}

@Composable
private fun Privacy() {
    val pocket = LocalContext.current.pocket
    val settings by rememberKept(Keys.settings)
    val refresh = rememberRefresh(Unit) { pocket.refreshSettings() }
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val mine = settings?.value
    if (mine == null) Unfetched(refresh) else Card {
        Toggle("我的内容仅成员可见", "访客将看不到你的帖子标题，以及你在公告中的回复", mine.hide_from_guests) { on -> pocket.scope.launch { pocket.setForum(json("hide_from_guests" to on)) { copy(hide_from_guests = on) } } }
        Toggle("公开我的点赞和关注列表", "其他成员可以查看你赞过的内容、关注和认可的人", mine.relations_public) { on -> pocket.scope.launch { pocket.setForum(json("relations_public" to on)) { copy(relations_public = on) } } }
        Toggle("允许把我在群里的提问和回答整理到论坛", "由鼬鼬bot 整理成帖子和回复，署你的名字，你可以随时编辑或删除", mine.allow_proxy) { on -> pocket.scope.launch { pocket.setForum(json("allow_proxy" to on)) { copy(allow_proxy = on) } } }
    }
    Card { Toggle("发送使用数据", "便于发现问题和改进鼠兜，仅管理员可见，保留 90 天", choices.tellsUsage, onChange = pocket::tellUsage) }
    Remark("使用数据包括：手机型号和应用版本，各页面和功能的使用次数，已开启的设置，加载用时，联网失败的原因，提醒是否准时，意外退出的代码位置")
    Remark("不包括：浏览的帖子和学校，计划，搜索的内容，位置和联系人。关闭后，已发送的数据将被删除")
    Remark("鼠洞的访问记录与使用网页时相同，保存访问日期、应用版本和手机型号，不受此项影响")
    Remark("鼠兜仅与鼠群的网站、GitHub 和 AtomGit 通信，不含第三方的统计、广告和推送服务。计划和备注仅自己可见")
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
