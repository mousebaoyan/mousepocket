package cn.mousebaoyan.mousepocket.me

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import cn.mousebaoyan.mousepocket.core.SessionInfo
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.data.Hearing
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Theme
import cn.mousebaoyan.mousepocket.data.TodayBlock
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.CalendarChoice
import cn.mousebaoyan.mousepocket.remind.HeldLine
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.remind.openNotificationSettings
import cn.mousebaoyan.mousepocket.schools.DIRECTIONS
import cn.mousebaoyan.mousepocket.ui.Ask
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.copy
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberLook
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.update.AboutBody
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private val PAGES = mapOf("remind" to "提醒", "today" to "「今天」页面", "look" to "外观", "privacy" to "隐私", "devices" to "登录设备", "who" to "届别和方向", "about" to "关于和更新")

@Composable
fun SettingsPage(page: String?) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(PAGES[page] ?: "设置")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            when (page) {
                "remind" -> Reminders()
                "today" -> TodayChoices()
                "look" -> Looks()
                "privacy" -> Privacy()
                "devices" -> Devices()
                "who" -> Who()
                "about" -> AboutBody()
                else -> {
                    for ((key, label) in PAGES) if (me != null || key !in setOf("privacy", "devices")) Row(
                        Modifier.fillMaxWidth().clickable { navigator.open(Screen.Settings(key)) }.padding(horizontal = EDGE, vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically,
                    ) {
                        Words(label, Modifier.weight(1f))
                        val now = when (key) {
                            "remind" -> choices.hearing.label
                            "look" -> choices.theme.label
                            "who" -> choices.cohort?.let { "$it 届" } ?: if (choices.landed) "已录取" else null
                            "about" -> BuildConfig.VERSION_NAME
                            else -> null
                        }
                        now?.let { Words(it, Modifier.padding(end = 8.dp), Type.small, colors.soft) }
                        Mark(Icons.Next, 16.dp, colors.soft)
                    }
                    if (me != null) TextAction("退出登录", { leaving = true }, Modifier.fillMaxWidth().padding(horizontal = EDGE), colors.clay)
                }
            }
        }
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

@Composable
private fun Part(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(horizontal = EDGE), content = content)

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
    Part {
        val allowed = remember(look, choices.notify) { pocket.notices.allowed }
        if (allowed) TextAction("检查手机设置，确保提醒准时", { pocket.guide.value = true }) else HeldLine("通知未开启，无法收到提醒") { pocket.guide.value = true }
        Heading("新消息的接收方式")
        for (hearing in Hearing.entries) Row(
            Modifier.fillMaxWidth().clickable { pocket.choices.change { copy(hearing = hearing) }; pocket.scope.launch { pocket.listener.start() } }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Words(hearing.label)
                Words(hearing.about, style = Type.small, color = colors.soft)
            }
            if (choices.hearing == hearing) Mark(Icons.Check, 20.dp, colors.teal, "已选")
        }
        Words("截止提醒由本机闹钟发出，不受此项影响", style = Type.small, color = colors.soft)
        val mine = settings?.value
        val clock = emails?.value
        val mailed = mine != null || clock != null
        Row(Modifier.padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Words("提醒类型", Modifier.weight(1f).semantics { heading() }, Type.section, colors.soft)
            Words("手机", Modifier.width(48.dp), Type.tiny, colors.soft, align = TextAlign.Center)
            if (mailed) Words("邮件", Modifier.width(48.dp), Type.tiny, colors.soft, align = TextAlign.Center)
        }
        for ((kind, mails) in MAILS) {
            val shown = remember(look, choices) { pocket.notices.shows(kind) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "设置铃声和震动") { if (allowed) context.openNotificationSettings(kind) else pocket.guide.value = true }.heightIn(min = 48.dp).padding(vertical = 5.dp), Arrangement.Center) {
                    Words(kind.label)
                    if (kind.about.isNotEmpty()) Words(kind.about, style = Type.tiny, color = colors.soft)
                }
                Tick("${kind.label}，手机提醒", shown) { on ->
                    if (on) return@Tick pocket.letThrough(kind)
                    pocket.choices.change { copy(muted = muted + kind) }
                    pocket.hear()
                }
                if (mailed) MailTick(kind, mails ?: Mails(), mine, clock)
            }
        }
        if (mine != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                Words("每周来信")
                Words("每周一汇总你上周的分享被阅读和获赞的次数", style = Type.tiny, color = colors.soft)
            }
            Tick("每周来信", mine.weekly_email) { on -> pocket.scope.launch { pocket.setForum(json("weekly_email" to on)) { copy(weekly_email = on) } } }
        }
        Words("点击名称可设置铃声和震动。邮件发送至你的 QQ 邮箱", Modifier.padding(vertical = 6.dp), Type.small, colors.soft)
        if (mailed) Toggle("手机已提醒的不再发送邮件", "关闭后，手机和邮件均会提醒", !choices.mailToo) { on ->
            pocket.choices.change { copy(mailToo = !on) }
            pocket.scope.launch { pocket.listener.start() }
        }
        Heading("提醒方式")
        Toggle("锁屏时显示内容", "关闭后仅显示「有人回复了你」", choices.showOnLock) { pocket.choices.change { copy(showOnLock = it) } }
        Toggle("使用闹钟发送截止提醒", "部分手机会推迟提醒，开启后更加准时。状态栏会显示闹钟图标", choices.asAlarmClock) { pocket.choices.change { copy(asAlarmClock = it) }; pocket.scope.launch { pocket.alarms.set() } }
        val quiet = choices.quietFrom != choices.quietTo
        Toggle("夜间静音", "夜间仅显示提醒，不发出声音，12 小时内截止的除外", quiet) { pocket.choices.change { if (it) copy(quietFrom = 23, quietTo = 8) else copy(quietFrom = 0, quietTo = 0) } }
        if (quiet) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Hour(choices.quietFrom, "静音开始时间", listOf(20, 21, 22, 23, 0, 1, 2)) { pocket.choices.change { copy(quietFrom = it) } }
            Words("至", color = colors.soft)
            Hour(choices.quietTo, "静音结束时间", listOf(5, 6, 7, 8, 9, 10, 11)) { pocket.choices.change { copy(quietTo = it) } }
        }
        CalendarChoice()
    }
}

