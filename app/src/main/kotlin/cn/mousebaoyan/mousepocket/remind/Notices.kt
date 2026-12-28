package cn.mousebaoyan.mousepocket.remind

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.MainActivity
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.R
import cn.mousebaoyan.mousepocket.core.ClockMessage
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.Notification
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.TimeValue
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.beijing
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.daysAway
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.core.quote
import cn.mousebaoyan.mousepocket.core.said
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.core.told
import cn.mousebaoyan.mousepocket.core.unix
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Unseen
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.ui.NOTIFIED
import cn.mousebaoyan.mousepocket.ui.siteUrl
import cn.mousebaoyan.mousepocket.update.Release
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import coil3.transform.CircleCropTransformation
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Each kind is a channel of the system's, given another sound there, and turned off there or in the
 * app. [locked] is all it says on a locked screen. In the order of what matters.
 */
enum class Kind(val id: String, val label: String, val about: String, val locked: String, val importance: Int) {
    DEADLINE("deadline", "截止提醒", "计划中的项目报名截止前", "有项目即将截止", NotificationManager.IMPORTANCE_HIGH),
    EVENT("event", "活动提醒", "已报名的项目有活动、资格审核等安排之前", "明天有安排", NotificationManager.IMPORTANCE_HIGH),
    MOVED("moved", "截止时间变更", "计划中的项目更改了报名截止时间", "有项目更改了截止时间", NotificationManager.IMPORTANCE_HIGH),
    REPLY("reply", "回复我、@我", "可以直接在通知中回复", "有人回复了你", NotificationManager.IMPORTANCE_HIGH),
    WON("won", "中奖、回答被采纳", "", "有中奖或采纳通知", NotificationManager.IMPORTANCE_DEFAULT),
    COLLEGE("college", "学院新通知", "关注的学院发布了通知", "关注的学院发布了通知", NotificationManager.IMPORTANCE_LOW),
    THREAD("thread", "帖子有新回复", "自己的和关注的帖子", "帖子有新回复", NotificationManager.IMPORTANCE_LOW),
    LIKES("likes", "赞、短评、徽章、升级", "", "有人赞了你", NotificationManager.IMPORTANCE_MIN),
    LIVE("live", "后台连接", "保持后台连接时显示，关闭后不影响接收消息", "已连接", NotificationManager.IMPORTANCE_MIN),
    COUNTDOWN("countdown", "报名倒计时", "点击「前往报名」后，显示距截止的剩余时间", "正在报名", NotificationManager.IMPORTANCE_DEFAULT),
    UPDATE("update", "新版本", "", "新版本可以安装", NotificationManager.IMPORTANCE_LOW),
}

private fun kindOf(type: String) = when (type) {
    "reply", "mention" -> Kind.REPLY
    "thread_reply", "watching", "following" -> Kind.THREAD
    "solved", "lottery" -> Kind.WON
    else -> Kind.LIKES
}

/** What a reminder of [moment] comes as; null for one about what has no time in the notice. */
fun Planned.kindOf(moment: Moment?): Kind = if (moment?.isDeadline ?: (stage == Stage.WANT)) Kind.DEADLINE else Kind.EVENT

private const val GROUP = "news"
/** What the phone's settings list the kinds under. */
private const val ALL = "pocket"

/** The hour the night begins at. */
private const val NIGHT = 23

/** Everything the app puts in the notification shade (docs/reminders.md §2). */
class Notices(private val pocket: Pocket) {
    private val context = pocket.context
    private val manager = NotificationManagerCompat.from(context)

    init {
        // Those of a kind the app had before would go on being listed in the phone's settings.
        manager.deleteUnlistedNotificationChannels(Kind.entries.map { it.id })
        manager.createNotificationChannelGroup(NotificationChannelGroup(ALL, "鼠兜"))
        manager.createNotificationChannels(
            Kind.entries.map { kind ->
                NotificationChannel(kind.id, kind.label, kind.importance).apply {
                    description = kind.about
                    group = ALL
                    setShowBadge(kind != Kind.LIVE && kind != Kind.COUNTDOWN)
                    if (kind == Kind.COUNTDOWN) setSound(null, null)
                }
            },
        )
    }

    /** Before Android 13 the system lets every app through without asking, so there the app's own question decides. */
    val allowed: Boolean get() = manager.areNotificationsEnabled() && (Build.VERSION.SDK_INT >= 33 || pocket.choices.now.notify == true)

