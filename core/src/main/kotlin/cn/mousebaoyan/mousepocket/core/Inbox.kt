package cn.mousebaoyan.mousepocket.core

import java.time.LocalDate

// 消息: the forum's notifications and 鼠钟's messages in one list, a thread's together in one line.

enum class InboxFilter(val label: String) { ALL("全部"), ME("与我相关"), CLOCK("院校"), OTHER("其他") }

private val ABOUT_ME = setOf("mention", "reply", "thread_reply", "solved")

/** Of these there are many and one says much what another does, so a day's come together. */
private val ALIKE = setOf("like", "boost", "badge")

/** Meant for this person alone: someone who speaks to them, or a prize they won. */
private val Notification.forMe get() = type in ABOUT_ME || type == "lottery" && data["result"] == "won"

sealed interface Entry {
    val key: String
    val at: Long
    val unread: Boolean
    fun fits(filter: InboxFilter): Boolean

    /** One of the forum's, or several that go together. */
    sealed interface OfForum : Entry {
        val items: List<Notification>
        override val at get() = items.maxOf { it.created_at }
        override val unread get() = items.any { !it.read }
    }

    data class OfThread(override val items: List<Notification>) : OfForum {
        /** The one that matters most: someone who wants an answer before someone who liked it. */
        val first = items.minWith(compareBy({ !it.forMe }, { -it.created_at }))
        /** Where to open it: the earliest floor of these, so none is skipped. */
        val floor = items.mapNotNull { it.post?.floor }.minOrNull()
        override val key = "n${items.first().id}"
        override fun fits(filter: InboxFilter) = when (filter) {
            InboxFilter.ALL -> true
            InboxFilter.ME -> first.forMe
            InboxFilter.CLOCK -> false
            InboxFilter.OTHER -> !first.forMe
        }
    }

    /** Several likes, remarks or badges of one [day], none of which waits for an answer. */
    data class OfDay(val type: String, val day: LocalDate, override val items: List<Notification>) : OfForum {
        override val key = "$type $day $unread"
        override fun fits(filter: InboxFilter) = filter == InboxFilter.ALL || filter == InboxFilter.OTHER

        fun said(): String = when (type) {
            "like" -> "收到 ${items.sumOf { it.count }} 个赞"
            "boost" -> "收到 ${items.sumOf { it.count }} 条短评"
            else -> "获得 ${items.size} 枚徽章"
        }

        fun quote(): String = items.map { if (type == "badge") it.data["name"].orEmpty() else it.quote().replace('\n', ' ') }.filter { it.isNotEmpty() }.joinToString(if (type == "badge") "、" else "；")
    }

    data class OfClock(val message: ClockMessage, val program: Program? = null) : Entry {
        override val key = "c${message.id}"
        override val at = message.created_at
        override val unread = !message.seen
        override fun fits(filter: InboxFilter) = filter == InboxFilter.ALL || filter == InboxFilter.CLOCK
    }
}

private val LEFT = Regex("（(?:就在今天|还剩 \\d+ 天)）")

/**
 * What a message says first, and then. 鼠钟 puts the college and the notice's own name before what
 * happened, which a phone would cut off: about a known program, what happened comes right after its school.
 */
fun ClockMessage.told(program: Program?, now: Long = created_at): Pair<String, String> {
    // How much was left is true of the day it came.
    val body = if (now.beijingDay() == created_at.beijingDay()) body else body.replace(LEFT, "")
    val what = when (kind) {
        "deadline_changed" -> "报名截止时间已变更"
        "deadline_soon" -> "即将截止"
        else -> null
    }
    if (what == null || program == null) return title.replace(Regex("「[^」]*」"), "") to body
    // Which notice says so is on the program's page.
    return "${program.school.name} $what" to "${program.college.name} ${KINDS[program.kind].orEmpty()}：${body.substringBefore("；依据")}"
}

