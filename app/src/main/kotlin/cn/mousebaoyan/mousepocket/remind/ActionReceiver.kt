package cn.mousebaoyan.mousepocket.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import cn.mousebaoyan.mousepocket.core.FloorRef
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.data.Keys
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
            intent.action?.let { usage.count("notice.$it") }
            when (intent.action) {
                "applied" -> if (program != null) {
                    plans.of(program)?.let { plans.set(it.program, Stage.APPLIED) }
                    alarms.seen(program)
                    store.remove(Keys.applying)
                    notices.cancel(tag)
                    notices.cancel("countdown")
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
                        // Where they may choose, and here can't, as they would unless they said otherwise.
                        threads.reply(thread, text, post, true.takeIf { intent.getStringExtra("anonymity") == "optional" })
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