    /** Whether the system lets this kind through, whatever was chosen in the app. */
    fun open(kind: Kind): Boolean =
        allowed && manager.getNotificationChannelGroup(ALL)?.isBlocked != true && manager.getNotificationChannel(kind.id)?.importance != NotificationManager.IMPORTANCE_NONE

    fun shows(kind: Kind): Boolean = kind !in pocket.choices.now.muted && open(kind)

    /** What keeps this kind from being seen, or heard where it should be, for people; null when nothing does. */
    fun held(kind: Kind): String? = when {
        !allowed -> "通知未开启"
        !shows(kind) -> "「${kind.label}」已关闭"
        // Some systems do this to a new app by themselves; and someone may have chosen no sound at all.
        kind.importance >= NotificationManager.IMPORTANCE_DEFAULT && manager.getNotificationChannel(kind.id)!!.run { importance < NotificationManager.IMPORTANCE_DEFAULT || sound == null } -> "「${kind.label}」已设为静音"
        else -> null
    }

    /** At night nothing makes a sound, but for what closes before the day is out. */
    private fun quiet(): Boolean = pocket.choices.now.quiet && now().beijing().hour.let { it >= NIGHT || it < 8 }

    private fun hushed(moment: Moment?): Boolean = quiet() && (moment == null || moment.at - now() > 12 * 3600)

    /** On a locked screen that shows no more than it has to, only what kind of thing it is. */
    private fun builder(kind: Kind, title: String, text: String): NotificationCompat.Builder {
        // In a group, or Android 16 puts it in one with whatever else has none, and lets it make no sound.
        fun plain(title: String, text: String) = NotificationCompat.Builder(context, kind.id).setGroup(kind.id)
            .setSmallIcon(R.drawable.notify).setColor(0xFF2B7A6B.toInt()).setContentTitle(title).setContentText(text).setAutoCancel(true)
        return plain(title, text).setPublicVersion(plain("鼠兜", kind.locked).build())
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
    }

    @SuppressLint("MissingPermission")
    private fun show(tag: String, notification: android.app.Notification) {
        if (allowed) manager.notify(tag, 1, notification)
    }

    fun cancel(tag: String) = manager.cancel(tag, 1)

    /** Whoever they were for has signed out. */
    fun clear() = manager.cancelAll()

    /** What has been seen, here or on another device, is gone from the shade as well. */
    suspend fun settle(notifications: List<Notification>, messages: List<ClockMessage>) {
        val unseen = notifications.filter { !it.read }
        val there = unseen.mapTo(HashSet(), ::tagOf) + messages.filter { !it.seen }.map(::tagOf)
        val (rest, seen) = manager.activeNotifications.filter { it.notification.group == GROUP && it.tag != SUMMARY }.partition { it.tag in there }
        seen.forEach { cancel(it.tag) }
        if (rest.isEmpty()) cancel(SUMMARY)
        // Where only some of a thread was seen, what is left of it is put anew.
        val left = unseen.mapTo(HashSet()) { it.id }
        for (shown in rest) if (shown.notification.extras.getLongArray(ITEMS)?.any { it !in left } == true) inThread(shown.tag.removePrefix(THREAD).toInt(), again = true)
    }

    private fun tagOf(item: Notification) = item.thread?.let { "$THREAD${it.id}" } ?: "note ${item.id}"
    private fun tagOf(message: ClockMessage) = "clock ${message.id}"

    /** Opens the app at an address of the sites', the way a link does. */
    fun open(address: String): PendingIntent = checkNotNull(
        PendingIntentCompat.getActivity(
            context, 0, Intent(Intent.ACTION_VIEW, address.toUri(), context, MainActivity::class.java).putExtra(NOTIFIED, true), PendingIntent.FLAG_UPDATE_CURRENT, false,
        ),
    )

