package cn.mousebaoyan.mousepocket.remind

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
import cn.mousebaoyan.mousepocket.core.Rings
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.data.Unseen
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

/** When the phone rings for what is in the plan, and what it does until someone has seen to it (docs/reminders.md §3). */
@Composable
fun RingsCard() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Boolean?>(null) }
    var waiting by remember { mutableStateOf(false) }
    fun set(change: Choices.() -> Choices) {
        pocket.choices.change(change)
        pocket.scope.launch { pocket.alarms.set() }
    }
    val (deadline, event) = choices.rings
    Card(title = "截止和活动") {
        Go("报名截止", { picking = true }, Icons.Clock, Tone.SUN, about = Rings.DEADLINE.inWords(deadline, true))
        Go("后续活动", { picking = false }, Icons.Flag, Tone.SKY, about = Rings.EVENT.inWords(event, false))
        Go("截止提醒未处理时", { waiting = true }, Icons.Refresh, Tone.ROSE, about = choices.unseen.label)
        CalendarChoice()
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
    if (waiting) Sheet({ waiting = false }, "截止提醒未处理时") {
        for (unseen in Unseen.entries) SheetPick(unseen.label, unseen == choices.unseen, { waiting = false; set { copy(unseen = unseen) } })
    }
}