@Composable
private fun Tick(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Checkbox(
    on, onChange, Modifier.size(48.dp).semantics { contentDescription = label }, colors = CheckboxDefaults.colors(checkedColor = colors.teal, checkmarkColor = colors.onTeal),
)

@Composable
private fun MailTick(kind: Kind, mails: Mails, mine: MySettings?, clock: EmailSettings?) {
    val pocket = LocalContext.current.pocket
    val theirs = clock?.kinds.orEmpty().filter { it.kind in mails.clock }
    // Those the forum never mails have nothing to turn on.
    val prefs = mails.forum.filter { mine?.notify_prefs?.get(it)?.email != null }
    if (theirs.isEmpty() && prefs.isEmpty()) return Spacer(Modifier.width(48.dp))
    Tick("${kind.label}，邮件提醒", theirs.any { it.enabled } || mine?.notify_email == true && prefs.any { mine.notify_prefs.getValue(it).email == true }) { on ->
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

private suspend fun Pocket.setForum(body: JsonObject, change: MySettings.() -> MySettings) = sync.act { setForum(body, change) }

private fun Store.Turn.setForum(body: JsonObject, change: MySettings.() -> MySettings) {
    update(Keys.settings) { it.change() }
    send(Write(method = "PATCH", path = "/me", slot = "settings ${body.keys} ${(body["notify_prefs"] as? JsonObject)?.keys}", body = body), Keys.settings)
}

private suspend fun Pocket.refreshSettings() = sync.fetch(false, Keys.settings, ask = { forum.get<MySettings>("/me/settings") }) { put(Keys.settings, it) }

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
    Part {
        Words("无内容的部分不会显示。拖动右侧图标可调整顺序", Modifier.padding(bottom = 6.dp), Type.small, colors.soft)
        for (block in order) key(block) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = ROW).zIndex(if (held == block) 1f else 0f).offset { IntOffset(0, if (held == block) pulled.roundToInt() else 0) }.background(colors.paper),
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

private val ROW = 58.dp

@Composable
private fun Looks() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    Part {
        Heading("显示模式")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (theme in Theme.entries) Chip(theme.label, choices.theme == theme, { pocket.choices.change { copy(theme = theme) } }) }
        if (Build.VERSION.SDK_INT >= 31) Toggle("跟随壁纸配色", "截止时间和倒计时仍为陶土色", choices.wallpaper) { pocket.choices.change { copy(wallpaper = it) } }
        Heading("帖子字号")
        Words("报名前请核对材料是否齐全，并留意截止时间", style = Type.body.copy(fontSize = Type.body.fontSize * choices.textScale))
        Slider(
            rememberSliderState(choices.textScale, steps = 12, trackRange = 0.85f..1.5f),
            { pocket.choices.change { copy(textScale = (it * 20).roundToInt() / 20f) } },
            colors = SliderDefaults.colors(colors.teal, colors.teal, Color.Transparent, colors.line, Color.Transparent),
        )
        Toggle("按楼层显示帖子", "与网页版相同，逐层排列并显示楼层号", choices.byFloor) { pocket.choices.change { copy(byFloor = it) } }
    }
}

@Composable
private fun Privacy() {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val settings by rememberKept(Keys.settings)
    rememberRefresh(Unit) { pocket.refreshSettings() }
    val mine = settings?.value ?: return
    Part {
        Toggle("我的内容仅成员可见", "访客无法查看你发布的内容", mine.hide_from_guests) { on -> pocket.scope.launch { pocket.setForum(json("hide_from_guests" to on)) { copy(hide_from_guests = on) } } }
        Toggle("公开我的点赞和关注列表", "其他成员可以查看你赞过的内容、关注和认可的人", mine.relations_public) { on -> pocket.scope.launch { pocket.setForum(json("relations_public" to on)) { copy(relations_public = on) } } }
        Toggle("允许把我在群里的提问和回答整理到论坛", "由鼬鼬bot 整理成帖子和回复，署你的名字，你可以随时编辑或删除", mine.allow_proxy) { on -> pocket.scope.launch { pocket.setForum(json("allow_proxy" to on)) { copy(allow_proxy = on) } } }
        TextAction("名字、头像等更多设置（网页版）", { navigator.open(Screen.Web("${BuildConfig.FORUM}/settings")) })
        Words("鼠兜仅与鼠群的网站、GitHub 和 AtomGit 通信，不含统计、广告和推送 SDK。计划和备注仅自己可见", Modifier.padding(top = 8.dp), Type.small, colors.soft)
    }
}

@Composable
private fun Devices() {
    val pocket = LocalContext.current.pocket
    val now = rememberNow()
    var sessions by remember { mutableStateOf<List<SessionInfo>>(emptyList()) }
    val refresh = rememberRefresh(Unit) { sessions = pocket.forum.get<Items<SessionInfo>>("/me/sessions").items }
    Part {
        refresh.error?.let { Words(it, color = colors.clay) }
        for (session in sessions) Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(session.device + if (session.current) "（当前设备）" else "")
                Words("最近使用 ${ago(session.last_seen_at, now)}" + (session.ip?.let { "，$it" } ?: ""), style = Type.small, color = colors.soft)
            }
            if (!session.current) TextAction("下线", { pocket.act { pocket.forum.write("DELETE", "/me/sessions/${session.id}"); refresh.go() } }, color = colors.clay)
        }
    }
}

