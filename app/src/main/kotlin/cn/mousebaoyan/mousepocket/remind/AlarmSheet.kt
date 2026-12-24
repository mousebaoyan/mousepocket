package cn.mousebaoyan.mousepocket.remind

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.EVENING
import cn.mousebaoyan.mousepocket.core.ExtraAlarm
import cn.mousebaoyan.mousepocket.core.MORNING
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.alarmsFor
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.clock
import cn.mousebaoyan.mousepocket.core.extrasFor
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.unix
import cn.mousebaoyan.mousepocket.core.weekday
import cn.mousebaoyan.mousepocket.data.AlarmChoices
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

/** When the phone rings about one program: each can be turned off, and others added. */
@Composable
fun AlarmSheet(planned: Planned, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val kept by rememberKept(Keys.alarms)
    val choices = kept?.value ?: AlarmChoices()
    val alarms = remember(planned) { alarmsFor(planned, now()) }
    val added = choices.extra.filter { it.programId == planned.program.id && it.at > now() }.sortedBy { it.at }
    var adding by remember { mutableStateOf(false) }
    Sheet(onClose, "提醒时间", full = true) {
        Column(Modifier.padding(horizontal = 22.dp)) {
            Held((alarms.map { it.moment } + added.map { planned.moment(it.about) }).ifEmpty { listOf(null) }.mapTo(LinkedHashSet(), planned::kindOf))
            if (alarms.isEmpty() && added.isEmpty()) Words(if (planned.deadline == null) "通知未注明时间，注明后会提醒你。也可以自行添加提醒时间" else "暂无需要提醒的时间", style = Type.small, color = colors.soft)
            for (alarm in alarms) {
                val on = alarm.key !in choices.off
                Toggle(whenText(alarm.at), alarm.moment?.text(now().beijingDay().year), on) { pocket.scope.launch { pocket.alarms.turn(alarm.key, it) } }
            }
            for (one in added) Added(one, planned)
            TextAction("添加提醒时间", { adding = true })
        }
    }
    if (adding) WhenPicker({ adding = false }) { at ->
        adding = false
        pocket.scope.launch { pocket.alarms.add(ExtraAlarm(planned.program.id, at, planned.next(at)?.key)) }
    }
}

/** A time someone added, which only they can take away. */
@Composable
private fun Added(added: ExtraAlarm, planned: Planned) {
    val pocket = LocalContext.current.pocket
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(whenText(added.at))
            Words(planned.moment(added.about)?.let { "自定义，${it.label}" } ?: "自定义", style = Type.small, color = colors.soft)
        }
        Tap(Icons.Trash, "删除", { pocket.scope.launch { pocket.alarms.take(added) } }, color = colors.soft, size = 19.dp)
    }
}

/** When to be told of these, which are one thing's beginning and end: a few usual times to turn on, or another. */
@Composable
fun MomentSheet(planned: Planned, moments: List<Moment>, onClose: () -> Unit) {
    Sheet(onClose, "提醒时间", full = true) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Held(moments.mapTo(LinkedHashSet(), planned::kindOf))
            for (moment in moments) Times(planned, moment)
        }
    }
}

@Composable
private fun Times(planned: Planned, moment: Moment) {
    val pocket = LocalContext.current.pocket
    val id = planned.program.id
    val now = now()
    val kept by rememberKept(Keys.alarms)
    val choices = kept?.value ?: AlarmChoices()
    val own = remember(planned) { alarmsFor(planned, now).filter { it.moment?.key == moment.key } }
    val usual = listOf(3L to MORNING, 1L to EVENING, 0L to MORNING).map { (days, time) -> moment.day.minusDays(days).atTime(time).unix() }
    val added = choices.extra.filter { it.programId == id && it.about == moment.key && it.at > now }
    var adding by remember { mutableStateOf(false) }
    Heading(moment.text(now.beijingDay().year))
    for (at in (usual + own.map { it.at }).distinct().sorted()) if (at > now && at < moment.over) {
        val built = own.find { it.at == at }
        val mine = added.find { it.at == at }
        Toggle(whenText(at), before(at, moment), mine != null || built != null && built.key !in choices.off) { on ->
            pocket.scope.launch {
                if (built != null) pocket.alarms.turn(built.key, on)
                else if (mine != null) pocket.alarms.take(mine)
                else pocket.alarms.add(ExtraAlarm(id, at, moment.key))
            }
        }
    }
    for (one in added) if (one.at !in usual) Added(one, planned)
    TextAction("其他时间", { adding = true })
    if (adding) WhenPicker({ adding = false }, minOf(now + 86_400, moment.at), before = moment) { at ->
        adding = false
        pocket.scope.launch { pocket.alarms.add(ExtraAlarm(id, at, moment.key)) }
    }
}