    private fun act(action: String, tag: String, vararg extras: Pair<String, String>, mutable: Boolean = false): PendingIntent {
        // The address tells one of the same action from another.
        val intent = Intent(action, Uri.fromParts("notice", tag, null), context, ActionReceiver::class.java).putExtra("tag", tag)
        for ((name, value) in extras) intent.putExtra(name, value)
        return checkNotNull(PendingIntentCompat.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT, mutable))
    }

    // ---- From the phone's own alarms

    /** What is said of [moment], as things stand [at] that time; it is null for a time someone added about what has none in the notice. */
    fun told(planned: Planned, moment: Moment?, at: Long): Pair<String, String> {
        val program = planned.program
        val today = at.beijingDay()
        return "${program.school.name} ${program.college.name}" to when {
            moment == null -> "「${KINDS[program.kind]}」你设置的提醒时间已到，通知未注明时间"
            planned.kindOf(moment) == Kind.DEADLINE -> "「${KINDS[program.kind]}」${moment.value.text(today.year)} 截止，" +
                (if (moment.at - at < 86_400) "还有 ${timeLeft(moment.at, at)}" else daysAway(moment.day, today)) + if (planned.rolling) "，额满即止" else ""
            else -> "${daysAway(moment.day, today)} ${moment.value.text(today.year)}：${moment.label}"
        }
    }

    /**
     * What was told of a program is taken back once that is done with, the program is out of the plan or nobody wants to
     * be told, and told anew where the deadline has moved. What can't be swiped away or rings on goes on doing so only as
     * long as that is what it should do.
     */
    fun settleDue(plan: Map<Int, Planned>) {
        val unseen = pocket.choices.now.unseen
        for ((id, shown) in dues()) {
            val planned = plan[id]
            val ahead = planned?.deadline?.takeIf { it.over > now() }
            val kind = Kind.entries.first { it.id == shown.channelId }
            val moved = shown.extras.containsKey(CLOSES) && shown.extras.getLong(CLOSES) != planned?.closes
            if (planned == null || planned.stage.done || !shows(kind) || kind == Kind.DEADLINE && planned.stage != Stage.WANT || moved && ahead == null) cancelDue(id)
            else if (moved || shown.has(STAYS) && unseen == Unseen.ONCE || shown.has(RINGS_ON) && (unseen != Unseen.ON || hushed(ahead))) {
                // Only changed, it would go on ringing: the system stops the sound of what is taken away.
                cancelDue(id)
                due(planned, ahead, anew = true)
            }
        }
    }

    /** When applying is over, as the notice says now; 0 where it doesn't. */
    private val Planned.closes get() = deadline?.over ?: 0L

    private fun dues() = manager.activeNotifications.mapNotNull { shown -> shown.tag?.takeIf { it.startsWith(DUE) }?.let { it.removePrefix(DUE).toInt() to shown.notification } }

    private fun android.app.Notification.has(flag: Int) = flags and flag != 0

    /** When what rings on is to stop for the night; [rang], something has only just begun to. */
    fun nightfall(now: Long, rang: Boolean): Long? {
        val choices = pocket.choices.now
        if (!choices.quiet || choices.unseen != Unseen.ON || !rang && dues().none { (_, shown) -> shown.has(RINGS_ON) }) return null
        val tonight = now.beijingDay().atTime(NIGHT, 0).unix()
        return if (tonight > now) tonight else tonight + 86_400
    }

    fun cancelDue(program: Int) = cancel("$DUE$program")

    /** Whether it was told of. [anew], it was up already, and only changes how it is there. */
    fun due(planned: Planned, moment: Moment?, anew: Boolean = false): Boolean {
        val program = planned.program
        val kind = planned.kindOf(moment)
        val applying = kind == Kind.DEADLINE
        if (!shows(kind)) return false
        val tag = "$DUE${program.id}"
        val (title, text) = told(planned, moment, now())
        val unseen = pocket.choices.now.unseen
        val silent = anew || hushed(moment)
        val stays = applying && unseen != Unseen.ONCE
        val built = builder(kind, title, text).setContentIntent(open("${BuildConfig.CLOCK}/programs/${program.id}"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setSilent(silent).setOngoing(stays)
        // It can't be swiped away, so once the time is over it goes by itself.
        if (stays && moment != null) built.setTimeoutAfter((moment.over - now()) * 1000)
        if (applying) {
            built.addExtras(Bundle().apply { putLong(CLOSES, planned.closes) })
            if (planned.detail?.applyUrl != null) built.addAction(0, "前往报名", open("${BuildConfig.CLOCK}/programs/${program.id}#$APPLY"))
            built.addAction(0, "已报名", act("applied", tag, "program" to "${program.id}"))
            if (moment != null) built.addAction(0, "稍后提醒", LaterActivity.intent(context, program.id, tag))
        }
        show(tag, built.build().apply { if (applying && unseen == Unseen.ON && !silent) flags = flags or RINGS_ON })
        return true
    }

    /** [old] is when it closed before. */
    fun moved(planned: Planned, old: TimeValue) {
        if (!shows(Kind.MOVED)) return
        val program = planned.program
        val year = now().beijingDay().year
        val text = "${program.college.name} ${KINDS[program.kind].orEmpty()}：" + (program.apply?.end?.let { "改为 ${it.text(year)}，" } ?: "不再注明截止时间，") + "原为 ${old.text(year)}"
        show(
            "moved ${program.id}",
            builder(Kind.MOVED, "${program.school.name} 报名截止时间已变更", text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open("${BuildConfig.CLOCK}/programs/${program.id}")).setSilent(quiet()).build(),
        )
    }

    // ---- From the forum

    /** Someone who has just opened the app finds what came before that in it, so it makes no sound. */
    private fun late(at: Long) = context.visible.value && at < now() - 60

    /** Tells of what is new and lets the forum know which were shown, so their emails don't go. */
    suspend fun forum(news: List<Notification>, open: Int?) {
        val shown = mutableListOf<Notification>()
        for ((thread, items) in news.groupBy { it.thread?.id }) {
            // The thread is on the screen: there it is seen already.
            if (thread != null && thread == open) {
                shown += items
                continue
            }
            val visible = items.filter { shows(kindOf(it.type)) }
            if (visible.isEmpty()) continue
            if (thread == null) visible.forEach { one(it) } else inThread(thread)
            shown += visible
        }
        if (shown.isEmpty()) return
        gather()
        pocket.sync.act {
            send(Write(method = "POST", path = "/notifications/shown", slot = "shown ${shown.map { it.id to it.count }}", body = json("shown" to shown.map { json("id" to it.id, "count" to it.count) })))
        }
    }

    private fun one(item: Notification) {
        show(
            tagOf(item), builder(kindOf(item.type), item.said(), item.quote()).setContentIntent(open("${BuildConfig.FORUM}/notifications")).setGroup(GROUP).setSilent(quiet() || late(item.created_at)).build(),
        )
    }

    /**
     * One for a thread, like a chat, of all in it that hasn't been seen: what matters most of that
     * decides its sound and buttons, and more of the same adds to it quietly. [again] some of it was
     * seen meanwhile: the rest makes no sound.
     */
    private suspend fun inThread(thread: Int, again: Boolean = false) {
        val items = pocket.store.get(Keys.notifications)?.value.orEmpty().filter { it.thread?.id == thread && !it.read && shows(kindOf(it.type)) }.sortedBy { it.created_at }
        val latest = items.lastOrNull() ?: return
        val tag = tagOf(latest)
        val kind = items.minOf { kindOf(it.type) }
        val title = latest.thread?.title.orEmpty()
        val floor = items.mapNotNull { it.post?.floor }.minOrNull()
        val before = manager.activeNotifications.find { it.tag == tag }?.notification?.channelId
        val built = builder(kind, title, latest.said()).setGroup(GROUP).setOnlyAlertOnce(before == kind.id).setSilent(again || quiet() || late(latest.created_at))
            .addExtras(Bundle().apply { putLongArray(ITEMS, items.map { it.id }.toLongArray()) })
            .setContentIntent(open("${BuildConfig.FORUM}/t/$thread" + if (floor != null) "?floor=$floor" else ""))
        val talking = items.filter { it.type in TALK && it.quote().isNotEmpty() }
        if (talking.isNotEmpty()) {
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName("我").build()).setConversationTitle(title).setGroupConversation(true)
            for (item in talking.takeLast(7)) style.addMessage(item.quote(), item.created_at * 1000, person(item.actor))
            built.setStyle(style).setCategory(NotificationCompat.CATEGORY_MESSAGE)
        } else built.setStyle(NotificationCompat.BigTextStyle().bigText(items.joinToString("\n") { listOf(it.said(), it.quote()).filter(String::isNotEmpty).joinToString("：") }))
        val asking = items.lastOrNull { kindOf(it.type) == Kind.REPLY && it.post != null }
        if (asking != null) {
            val post = "post" to "${asking.post!!.id}"
            // Whether they are named is said before they write; where that isn't known, they write in the thread.
            val anonymity = withTimeoutOrNull(3000) { pocket.threads.anonymityIn(thread) }
            val reply = if (anonymity == "named") "回复" else "匿名回复"
            if (anonymity != null) built.addAction(
                NotificationCompat.Action.Builder(0, reply, act("reply", tag, "thread" to "$thread", post, "anonymity" to anonymity, mutable = true))
                    .addRemoteInput(RemoteInput.Builder("text").setLabel("$reply ${asking.actor?.display_name.orEmpty()}").build())
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).setAllowGeneratedReplies(false).build(),
            )
            built.addAction(0, "赞", act("like", tag, "thread" to "$thread", post, "floor" to "${asking.post!!.floor}"))
        }
        show(tag, built.build())
    }

    private suspend fun person(writer: Writer?): Person {
        val face = writer?.avatar_url?.let { url ->
            val request = ImageRequest.Builder(context).data(siteUrl(BuildConfig.FORUM, url)).size(128).allowHardware(false).transformations(CircleCropTransformation()).build()
            (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        }
        return Person.Builder().setName(writer?.display_name ?: "群友").setKey("${writer?.id ?: 0} ${writer?.number}").apply { face?.let { setIcon(IconCompat.createWithBitmap(it)) } }.build()
    }

    /** Answered from the shade. From Android 15 on the system holds on to such a one until it is posted anew. */
    fun answered(tag: String) {
        val active = manager.activeNotifications.find { it.tag == tag }?.notification ?: return
        show(tag, NotificationCompat.Builder(context, active).setOnlyAlertOnce(true).setSilent(true).build())
        cancel(tag)
    }

    /** Said from the shade, and turned down: it waits in the thread. */
    fun refused(thread: Int, why: String) = show(
        "refused $thread", builder(Kind.REPLY, "回复发送失败", why).setContentIntent(open("${BuildConfig.FORUM}/t/$thread")).build(),
    )

    /** What was pressed needed a network, and there was none. */
    fun offline(tag: String) {
        val active = manager.activeNotifications.find { it.tag == tag }?.notification ?: return
        show(tag, NotificationCompat.Builder(context, active).setContentText("网络未连接，操作未完成。请联网后重试").setStyle(null).setOnlyAlertOnce(true).setSilent(true).build())
    }

    // ---- From 鼠钟

    suspend fun clock(messages: List<ClockMessage>, plan: Map<Int, Planned>) {
        val shown = mutableListOf<Int>()
        for (message in messages) {
            val kind = when (message.kind) {
                "deadline_changed" -> Kind.MOVED
                "deadline_soon" -> Kind.DEADLINE
                else -> Kind.COLLEGE
            }
            if (!shows(kind)) continue
            val planned = message.programs.firstNotNullOfOrNull(plan::get)
            if (message.kind == "deadline_soon" && planned != null) {
                when (if (planned.stage == Stage.WANT) pocket.alarms.tells(planned) else true) {
                    // The phone tells of it itself; and once applied it is of no use.
                    true -> {
                        shown += message.id
                        continue
                    }
                    // Turned off here, it is left to the email.
                    false -> continue
                    null -> Unit
                }
            }
            shown += message.id
            val tag = tagOf(message)
            val only = message.programs.singleOrNull()
            val (title, text) = message.told(only?.let(plan::get)?.program)
            val built = builder(kind, title, text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open(BuildConfig.CLOCK + message.link)).setGroup(GROUP).setSilent(quiet() || late(message.created_at))
            if (message.kind == "college_news" && only != null && only !in plan) built.addAction(0, "想报", act("want", tag, "program" to "$only", "message" to "${message.id}"))
            show(tag, built.build())
        }
        if (shown.isEmpty()) return
        gather()
        pocket.sync.act { send(Write(toClock = true, method = "POST", path = "/messages/shown", slot = "shown $shown", body = json("ids" to shown))) }
    }

    /** Several at once fold into one. */
    private fun gather() {
        val inGroup = manager.activeNotifications.count { it.notification.group == GROUP && it.tag != SUMMARY }
        if (inGroup < 2) return
        show(
            SUMMARY,
            NotificationCompat.Builder(context, Kind.THREAD.id).setSmallIcon(R.drawable.notify).setColor(0xFF2B7A6B.toInt()).setGroup(GROUP).setGroupSummary(true)
                .setStyle(NotificationCompat.InboxStyle().setSummaryText("$inGroup 条")).setSilent(true).setAutoCancel(true).setContentIntent(open("${BuildConfig.FORUM}/notifications")).build(),
        )
    }

    // ---- Standing ones

    /** What is next in the plan: what, when, and its address. */
    fun nextIn(plan: List<Planned>): Triple<String, String, String>? {
        val now = now()
        val (planned, moment) = plan.mapNotNull { p -> p.next(now)?.let { p to it } }.minByOrNull { it.second.at } ?: return null
        return Triple(
            "${planned.program.school.name} ${planned.program.college.name}",
            "${moment.label} ${moment.value.text(now.beijingDay().year)}，${daysAway(moment.day, now.beijingDay())}",
            "${BuildConfig.CLOCK}/programs/${planned.program.id}",
        )
    }

    /** The system wants one for as long as the connection stands. It says what is [next], can be swiped away, and turned off for good. */
    fun standing(next: Triple<String, String, String>?): android.app.Notification =
        NotificationCompat.Builder(context, Kind.LIVE.id).setSmallIcon(R.drawable.notify).setContentTitle(next?.first ?: "有新消息会提醒你").setContentText(next?.second).setSilent(true)
            .setShowWhen(false).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open(next?.third ?: BuildConfig.FORUM)).setDeleteIntent(act("swiped", "standing"))
            .addAction(0, "不再显示", checkNotNull(PendingIntentCompat.getActivity(context, 0, context.settingsOf(Kind.LIVE), PendingIntent.FLAG_UPDATE_CURRENT, false))).build()

    /** Started by someone who went to fill in a form: how long is left, where it can be seen from there. */
    fun countdown(planned: Planned) {
        val deadline = planned.deadline ?: return
        val until = deadline.at
        if (until - now() !in 1..86_400) return
        val tag = "countdown"
        val program = planned.program
        show(
            tag,
            NotificationCompat.Builder(context, Kind.COUNTDOWN.id).setSmallIcon(R.drawable.notify).setColor(0xFFA64E2A.toInt()).setColorized(false)
                .setContentTitle("${program.school.name} ${program.college.name}").setContentText("${deadline.value.text(now().beijingDay().year)} 报名截止")
                .setWhen(until * 1000).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true).setSilent(true)
                .setTimeoutAfter((until - now()) * 1000).setRequestPromotedOngoing(true)
                .setContentIntent(open("${BuildConfig.CLOCK}/programs/${program.id}"))
                .addAction(0, "已报名", act("applied", tag, "program" to "${program.id}")).addAction(0, "关闭倒计时", act("dismiss", tag)).build(),
        )
    }

    /** Found while nobody had the app open, and got ready. */
    fun updatable(release: Release) = show("update", builder(Kind.UPDATE, "新版本 ${release.version} 可以安装", "点击查看更新内容").setContentIntent(open(TODAY)).build())

    /** The system ends an app to replace it, so whoever was using it finds it gone. */
    fun updated() = show("update", builder(Kind.UPDATE, "更新完成", "当前版本 ${BuildConfig.VERSION_NAME}，点击查看更新内容").setContentIntent(open(TODAY)).build())

    /** Nothing of anyone's is in it, so a locked screen shows it as it is. */
    fun test() = show("test", builder(Kind.DEADLINE, "测试提醒", "提醒功能正常").setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setContentIntent(open("${BuildConfig.CLOCK}/")).build())

    companion object {
        /** After a program's address: on to its form at once. */
        const val APPLY = "apply"
        /** Not an address of any site's: the page the app opens at. */
        const val TODAY = "mousepocket:today"
        private const val SUMMARY = "group"
        private const val THREAD = "thread "
        private const val DUE = "due "
        /** [closes] as it was then. */
        private const val CLOSES = "closes"
        private const val STAYS = android.app.Notification.FLAG_ONGOING_EVENT
        private const val RINGS_ON = android.app.Notification.FLAG_INSISTENT
        /** The IDs of what one for a thread is made of. */
        private const val ITEMS = "items"
        private val TALK = setOf("reply", "thread_reply", "mention", "watching", "boost")
    }
}
