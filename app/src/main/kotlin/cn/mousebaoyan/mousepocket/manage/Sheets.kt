package cn.mousebaoyan.mousepocket.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.ClockCan
import cn.mousebaoyan.mousepocket.core.LevelProgress
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.isAdmin
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.Typing
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberRefresh

private val ROLES = listOf(null to "跟随群内身份", "user" to "成员", "moderator" to "版主", "admin" to "管理员")
/** For how many days; null is for good. */
private val SPANS = listOf(1, 3, 7, 30, null)

/** What moderators and admins can do about someone. Whom they may not touch the forum says as they try. */
@Composable
fun PersonSheet(user: User, showcase: String?, me: Me, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    var page by remember { mutableStateOf<String?>(null) }
    fun done(said: String, work: suspend () -> Unit) {
        onClose()
        pocket.act { work(); pocket.say(said) }
    }
    when (val at = page) {
        null -> Sheet(onClose, "管理成员") {
            val held = user.restriction
            if (held == null) SheetItem("禁言", { page = "mute" }, Icons.Bubble, note = "可以浏览，不能发帖、回复和点赞")
            if (held == null && me.isAdmin) SheetItem("封禁", { page = "ban" }, Icons.Lock, note = "不能登录")
            if (held != null && (held.type != "ban" || me.isAdmin)) SheetItem(if (held.type == "ban") "解除封禁" else "解除禁言", { done("已解除") { pocket.people.lift(user.id) } }, Icons.Check, note = held.until?.let { "${timeLeft(it, now())}后到期" } ?: "永久")
            if (me.isAdmin) {
                SheetItem("身份", { page = "role" }, Icons.Shield, note = ROLES.toMap()[user.role])
                SheetItem("等级", { page = "level" }, Icons.Rise, note = "L${user.level}")
            }
            for ((item, shown) in listOf("background" to user.background, "status" to user.user_status, "showcase" to showcase)) if (shown != null) SheetItem("清除${LOOKS[item]}", { page = item }, Icons.Trash)
        }
        "mute", "ban" -> RestrictSheet(user, at == "ban", onClose) { until, reason -> done(if (at == "ban") "已封禁" else "已禁言") { pocket.people.restrict(user.id, at, until, reason) } }
        "role" -> Sheet(onClose, "身份") { for ((role, label) in ROLES) SheetPick(label, role == user.role, { done("身份已修改") { pocket.people.setRole(user.id, role) } }, "由 QQ 群同步，不再手动指定".takeIf { role == null }) }
        "level" -> LevelSheet(user, onClose) { level, locked -> done("等级已修改") { pocket.people.setLevel(user.id, level, locked) } }
        else -> Typing("清除${LOOKS.getValue(at)}", "理由，将记入操作日志", "", 200, onClose) { reason -> done("已清除") { pocket.people.clear(user.id, at, reason) } }
    }
}

/** What someone shows of themselves that may not be fit to be seen. */
private val LOOKS = mapOf("background" to "背景", "status" to "状态", "showcase" to "展柜")

@Composable
private fun RestrictSheet(user: User, ban: Boolean, onClose: () -> Unit, onDone: (until: Long?, reason: String) -> Unit) {
    var days by remember { mutableStateOf(SPANS[0]) }
    val reason = rememberTextFieldState()
    val what = if (ban) "封禁" else "禁言"
    Sheet(onClose, "$what ${user.display_name}", foot = {
        Pill(what + (days?.let { " $it 天" } ?: "，永久"), { onDone(days?.let { now() + it * 86_400L }, reason.text.trim().toString()) }, Modifier.fillMaxWidth(), Look.CLAY, enabled = reason.text.isNotBlank(), wide = true)
    }) {
        Column(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (span in SPANS) Chip(span?.let { "$it 天" } ?: "永久", span == days, { days = span }) }
            Field(reason, "理由，将记入操作日志", Modifier.fillMaxWidth(), lines = 3, shape = RoundedCornerShape(16.dp), only = InputTransformation.maxLengthTrim(200))
        }
    }
}

@Composable
private fun LevelSheet(user: User, onClose: () -> Unit, onDone: (Int, Boolean) -> Unit) {
    val pocket = LocalContext.current.pocket
    var level by remember { mutableStateOf(user.level) }
    var locked by remember { mutableStateOf<Boolean?>(null) }
    val refresh = rememberRefresh(user.id) { locked = pocket.forum.get<LevelProgress>("/users/${user.id}/level").locked }
    Sheet(onClose, "等级", foot = { Pill("保存", { onDone(level, locked == true) }, Modifier.fillMaxWidth(), enabled = locked != null, wide = true) }) {
        for (one in 0..5) SheetPick("L$one", one == level, { level = one })
        refresh.error?.let { Words(it, Modifier.padding(horizontal = 22.dp), color = colors.red) }
        Toggle("锁定等级", "不再自动升降", locked == true, enabled = locked != null, padding = 22.dp) { locked = it }
    }
}

/** What those 鼠钟 lets change its programs can do with one; what takes filling in is on its own page. */
@Composable
fun ProgramSheet(id: Int, can: ClockCan, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    var removing by remember { mutableStateOf(false) }
    if (removing) Typing("删除项目", "理由，将记入操作日志", "", 500, onClose) { reason ->
        onClose()
        pocket.act {
            pocket.moderation.removeProgram(id, reason)
            navigator.close(Screen.Program(id))
            pocket.say("项目已删除")
            if (pocket.plans.of(id) != null) pocket.plans.refresh()
        }
    } else Sheet(onClose, "管理项目") {
        SheetItem("标记已核对", { onClose(); pocket.act { pocket.moderation.verify(id); pocket.say("已标记为已核对") } }, Icons.Check, note = "已对照通知核对全部内容")
        SheetItem(if (can.admin) "修改或合并" else "修改", { onClose(); navigator.open(Screen.Web("${BuildConfig.CLOCK}/programs/$id")) }, Icons.Edit, note = "在鼠钟的网页中进行")
        if (can.admin) SheetItem("删除", { removing = true }, Icons.Trash, danger = true)
    }
}