private fun before(at: Long, moment: Moment): String = when (val days = ChronoUnit.DAYS.between(at.beijingDay(), moment.day)) {
    0L -> if (moment.ends && moment.at - at <= 3 * 3600) "截止前 3 小时" else "当天"
    else -> "提前 $days 天"
}

/** What of this program will be told of as things stand, by the keys of its moments. */
fun Planned.rung(choices: AlarmChoices, notices: Notices): Set<String> = now().let { now ->
    (alarmsFor(this, now).filter { it.key !in choices.off } + extrasFor(this, choices.extra, now)).filter { notices.shows(kindOf(it.moment)) }.mapNotNullTo(HashSet()) { it.moment?.key }
}

private fun whenText(at: Long): String = at.beijingDay().let { "${it.text(now().beijingDay().year)} ${it.weekday} ${clock(at)}" }

/** A switch with what it is for, all of which turns it; or with [onMore], the words lead further. */
@Composable
fun Toggle(title: String, note: String?, on: Boolean, enabled: Boolean = true, onMore: (() -> Unit)? = null, onChange: (Boolean) -> Unit) {
    val whole = if (onMore == null) Modifier.toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange) else Modifier
    Row(Modifier.fillMaxWidth().then(whole).padding(vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).then(if (onMore != null) Modifier.clickable(role = Role.Button, onClick = onMore) else Modifier)) {
            Words(title, color = if (enabled) colors.ink else colors.soft)
            note?.takeIf { it.isNotEmpty() }?.let { Words(it, style = Type.small, color = colors.soft) }
        }
        Switch(
            on, if (onMore == null) null else onChange, if (onMore == null) Modifier.heightIn(min = 48.dp) else Modifier.semantics { contentDescription = title }, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.teal, checkedThumbColor = colors.paper, uncheckedTrackColor = colors.bubble, uncheckedThumbColor = colors.soft, uncheckedBorderColor = colors.line),
        )
    }
}

/** A day, then a time of it, in Beijing's; to tell of something, one [before] it is over. */
@Composable
fun WhenPicker(onClose: () -> Unit, start: Long = now() + 86_400, hour: Int = 9, before: Moment? = null, onPick: (Long) -> Unit) {
    var day by remember { mutableStateOf<LocalDate?>(null) }
    // The picker counts days in UTC.
    val dates = rememberDatePickerState(start.beijingDay().toEpochDay() * 86_400_000, selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = LocalDate.ofEpochDay(utcTimeMillis / 86_400_000).let { it >= now().beijingDay() && (before == null || it <= before.day) }
    })
    val picked = day
    if (picked == null) DatePickerDialog(
        onClose, { TextButton({ day = dates.selectedDateMillis?.let { LocalDate.ofEpochDay(it / 86_400_000) } }) { Words("下一步", style = Type.button, color = colors.teal) } },
        dismissButton = { TextButton(onClose) { Words("取消", style = Type.button, color = colors.soft) } },
    ) { DatePicker(dates) }
    else {
        val time = rememberTimePickerState(hour, 0, is24Hour = true)
        val at = picked.atTime(time.hour, time.minute).unix()
        val wrong = if (at <= now()) "该时间已过" else if (before != null && at >= before.over) "请选择 ${before.text(now().beijingDay().year)} 之前的时间" else null
        AlertDialog(
            onClose, { TextButton({ onPick(at) }, enabled = wrong == null) { Words("确定", style = Type.button, color = if (wrong == null) colors.teal else colors.soft) } },
            dismissButton = { TextButton({ day = null }) { Words("更改日期", style = Type.button, color = colors.soft) } },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(time)
                    Words(wrong.orEmpty(), style = Type.small, color = colors.clay)
                }
            },
            containerColor = colors.paper,
        )
    }
}
