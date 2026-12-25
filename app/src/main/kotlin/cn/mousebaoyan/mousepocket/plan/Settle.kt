package cn.mousebaoyan.mousepocket.plan

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.Unsettled
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.deadline
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.unsettled
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.copy
import cn.mousebaoyan.mousepocket.ui.quick
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Put off, it isn't asked about for a week. */
private const val WEEK = 7 * 86_400L

/** What is in the plan with its time come and gone, waiting for a word on how it went: the latest first. */
fun List<Planned>.waiting(choices: Choices, now: Long): List<Pair<Planned, Unsettled>> =
    mapNotNull { planned -> planned.unsettled(now)?.takeIf { now - (choices.putOff[planned.program.id] ?: 0) > WEEK }?.let { planned to it } }
        .sortedByDescending { (planned, asked) -> planned.passed(asked)?.at }

/** The time that has come and gone. */
private fun Planned.passed(asked: Unsettled): Moment? = when (asked) {
    Unsettled.APPLYING -> deadline
    Unsettled.COMING -> moment("event:start") ?: moment("event:end")
    Unsettled.RESULT -> moment("event:end") ?: moment("event:start")
}

/** So many of them, to be gone through one by one. */
@Composable
fun SettleCard(waiting: List<Pair<Planned, Unsettled>>) {
    val pocket = LocalContext.current.pocket
    var going by remember { mutableStateOf(false) }
    val go = {
        pocket.usage.count("use.settle")
        going = true
    }
    Card {
        Item("${waiting.size} 个项目待更新进度", onClick = go, about = "报名或活动时间已过", lead = { Lead(Icons.Flag, Tone.SUN) }) { Pill("逐项更新", go, look = Look.TONAL) }
    }
    if (going) SettleSheet(waiting) { going = false }
}

/** One program at a time: how it went, which is all it takes for the next to come. What was said last can be taken back. */
@Composable
private fun SettleSheet(waiting: List<Pair<Planned, Unsettled>>, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    // Those there were as this opened: each that is told of leaves the list it came from.
    val all = remember { waiting }
    var at by remember { mutableIntStateOf(0) }
    var told by remember { mutableStateOf<Pair<Int, Stage>?>(null) }
    fun next() = if (at == all.lastIndex) onClose() else at++
    fun back(index: Int) {
        val (planned, _) = all[index]
        pocket.scope.launch { pocket.plans.set(planned.program, planned.stage) }
        told = null
        at = index
    }
    Sheet(onClose, "更新进度", full = true) {
        AnimatedContent(at, transitionSpec = { (slideInHorizontally(quick()) { it / 4 } + fadeIn(quick())) togetherWith (slideOutHorizontally(quick()) { -it / 4 } + fadeOut(quick())) }, label = "program") { i ->
            val (planned, asked) = all[i]
            val program = planned.program
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 8.dp), Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    SchoolLogo(program.school.name, program.school.logo, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Words(program.school.name, style = Type.item, lines = 1)
                        Words("${program.college.name} ${KINDS[program.kind].orEmpty()}", style = Type.small, color = colors.soft, lines = 2)
                    }
                    if (all.size > 1) Words("${i + 1} / ${all.size}", style = Type.small.copy(fontFeatureSettings = "tnum"), color = colors.soft)
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.bubble).padding(14.dp), Arrangement.spacedBy(2.dp)) {
                    Words(asked.question, style = Type.item)
                    planned.passed(asked)?.let { Words(it.text(now().beijingDay().year), style = Type.small, color = colors.soft) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((label, stage) in asked.answers.reversed()) Pill(label, {
                        pocket.scope.launch { pocket.plans.set(program, stage) }
                        told = i to stage
                        if (i == all.lastIndex) pocket.say("进度已改为「${stage.label}」", "撤销") { back(i) }
                        next()
                    }, Modifier.weight(1f), if (stage.done) Look.QUIET else Look.FILLED, wide = true)
                }
                TextAction("暂不处理", {
                    pocket.choices.change { copy(putOff = putOff + (program.id to now())) }
                    told = null
                    next()
                }, Modifier.align(Alignment.CenterHorizontally), colors.soft)
            }
        }
        told?.let { (index, stage) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Words("${all[index].first.program.school.name}已改为「${stage.label}」", style = Type.small, color = colors.soft, lines = 1)
                TextAction("撤销", { back(index) })
            }
        }
    }
}
