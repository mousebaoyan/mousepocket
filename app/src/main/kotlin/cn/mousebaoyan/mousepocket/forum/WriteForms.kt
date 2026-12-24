package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.DraftLottery
import cn.mousebaoyan.mousepocket.core.DraftPoll
import cn.mousebaoyan.mousepocket.core.DraftPositioning
import cn.mousebaoyan.mousepocket.core.DraftPrize
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.names
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.remind.WhenPicker
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import kotlinx.coroutines.flow.drop

/** What a 保研定位 asks of its author, in the forum's order; the schools go before the last. */
class Asked(val key: String, val label: String, val hint: String)

val BACKGROUND = listOf(
    Asked("level", "本科层次与专业", "例如：山东 双非 计算机科学与技术"),
    Asked("rank", "专业排名", "例如：3/120（2.5%），注明综合或绩点"),
    Asked("english", "英语", "例如：六级 520"),
    Asked("awards", "竞赛奖项", "如无请填「无」"),
    Asked("research", "科研与论文", "如无请填「无」"),
    Asked("notes", "补充信息", "如无请填「无」"),
)

/** One of a form's lines, which tells the form as it is typed. */
@Composable
private fun Entry(value: String, hint: String, most: Int, modifier: Modifier = Modifier, unit: String? = null, onChange: (String) -> Unit) {
    val state = rememberTextFieldState(value)
    val tell by rememberUpdatedState(onChange)
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.drop(1).collect { tell(it) } }
    Field(state, hint, modifier, keys = KeyboardOptions(keyboardType = if (unit != null) KeyboardType.Number else KeyboardType.Text, imeAction = ImeAction.Next), only = InputTransformation.maxLengthTrim(most)) {
        unit?.let { Words(it, Modifier.padding(end = 8.dp), color = colors.soft) }
    }
}

@Composable
private fun Until(label: String, days: Int?, at: Long?, never: Boolean, onChange: (Int?, Long?) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Heading(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (never) Chip("不限时间", days == null && at == null, { onChange(null, null) })
        for (n in listOf(1, 3, 7)) Chip("$n 天后", days == n, { onChange(n, null) })
        Chip(at?.let { moment(it, now()) } ?: "自定义时间", at != null, { picking = true })
    }
    if (picking) WhenPicker({ picking = false }, hour = 20) { picking = false; onChange(null, it) }
}

@Composable
fun PollForm(poll: DraftPoll, onChange: (DraftPoll) -> Unit) {
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        poll.options.forEachIndexed { i, option ->
            key(i, poll.options.size) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Entry(option, "选项 ${i + 1}", 50, Modifier.weight(1f)) { onChange(poll.copy(options = poll.options.toMutableList().also { list -> list[i] = it })) }
                    if (poll.options.size > 2) Tap(Icons.Close, "删除选项", { onChange(poll.copy(options = poll.options.filterIndexed { n, _ -> n != i })) }, size = 16.dp, color = colors.soft)
                }
            }
        }
        if (poll.options.size < 20) TextAction("添加选项", { onChange(poll.copy(options = poll.options + "")) })
        Toggle("允许多选", null, poll.multiple, padding = 0.dp) { onChange(poll.copy(multiple = it)) }
        val written = poll.options.count { it.isNotBlank() }
        if (poll.multiple && written > 2) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("不限项数", poll.max_choices == null, { onChange(poll.copy(max_choices = null)) })
            for (n in 2 until written) Chip("最多选 $n 项", poll.max_choices == n, { onChange(poll.copy(max_choices = n)) })
        }
        Toggle("匿名投票", "仅显示票数，不公开投票人", poll.anonymous, padding = 0.dp) { onChange(poll.copy(anonymous = it)) }
        Toggle("投票前可以查看结果", null, poll.results == "always", padding = 0.dp) { onChange(poll.copy(results = if (it) "always" else "voted")) }
        Until("截止时间", poll.days, poll.closes_at, never = true) { days, at -> onChange(poll.copy(days = days, closes_at = at)) }
    }
}

