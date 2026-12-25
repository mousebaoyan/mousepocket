package cn.mousebaoyan.mousepocket.remind

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.Ahead
import cn.mousebaoyan.mousepocket.core.ECHOES
import cn.mousebaoyan.mousepocket.core.Rings
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.me.Remark
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.TickRow
import cn.mousebaoyan.mousepocket.ui.Tone
import kotlinx.coroutines.launch

/** What [picked] of these come to, in words. */
fun List<Ahead>.inWords(picked: Set<Ahead>, deadline: Boolean): String = filter { it in picked }.joinToString("、") { it.label(deadline) }.ifEmpty { "不提醒" }

private val AGAIN = listOf(0 to "关闭", 10 to "每 10 分钟", 30 to "每 30 分钟", 60 to "每 1 小时")

/** 截止和活动提醒: when the phone rings for what is in the plan, and how hard it is to miss (docs/reminders.md §3). */
@Composable
fun RingsBody() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Boolean?>(null) }
    var repeating by remember { mutableStateOf(false) }
    fun set(change: Choices.() -> Choices) {
        pocket.choices.change(change)
        pocket.scope.launch { pocket.alarms.set() }
    }
    val (deadline, event) = choices.rings
    Card(title = "默认提醒时间") {
        Go("报名截止", { picking = true }, Icons.Clock, Tone.SUN, about = Rings.DEADLINE.inWords(deadline, true))
        Go("后续活动", { picking = false }, Icons.Flag, Tone.SKY, about = Rings.EVENT.inWords(event, false))
    }
    Remark("可在项目页的「提醒时间」中单独调整。23 点至 8 点之间的提醒提前到 20:00")
    Card(title = "未处理的截止提醒") {
        Go("再次提醒", { repeating = true }, note = AGAIN.first { it.first == choices.again }.second, about = "最多 $ECHOES 次，查看项目、标为已报名或稍后提醒后停止")
        Toggle("持续响铃", "收到提醒后持续响铃和震动，直到查看或处理", choices.insists) { set { copy(insists = it) } }
        Toggle("清除通知时保留", "一键清除通知时，截止提醒仍保留在通知栏", choices.stays) { set { copy(stays = it) } }
    }
    Card(title = "准时") {
        Toggle("使用闹钟发送", "部分手机会推迟提醒，开启后更加准时。状态栏会显示闹钟图标", choices.asAlarmClock) { set { copy(asAlarmClock = it) } }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (pocket.calendar.allowed) set { copy(byCalendar = true) } }
        Toggle("由系统日历补发", "鼠兜被手机清理、未能按时提醒时，由系统日历在 1 分钟后提醒", choices.byCalendar && pocket.calendar.allowed) { on ->
            if (on && !pocket.calendar.allowed) ask.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) else set { copy(byCalendar = on) }
        }
    }
    picking?.let { closing ->
        val (all, some) = if (closing) Rings.DEADLINE to deadline else Rings.EVENT to event
        Sheet({ picking = null }, if (closing) "报名截止提醒" else "后续活动提醒", full = true) {
            Column(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(2.dp)) {
                for (one in all) TickRow(one.label(closing), one in some, {
                    val now = if (one in some) some - one else some + one
                    set { copy(rings = if (closing) rings.copy(deadline = now) else rings.copy(event = now)) }
                })
            }
        }
    }
    if (repeating) Sheet({ repeating = false }, "再次提醒") {
        for ((minutes, label) in AGAIN) SheetPick(label, minutes == choices.again, { repeating = false; set { copy(again = minutes) } })
    }
}
