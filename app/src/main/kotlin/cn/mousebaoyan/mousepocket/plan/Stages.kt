package cn.mousebaoyan.mousepocket.plan

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.alarmsFor
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.Typing
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Rule
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.SheetPick
import cn.mousebaoyan.mousepocket.ui.leaveFor
import kotlinx.coroutines.launch

/** 想报: into the plan with one tap, and from then on where it stands. */
@Composable
fun WantButton(program: Program, mine: Planned?, modifier: Modifier = Modifier) {
    val pocket = LocalContext.current.pocket
    val haptics = LocalHapticFeedback.current
    var choosing by remember { mutableStateOf(false) }
    if (mine == null) {
        Pill("想报", {
            pocket.signIn.then {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                pocket.want(program)
            }
        }, modifier, Look.TONAL)
    } else {
        Pill(mine.stage.label, { choosing = true }, modifier, Look.DONE)
    }
    if (choosing && mine != null) StageSheet(mine) { choosing = false }
}

/** Into the plan, with a word on what comes of it. */
fun Pocket.want(program: Program) = signIn.then {
    scope.launch {
        val besides = plans.set(program, Stage.WANT)
        asking.value = Kind.DEADLINE
        val held = notices.held(Kind.DEADLINE)
        val planned = Planned(program, Stage.WANT.key)
        val end = planned.deadline?.at
        when {
            // Whether to remind is being asked.
            choices.now.notify == null -> besides?.let(::say)
            held != null -> say("已加入计划。$held，届时不会响铃", "前往开启") {
                letThrough(Kind.DEADLINE)
                if (notices.held(Kind.DEADLINE) == null) say("提醒已开启，截止前会提醒你")
            }
            besides != null -> say(besides)
            alarmsFor(planned, now(), choices.now.rings).isNotEmpty() -> say("已加入计划，截止前会提醒你")
            end == null -> say("已加入计划。通知未注明截止时间，注明后会提醒你")
            end > now() -> say("已加入计划，${timeLeft(end, now())}后截止")
            else -> say("已加入计划")
        }
    }
}

/** On to [stage]; what was before can be had back while [words] show. */
fun Pocket.move(program: Program, stage: Stage, words: String) = signIn.then {
    scope.launch {
        val before = plans.of(program.id)
        plans.set(program, stage)
        say(words, "撤销") { scope.launch { if (before == null) plans.remove(program) else plans.set(program, before.stage) } }
    }
}

fun Pocket.applied(program: Program) {
    notices.cancel("countdown")
    move(program, Stage.APPLIED, "已报名，截止提醒已取消")
}

/** How far one is with a program, and what else goes with it in the plan. */
@Composable
fun StageSheet(planned: Planned, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    var noting by remember { mutableStateOf(false) }
    if (noting) return NoteBox(planned, onClose)
    fun leave(act: suspend () -> Unit) {
        onClose()
        pocket.signIn.then { pocket.scope.launch { act() } }
    }
    Sheet(onClose, "${planned.program.school.name} ${planned.program.college.name}", full = true) {
        for (stage in Stage.entries) SheetPick(stage.label, stage == planned.stage, { onClose(); if (stage != planned.stage) pocket.move(planned.program, stage, "进度已改为「${stage.label}」") })
        Rule(Modifier.padding(horizontal = 22.dp, vertical = 6.dp))
        SheetItem(if (planned.note.isBlank()) "添加备注" else "修改备注", { noting = true }, Icons.Edit, note = planned.note.ifBlank { "仅自己可见" })
        SheetItem("移出计划", {
            leave {
                pocket.plans.remove(planned.program)
                pocket.say("已移出计划，不再提醒", "撤销") { pocket.scope.launch { pocket.plans.set(planned.program, planned.stage, planned.note) } }
            }
        }, Icons.Trash, danger = true)
    }
}

/** A few words with a program that only their author sees. */
@Composable
fun NoteBox(planned: Planned, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    fun keep(text: String) {
        onClose()
        pocket.signIn.then { pocket.scope.launch { pocket.plans.set(planned.program, note = text) } }
    }
    Typing("备注", "仅自己可见", planned.note, 1000, onClose, extra = if (planned.note.isNotBlank()) "清空" to { keep("") } else null, onDone = ::keep)
}

suspend fun Context.goApply(program: Int) {
    val planned = pocket.plans.of(program) ?: return
    planned.detail?.applyUrl?.let { goApply(planned, it) }
}

/** To the college's own page to apply, with the time left in sight there; coming back is asked how it went. */
fun Context.goApply(planned: Planned, url: String) {
    if (!leaveFor(url)) return
    pocket.notices.countdown(planned)
    pocket.scope.launch { pocket.store.put(Keys.applying, planned) }
}
