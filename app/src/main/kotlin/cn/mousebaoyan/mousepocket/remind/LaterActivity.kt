package cn.mousebaoyan.mousepocket.remind

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.PendingIntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.Speaking
import cn.mousebaoyan.mousepocket.core.DEADLINE
import cn.mousebaoyan.mousepocket.core.ExtraAlarm
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.beijing
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.deadline
import cn.mousebaoyan.mousepocket.core.laters
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.PocketTheme
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.WhenPicker
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import kotlinx.coroutines.launch

/** 稍后提醒 on a notification: when to be told again is asked over whatever is on the screen. */
class LaterActivity : Speaking() {
    private var asked by mutableStateOf<Intent?>(null)

    /** Pressed on another notification while this is up: it is that one's now. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        asked = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        asked = intent
        setContent {
            val id = asked!!.getIntExtra(PROGRAM, 0)
            val tag = asked!!.getStringExtra(TAG).orEmpty()
            val choices by pocket.choices.flow.collectAsStateWithLifecycle()
            val plan by pocket.plans.plan.collectAsStateWithLifecycle()
            PocketTheme(choices.theme.isDark(), choices.wallpaper) {
                LaterSheet(plan.find { it.program.id == id }, ::finish) { at ->
                    pocket.usage.count("use.later")
                    pocket.scope.launch {
                        pocket.alarms.add(ExtraAlarm(id, at, DEADLINE))
                        pocket.alarms.seen(id)
                    }
                    pocket.notices.cancel(tag)
                    Toast.makeText(this, "将在 ${whenText(at)} 提醒", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    companion object {
        private const val PROGRAM = "program"
        private const val TAG = "tag"

        fun intent(context: Context, program: Int, tag: String): PendingIntent = checkNotNull(
            PendingIntentCompat.getActivity(
                // The address tells one program's from another's.
                context, 0, Intent("later", Uri.fromParts("notice", tag, null), context, LaterActivity::class.java).putExtra(PROGRAM, program).putExtra(TAG, tag), PendingIntent.FLAG_UPDATE_CURRENT, false,
            ),
        )
    }
}

/** Times to be told again before the deadline of [planned], or another one. */
@Composable
private fun LaterSheet(planned: Planned?, onClose: () -> Unit, onPick: (Long) -> Unit) {
    val deadline = planned?.deadline
    val now = remember { now() }
    var picking by remember { mutableStateOf(false) }
    if (picking) return WhenPicker(onClose, now, now.beijing().hour, deadline, onPick)
    Sheet(onClose, "稍后提醒", full = true) {
        if (planned != null) Words(
            listOfNotNull("${planned.program.school.name} ${planned.program.college.name}", deadline?.text(now.beijingDay().year)).joinToString("，"),
            Modifier.padding(horizontal = 22.dp).padding(bottom = 6.dp), Type.small, colors.soft,
        )
        for ((label, at) in laters(now, deadline?.at)) SheetItem(label, { onPick(at) }, Icons.Clock, note = whenText(at))
        SheetItem("其他时间", { picking = true }, Icons.Calendar)
    }
}
