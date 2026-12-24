package cn.mousebaoyan.mousepocket.core

// 消息: the forum's notifications and 鼠钟's messages in one list, a thread's together in one line.

enum class InboxFilter(val label: String) { ALL("全部"), ME("与我相关"), CLOCK("院校"), OTHER("其他") }

private val ABOUT_ME = setOf("mention", "reply", "thread_reply", "solved")

/** Meant for this person alone: someone who speaks to them, or a prize they won. */
private val Notification.forMe get() = type in ABOUT_ME || type == "lottery" && data["result"] == "won"

sealed interface Entry {
    val key: String
    val at: Long
    val unread: Boolean
    fun fits(filter: InboxFilter): Boolean

    data class OfThread(val items: List<Notification>) : Entry {
        /** The one that matters most: someone who wants an answer before someone who liked it. */
        val first = items.minWith(compareBy({ !it.forMe }, { -it.created_at }))
        /** Where to open it: the earliest floor of these, so none is skipped. */
        val floor = items.mapNotNull { it.post?.floor }.minOrNull()
        override val key = "n${items.first().id}"
        override val at = items.maxOf { it.created_at }
        override val unread = items.any { !it.read }
        override fun fits(filter: InboxFilter) = when (filter) {
            InboxFilter.ALL -> true
            InboxFilter.ME -> first.forMe
            InboxFilter.CLOCK -> false
            InboxFilter.OTHER -> !first.forMe
        }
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
    // What was read stays apart from what is new in the same thread.
    val threads = notifications
        .groupBy { n -> n.thread?.let { it.id to n.read } ?: n.id }
        .map { Entry.OfThread(it.value) }
    return (threads + messages.map { Entry.OfClock(it, it.programs.singleOrNull()?.let(programs::get)) }).sortedByDescending { it.at }
}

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
        "badge" -> "你获得了徽章「${data["name"]}」"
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