@Composable
fun LotteryForm(lottery: DraftLottery, onChange: (DraftLottery) -> Unit) {
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        lottery.prizes.forEachIndexed { i, prize ->
            fun set(new: DraftPrize) = onChange(lottery.copy(prizes = lottery.prizes.toMutableList().also { it[i] = new }))
            key(i, lottery.prizes.size) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Entry(prize.name, "奖品 ${i + 1}", 50, Modifier.weight(1f)) { set(lottery.prizes[i].copy(name = it)) }
                    Entry("${prize.winners}", "", 3, Modifier.width(88.dp), unit = "人") { set(lottery.prizes[i].copy(winners = it.toIntOrNull()?.coerceIn(1, 100) ?: 1)) }
                    if (lottery.prizes.size > 1) Tap(Icons.Close, "删除奖品", { onChange(lottery.copy(prizes = lottery.prizes.filterIndexed { n, _ -> n != i })) }, size = 16.dp, color = colors.soft)
                }
            }
        }
        if (lottery.prizes.size < 10) TextAction("添加奖品", { onChange(lottery.copy(prizes = lottery.prizes + DraftPrize())) })
        Toggle("回复即可参与", "关闭后，需要点击「参与抽奖」", lottery.entry == "reply", padding = 0.dp) { onChange(lottery.copy(entry = if (it) "reply" else "button")) }
        Heading("参与等级要求")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (level in 0..3) Chip(if (level == 0) "不限等级" else "L$level 起", lottery.min_level == level, { onChange(lottery.copy(min_level = level)) }) }
        Until("开奖时间", lottery.days, lottery.draws_at, never = false) { days, at -> onChange(lottery.copy(days = days, draws_at = at)) }
    }
}

/** A step for each thing asked; what was filled in last time is there already. */
@Composable
fun PositioningForm(asked: DraftPositioning, onChange: (DraftPositioning) -> Unit) {
    val pocket = LocalContext.current.pocket
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        for (field in BACKGROUND) {
            Words(field.label, style = Type.section, color = colors.soft)
            Entry(asked.fields[field.key].orEmpty(), field.hint, 200, Modifier.fillMaxWidth()) { onChange(asked.copy(fields = asked.fields + (field.key to it))) }
        }
        Heading("目标院校")
        val schools = asked.schools.ifEmpty { listOf("") }
        // A name picked from below takes the place of what was typed, so the fields start over with it.
        var picked by remember { mutableIntStateOf(0) }
        schools.forEachIndexed { i, school ->
            key(i, schools.size, picked) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Entry(school, "学校名称，可以写到学院或方向", 30, Modifier.weight(1f)) { onChange(asked.copy(schools = schools.toMutableList().also { list -> list[i] = it })) }
                    if (schools.size > 1) Tap(Icons.Close, "删除目标院校", { onChange(asked.copy(schools = schools.filterIndexed { n, _ -> n != i })) }, size = 16.dp, color = colors.soft)
                }
            }
        }
        if (schools.size < 10) TextAction("添加目标院校", { onChange(asked.copy(schools = schools + "")) })
        // Whole names for the one being typed, or else what is in the plan.
        val typing = schools.last().trim()
        val meant = if (typing.isEmpty()) emptyList() else places.filter { place -> place.name != typing && place.names.any { it.contains(typing, ignoreCase = true) } }.map { it.name }.take(6)
        val planned = plan.map { it.program.school.name + it.program.college.name }.distinct().filter { it !in schools }.take(8)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (name in meant) Chip(name, false, { picked++; onChange(asked.copy(schools = schools.dropLast(1) + name)) })
            if (typing.isEmpty()) for (name in planned) Chip(name, false, { if (schools.size < 10) { picked++; onChange(asked.copy(schools = schools.filter { it.isNotBlank() } + name.take(30))) } }, icon = Icons.Plus)
        }
    }
}