@Composable
private fun Who() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    Part {
        WhoChoice(choices) { change -> pocket.choices.change(change) }
        Heading("方向")
        Words("院校页面默认只显示所选方向", style = Type.small, color = colors.soft)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (direction in DIRECTIONS) Chip(direction, direction in choices.directions, { pocket.choices.change { copy(directions = if (direction in directions) directions - direction else directions + direction) } })
        }
    }
}

/** Which year someone is in; those who have landed are here for others. */
@Composable
fun WhoChoice(choices: Choices, onChange: (Choices.() -> Choices) -> Unit) {
    val current = currentCohort(now())
    val options = listOf<Triple<String, String?, Choices.() -> Choices>>(
        Triple("$current 届", "${current - 1} 年保研") { copy(cohort = current, landed = false) },
        Triple("${current + 1} 届", "$current 年保研") { copy(cohort = current + 1, landed = false) },
        Triple("更低年级或仅浏览", null) { copy(cohort = null, landed = false) },
        Triple("已录取", "减少报名信息，优先显示暂无回复的帖子") { copy(cohort = null, landed = true) },
    )
    val picked = when {
        choices.landed -> 3
        choices.cohort == current -> 0
        choices.cohort == current + 1 -> 1
        else -> 2
    }
    options.forEachIndexed { i, (label, note, change) ->
        Row(Modifier.fillMaxWidth().clickable { onChange(change) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(label)
                note?.let { Words(it, style = Type.small, color = colors.soft) }
            }
            if (choices.welcomed && i == picked) Mark(Icons.Check, 20.dp, colors.teal, "已选")
        }
    }
}
