package cn.mousebaoyan.mousepocket.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import cn.mousebaoyan.mousepocket.core.DEADLINE
import cn.mousebaoyan.mousepocket.core.ExtraAlarm
import cn.mousebaoyan.mousepocket.core.FloorRef
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The buttons of the notifications, which do their thing without opening the app. Only what is done
 * here is waited for, as the system gives a receiver seconds: the sites are told by [cn.mousebaoyan.mousepocket.data.Sync].
 */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tag = intent.getStringExtra("tag") ?: return
        val program = intent.getStringExtra("program")?.toInt()
        val post = intent.getStringExtra("post")?.toInt()
        val thread = intent.getStringExtra("thread")?.toInt()
        val floor = intent.getStringExtra("floor")?.toInt()
        work(context) {
            when (intent.action) {
                "applied" -> if (program != null) {
                    plans.of(program)?.let { plans.set(it.program, Stage.APPLIED) }
                    store.remove(Keys.applying)
                    notices.cancel(tag)
                    notices.cancel("countdown")
                }
                "later" -> {
                    // In two hours, or halfway to the deadline when that is sooner.
                    val end = program?.let { plans.of(it) }?.deadline?.at
                    if (end != null) alarms.add(ExtraAlarm(program, now() + minOf(2 * 3600L, (end - now()) / 2), DEADLINE))
                    notices.cancel(tag)
                }
                "want" -> {
                    val wanted = program?.let { withTimeoutOrNull(8000) { schools.program(it) } }
                    if (wanted != null) {
                        plans.set(wanted, Stage.WANT)
                        intent.getStringExtra("message")?.toInt()?.let { messages.seen(it) }
                    } else notices.offline(tag)
                }
                "like" -> if (post != null && thread != null && floor != null) {
                    threads.like(thread, FloorRef(post, floor))
                    messages.readThread(thread)
                }
                "reply" -> {
                    val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence("text")?.toString()?.trim().orEmpty()
                    if (text.isNotEmpty() && thread != null && post != null) {
                        threads.reply(thread, text, post)
                        notices.answered(tag)
                        messages.readThread(thread)
                    }
                }
                "dismiss" -> notices.cancel(tag)
                "swiped" -> {
                    listener.swiped.value = true
                    choices.change { copy(swiped = true) }
                }
            }
        }
    }
}
