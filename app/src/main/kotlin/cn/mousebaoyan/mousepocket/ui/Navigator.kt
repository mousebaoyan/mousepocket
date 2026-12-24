package cn.mousebaoyan.mousepocket.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.net.toUri
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.MainActivity
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Notices
import kotlinx.serialization.Serializable

/** One in a post: what the page shows of it, and all of it. */
@Serializable data class Photo(val src: String, val large: String)

/** Every page there is, with what it needs to open. */
@Serializable
sealed interface Screen : NavKey {
    @Serializable data object Today : Screen
    @Serializable data object Forum : Screen
    @Serializable data object Schools : Screen
    @Serializable data object Me : Screen

    /** [floor] is where to start; [reply] with the keyboard up; [title] where it is known, to be there at once. */
    @Serializable data class Thread(val id: Int, val floor: Int? = null, val reply: Boolean = false, val title: String = "") : Screen
    /** [cohort] is the one that was being looked at, where that isn't one's own. */
    @Serializable data class School(val name: String, val cohort: Int? = null) : Screen
    @Serializable data class College(val id: Int, val cohort: Int? = null) : Screen
    /** [brief] is what a list had of it, to be there at once. */
    @Serializable data class Program(val id: Int, val brief: cn.mousebaoyan.mousepocket.core.Program? = null) : Screen
    @Serializable data class User(val id: Int) : Screen
    /** Threads of one view, board or tag, and one's own lists: read, posted, bookmarked. */
    @Serializable data class Threads(val title: String, val view: String = "latest", val board: String? = null, val tag: String? = null) : Screen
    @Serializable data class Search(val query: String = "") : Screen
    @Serializable data class Write(
        val tags: List<String> = emptyList(), val title: String = "", val body: String = "", val board: String? = null, val kind: String = "question", val images: List<String> = emptyList(),
    ) : Screen {
        /** Brings nothing of its own to what was half written before. */
        val blank get() = tags.isEmpty() && title.isEmpty() && body.isEmpty() && images.isEmpty()
    }
    @Serializable data object Inbox : Screen
    @Serializable data object Drafts : Screen
    @Serializable data object Follows : Screen
    @Serializable data object Friends : Screen
    @Serializable data class Settings(val page: String? = null) : Screen
    @Serializable data class Images(val photos: List<Photo>, val at: Int) : Screen
    @Serializable data class Web(val url: String) : Screen
}

enum class Tab(val label: String, val root: Screen) {
    TODAY("今天", Screen.Today),
    FORUM("讨论", Screen.Forum),
    SCHOOLS("院校", Screen.Schools),
    ME("我的", Screen.Me),
}

/**
 * Where someone is: four stacks of pages, one for each of the four at the bottom, each left as it was.
 * [beside] is for a list with what it opens beside it, where the next takes the place of the last.
 */
class Navigator(
    private val stacks: Map<Tab, NavBackStack<NavKey>>, private val tabState: MutableState<Tab>, private val times: MutableIntState = mutableIntStateOf(0), private val beside: Boolean = false,
) {
    var tab by tabState
        private set

    /** Goes up each time the tab already open is picked again: back to its top, or once there, refreshed. */
    var again by times
        private set

    fun besideWhatItOpens() = Navigator(stacks, tabState, times, beside = true)

    val stack get() = stacks.getValue(tab)
    fun stackOf(tab: Tab) = stacks.getValue(tab)
    val here get() = stack.last() as Screen

    fun open(screen: Screen) {
        if (stack.last() == screen) return
        if (beside && stack.size > 1) stack.removeRange(1, stack.size)
        stack.add(screen)
    }

    /** In place of this one, as a merged thread's is by the one it went to. */
    fun replace(screen: Screen) {
        stack[stack.size - 1] = screen
    }

    fun pick(to: Tab) {
        when {
            to != tab -> tab = to
            stack.size > 1 -> stack.removeRange(1, stack.size)
            else -> again++
        }
    }

    /** False at the very bottom, where back leaves the app. */
    fun back(): Boolean {
        if (stack.size > 1) stack.removeAt(stack.size - 1)
        else if (tab != Tab.TODAY) tab = Tab.TODAY
        else return false
        return true
    }

    /** From a notification, a widget or a link: over the tab it belongs to, so back stays in the app. */
    fun arrive(screen: Screen) {
        val home = when (screen) {
            is Screen.School, is Screen.College, is Screen.Program, Screen.Schools -> Tab.SCHOOLS
            is Screen.Settings, Screen.Drafts, Screen.Follows, Screen.Friends, Screen.Me -> Tab.ME
            Screen.Forum -> Tab.FORUM
            else -> Tab.TODAY
        }
        tab = home
        if (stack.size > 1) stack.removeRange(1, stack.size)
        if (screen != home.root) stack.add(screen)
    }
}

private fun MutableList<*>.removeRange(from: Int, to: Int) = subList(from, to).clear()

@Composable
fun rememberNavigator(tab: MutableState<Tab>): Navigator {
    val stacks = Tab.entries.associateWith { key(it) { rememberNavBackStack(it.root) } }
    return remember { Navigator(stacks, tab) }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }

private val FORUM: Uri = BuildConfig.FORUM.toUri()
private val CLOCK: Uri = BuildConfig.CLOCK.toUri()
private val HOME: Uri = BuildConfig.HOME.toUri()

private infix fun Uri.isAt(site: Uri) = authority == site.authority

/** The app's own page for an address of the group's sites; their page for one it has none for; null elsewhere. */
fun screenFor(address: String): Screen? {
    val url = address.toUri()
    val path = url.pathSegments
    val id = path.getOrNull(1)?.toIntOrNull()
    return when {
        address == Notices.TODAY -> Screen.Today
        url isAt FORUM -> when (path.firstOrNull()) {
            "t" if (id != null && path.size == 2) -> Screen.Thread(id, url.getQueryParameter("floor")?.toIntOrNull())
            "b" if (path.size == 2) -> Screen.Threads(path[1], board = path[1])
            "u" if (id != null) -> Screen.User(id)
            "notifications" -> Screen.Inbox
            "drafts" -> Screen.Drafts
            "search" -> Screen.Search(url.getQueryParameter("q").orEmpty())
            "login", "settings" -> Screen.Settings()
            null -> url.getQueryParameter("tag")?.let { Screen.Threads(it, tag = it) } ?: Screen.Forum
            else -> Screen.Web(address)
        }
        url isAt CLOCK -> when (path.firstOrNull()) {
            "programs" if (id != null && path.size == 2) -> Screen.Program(id)
            "colleges" -> if (id != null) Screen.College(id) else Screen.Schools
            "messages" -> Screen.Inbox
            null -> Screen.Schools
            else -> Screen.Web(address)
        }
        url isAt HOME -> Screen.Web(address)
        else -> null
    }
}

/** Opens the app at an address of the sites', from outside its pages. */
fun Context.arrive(address: String) =
    startActivity(Intent(Intent.ACTION_VIEW, address.toUri(), this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

/** Opens an address wherever it belongs: here, or in the browser. */
fun Navigator.openLink(context: Context, address: String) {
    val screen = screenFor(address)
    if (screen != null) open(screen) else context.leaveFor(address)
}

/** To whatever on this phone opens such an address: false, having said so, when nothing does. A number is only put in the dialler. */
fun Context.leaveFor(address: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, address.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    pocket.say("未找到可打开该链接的应用")
    false
}
