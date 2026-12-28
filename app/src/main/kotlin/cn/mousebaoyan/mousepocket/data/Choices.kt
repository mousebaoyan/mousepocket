package cn.mousebaoyan.mousepocket.data

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.core.content.edit
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Rings
import cn.mousebaoyan.mousepocket.remind.Kind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer

enum class Theme(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色");

    @Composable
    fun isDark(): Boolean = if (this == SYSTEM) isSystemInDarkTheme() else this == DARK
}

/** Whether the phone hears of news while nobody has the app open (docs/reminders.md §4.1). */
enum class Hearing { LIVE, NEVER }

/** What a deadline does that rang and that nobody has seen to yet. */
enum class Unseen(val label: String) { ONCE("仅提醒一次"), AGAIN("每 30 分钟再次提醒"), ON("持续响铃，直到处理") }

/** The blocks of 今天, each of which can be turned off. */
enum class TodayBlock(val label: String) {
    WEEK("日期条"),
    TODO("待办事项"),
    NEW("最新话题"),
    COLLEGES("关注的学院"),
    ASKED("等待回答"),
    GO_ON("继续阅读"),
}

/** So many looks in a row that found the live connection ended, and nobody opened the app meanwhile: that is the phone's doing. */
private const val OFTEN = 3

/** What someone chose on this phone, signed in or not. */
@Serializable
data class Choices(
    val welcomed: Boolean = false,
    /** The cohort they are in; null follows 鼠钟's current one. */
    val cohort: Int? = null,
    /** Done with applying: here to help others. */
    val landed: Boolean = false,
    val directions: Set<String> = emptySet(),
    /** Schools picked before signing in, to follow then. */
    val picked: Set<String> = emptySet(),
    val theme: Theme = Theme.SYSTEM,
    val textScale: Float = 1f,
    val byFloor: Boolean = false,
    /** The emoji used last, for the next time. */
    val emoji: List<String> = emptyList(),
    val hidden: Set<TodayBlock> = emptySet(),
    val hearing: Hearing = Hearing.LIVE,
    /** Whether they want to be told of anything; null until asked, which is once there may be something to tell. */
    val notify: Boolean? = null,
    /** Kinds of reminders turned off in the app. */
    @Serializable(with = KnownKinds::class) val muted: Set<Kind> = emptySet(),
    /** Nothing rings at night but what is about to close. */
    val quiet: Boolean = true,
    val asAlarmClock: Boolean = false,
    /** When the phone rings where nothing else was chosen for a program. */
    val rings: Rings = Rings(),
    val unseen: Unseen = Unseen.ONCE,
    /** A reminder rang long after its time, which 今天 is to say. */
    val rangLate: Boolean = false,
    /** How many looks in a row found the live connection ended, and whether the phone's switches were then offered. */
    val cuts: Int = 0,
    val offeredGuide: Boolean = false,
    /** The notification of the standing connection was swiped away, and whether it was then offered to turn it off for good. */
    val swiped: Boolean = false,
    val offeredHiding: Boolean = false,
    /** The plan is in the phone's calendar as well. */
    val calendar: Boolean = false,
    /** When 今天 was last opened, and the time before that its news counts from. */
    val todayAt: Long = 0,
    val todaySince: Long = 0,
    /** The cohort that was asked how it went, once its year was over. */
    val askedAfter: Int? = null,
    /** Programs whose time has come and gone that someone would rather be asked about later, and from when. */
    val putOff: Map<Int, Long> = emptyMap(),
    /** Whether the forum's admins may see how the app does on this phone. */
    val tellsUsage: Boolean = true,
    /** The version whose changes were last shown. */
    val seenVersion: Int = 0,
) {
    /** Those who have landed are here to answer. */
    val blocks: List<TodayBlock>
        get() = if (landed) TodayBlock.entries.sortedBy { it != TodayBlock.ASKED } else TodayBlock.entries

    /** The phone keeps ending the live connection, which 今天 says once. */
    val cutOften: Boolean get() = cuts >= OFTEN && !offeredGuide

    fun looked(ended: Boolean): Choices = if (ended) copy(cuts = cuts + 1) else countAnew()

    /** The connection stands, or someone opened the app, who may have ended it by swiping the app away. What is yet to be said stays. */
    fun countAnew(): Choices = if (cuts < OFTEN) copy(cuts = 0) else this
}

/** Another version of the app may have had kinds that this one doesn't, which would spoil all that was chosen. */
private object KnownKinds : JsonTransformingSerializer<Set<Kind>>(SetSerializer(serializer<Kind>())) {
    private val names = Kind.entries.map { it.name }
    override fun transformDeserialize(element: JsonElement) = JsonArray(element.jsonArray.filter { it.jsonPrimitive.content in names })
}

class ChoiceStore(context: Context) {
    private val saved = context.getSharedPreferences("choices", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(
        saved.getString("choices", null)?.let { runCatching { ApiJson.decodeFromString<Choices>(it) }.getOrNull() } ?: Choices(),
    )
    val flow: StateFlow<Choices> = state
    val now: Choices get() = state.value

    @Synchronized
    fun change(new: Choices.() -> Choices) {
        state.value = state.value.new()
        saved.edit { putString("choices", ApiJson.encodeToString(Choices.serializer(), state.value)) }
    }
}