/** [programs] are those the phone knows, by ID. */
fun inbox(notifications: List<Notification>, messages: List<ClockMessage>, programs: Map<Int, Program> = emptyMap()): List<Entry> {
    // What was read stays apart from what is new in the same thread, or of the same day.
    val (alike, others) = notifications.partition { it.type in ALIKE }
    val threads = others
        .groupBy { n -> n.thread?.let { it.id to n.read } ?: n.id }
        .map { Entry.OfThread(it.value) }
    val days = alike
        .groupBy { n -> Triple(n.type, n.created_at.beijingDay(), n.read) }
        .map { (of, some) -> if (some.size == 1) Entry.OfThread(some) else Entry.OfDay(of.first, of.second, some) }
    return (threads + days + messages.map { Entry.OfClock(it, it.programs.singleOrNull()?.let(programs::get)) }).sortedByDescending { it.at }
}

/** Those [within] a time, a thread's with only what is of then. */
fun List<Entry>.of(within: Between): List<Entry> = if (within == Between.ALL) this else mapNotNull { entry ->
    if (entry is Entry.OfThread) entry.items.filter { it.created_at in within }.takeIf { it.isNotEmpty() }?.let(Entry::OfThread) else entry.takeIf { it.at in within }
}.sortedByDescending { it.at }

/** The reactions people can leave, in the order the site shows them. */
val REACTIONS = mapOf(
    "heart" to "❤️", "+1" to "👍", "laughing" to "😆", "open_mouth" to "😮", "clap" to "👏",
    "tada" to "🎉", "hugs" to "🤗", "thinking" to "🤔", "sob" to "😭", "mouse" to "🐭",
)

/** What happened, said to whom it happened. */
fun Notification.said(): String {
    val who = actor?.display_name ?: ""
    val others = if (count > 1) "等 $count 人" else ""
    return when (type) {
        "reply" -> "$who 回复了你"
        "thread_reply" -> if (count > 1) "你的帖子有 $count 条新回复" else "$who 回复了你的帖子"
        "mention" -> "$who 提到了你"
        "like" -> "$who$others 赞了你 ${REACTIONS[data["emoji"]].orEmpty()}".trimEnd()
        "boost" -> "$who$others 给你留了短评"
        "watching" -> if (count > 1) "你关注的帖子有 $count 条新回复" else "$who 回复了你关注的帖子"
        "following" -> "$who 发布了新帖"
        "solved" -> "你的回答已被采纳"
        "moderation" -> when (data["action"]) {
            "approve" -> "你的内容已通过审核"
            "reject" -> "你的内容未通过审核"
            "hide" -> "你的内容已被隐藏"
            "unhide" -> "你的内容已恢复显示"
            "merge" -> "你的帖子已合并到其他帖子"
            else -> "版主处理了你的内容"
        }
        "suggestion" -> when (data["kind"]) {
            "new" -> "$who 建议修改你的帖子"
            "accepted" -> "你的修改建议已被采纳"
            "rejected" -> "你的修改建议未被采纳"
            else -> "版主修改了你的帖子"
        }
        "level" -> "你已升级到 L${data["level"]}"
        "lottery" -> when (data["result"]) {
            "won" -> "你中奖了：${data["prize"]}"
            "lost" -> "抽奖已开奖，你未中奖"
            "drawn" -> "你发起的抽奖已开奖"
            else -> "抽奖已取消"
        }
        "badge" -> "获得徽章「${data["name"]}」"
        "sponsor" -> when (data["action"]) {
            "pending" -> "$who 登记了赞助"
            "confirmed" -> "你的赞助已确认，衷心感谢你的支持"
            else -> "未查到你登记的赞助"
        }
        else -> "你有新的通知"
    }
}

/** The words themselves, under what happened. */
fun Notification.quote(): String = when (type) {
    "boost" -> data["body"] ?: excerpt
    "moderation", "sponsor" -> data["reason"].orEmpty().ifEmpty { excerpt }
    "level", "badge" -> ""
    else -> excerpt
}
