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

enum class Theme(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色");

    @Composable
    fun isDark(): Boolean = if (this == SYSTEM) isSystemInDarkTheme() else this == DARK
}

/** How the phone hears of news (docs/reminders.md §4.1). */
enum class Hearing(val label: String, val about: String) {
    LIVE("实时", "有新消息时立即提醒"),
    SOMETIMES("定时", "每隔 15 分钟以上检查一次"),
    NEVER("关闭", "仅在打开鼠兜时更新"),
}

/** The blocks of 今天, which can be turned off and put in another order. */
enum class TodayBlock(val label: String) {
    WEEK("日期条"),
    TODO("待办事项"),
    NEW("最新话题"),
    COLLEGES("关注的学院"),
    ASKED("等待回答"),
    GO_ON("继续阅读"),
}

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
    val wallpaper: Boolean = false,
    val textScale: Float = 1f,
    val byFloor: Boolean = false,
    val hidden: Set<TodayBlock> = emptySet(),
    /** Empty until someone changes it. */
    val order: List<TodayBlock> = emptyList(),
    val hearing: Hearing = Hearing.LIVE,
    /** Emails even of what this phone has shown. */
    val mailToo: Boolean = false,
    /** Whether they want to be told of anything; null until asked, which is once there may be something to tell. */
    val notify: Boolean? = null,
    /** Kinds of reminders turned off in the app. */
    val muted: Set<Kind> = setOf(Kind.DAILY),
    val quietFrom: Int = 23,
    val quietTo: Int = 8,
    val showOnLock: Boolean = false,
    val asAlarmClock: Boolean = false,
    /** When the phone rings where nothing else was chosen for a program. */
    val rings: Rings = Rings(),
    /** How many minutes after a deadline rang and nobody saw to it it rings again; 0 is never. */
    val again: Int = 0,
    /** A deadline rings on until someone looks, and stays when all else in the shade is cleared. */
    val insists: Boolean = false,
    val stays: Boolean = false,
    /** The phone's calendar tells of what the app was kept from telling. */
    val byCalendar: Boolean = false,
    /** A reminder rang long after its time, and how often the live connection was found ended: 今天 says so once. */
    val rangLate: Boolean = false,
    val cutOff: Int = 0,
    /** The notification of the standing connection was swiped away, and whether it was then offered to turn it off for good. */
    val swiped: Boolean = false,
    val offeredHiding: Boolean = false,
    val calendar: Boolean = false,
    /** The account's calendar it goes into; null for the app's own. */
    val calendarId: Long? = null,
    /** When 今天 was last opened, and the time before that its news counts from. */
    val todayAt: Long = 0,
    val todaySince: Long = 0,
    /** Mornings in a row 今天 was opened, the last of them, and whether that led to offering a word each morning. */
    val mornings: Int = 0,
    val morning: Long = 0,
    val offeredDaily: Boolean = false,
    /** The cohort that was asked how it went, once its year was over. */
    val askedAfter: Int? = null,
    /** Programs whose time has come and gone that someone would rather be asked about later, and from when. */
    val putOff: Map<Int, Long> = emptyMap(),
    /** Whether new versions are looked for without being asked. */
    val looksForUpdates: Boolean = true,
    /** Whether the forum's admins may see how the app does on this phone. */
    val tellsUsage: Boolean = true,
    /** The version whose changes were last shown. */
    val seenVersion: Int = 0,
) {
    /** Those who have landed are here to answer. */
    val blocks: List<TodayBlock>
        get() = order.ifEmpty { if (landed) TodayBlock.entries.sortedBy { it != TodayBlock.ASKED } else TodayBlock.entries }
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
