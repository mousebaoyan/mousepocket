package cn.mousebaoyan.mousepocket.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.MainActivity
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.BoardRef
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.data.FREQUENT
import cn.mousebaoyan.mousepocket.me.Circle
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Notices
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.serialization.Serializable

/** One in a post: what the page shows of it, and all of it. */
@Serializable data class Photo(val src: String, val large: String)

/** Every page there is, with what it needs to open. */
@Serializable
sealed interface Screen {
    @Serializable data object Today : Screen
    @Serializable data object Forum : Screen
    @Serializable data object Schools : Screen
    @Serializable data object Me : Screen

    /**
     * [floor] is where to start; [reply] with the keyboard up; [title] and how many [floors] there are where it is
     * known, to be there at once; [pass] the end of a link the bot sent, which opens it to someone signed out.
     */
    @Serializable data class Thread(val id: Int, val floor: Int? = null, val reply: Boolean = false, val title: String = "", val floors: Int = 0, val pass: String? = null) : Screen
    /** [cohort] is the one that was being looked at, where that isn't one's own. */
    @Serializable data class School(val name: String, val cohort: Int? = null) : Screen
    @Serializable data class College(val id: Int, val cohort: Int? = null) : Screen
    /** [brief] is what a list had of it, to be there at once. */
    @Serializable data class Program(val id: Int, val brief: cn.mousebaoyan.mousepocket.core.Program? = null) : Screen
    @Serializable data class User(val id: Int) : Screen
    /** Threads of one view, board or tag, and one's own lists: read, posted, bookmarked. */
    @Serializable data class Threads(val title: String, val view: String = "latest", val board: String? = null, val tag: String? = null) : Screen
    /** Of everything, or only of the threads started [by] someone, called [name]. */
    @Serializable data class Search(val query: String = "", val by: Int? = null, val name: String = "") : Screen
    @Serializable data class Write(
        val tags: List<String> = emptyList(), val title: String = "", val body: String = "", val board: String? = null, val kind: String = "question", val images: List<String> = emptyList(),
    ) : Screen {
        /** Brings nothing of its own to what was half written before. */
        val blank get() = tags.isEmpty() && title.isEmpty() && body.isEmpty() && images.isEmpty()
    }
    /** What is being written, as it will stand in [board] with these [tags]. */
    @Serializable data class Preview(val board: BoardRef, val tags: List<String>) : Screen
    @Serializable data object Inbox : Screen
    @Serializable data object Drafts : Screen
    @Serializable data object Follows : Screen
    /** Whom someone follows and endorses, and who does them; [first] is the list to open at. */
    @Serializable data class Relations(val id: Int, val first: Circle = Circle.FOLLOWING) : Screen
    @Serializable data class Settings(val page: String? = null) : Screen
    @Serializable data class Images(val photos: List<Photo>, val at: Int) : Screen
    /** 保研资料 at one of its tabs; [question] is the one to open among 常见问题, by its address. */
    @Serializable data class Library(val shelf: Shelf = Shelf.STORIES, val question: String? = null) : Screen

    /** Something on the main site to read, by its address there; [at] is the slide that was asked for: xingkong-5. */
    @Serializable data class Read(val path: String, val at: String? = null) : Screen
    @Serializable data object Join : Screen

    /** [id] is the one to open. */
    @Serializable data class Badges(val id: Int? = null) : Screen

    @Serializable data object Coins : Screen

    /** Asking 鼠钟 to watch a college, of [school] and with [site] where that is known. */
    @Serializable data class Requests(val school: String = "", val site: String = "") : Screen

    /** A notice as 鼠钟 found it. */
    @Serializable data class Snapshot(val id: Int) : Screen

    /** A page of the sites' own, for an address the app has no page for. */
    @Serializable data class Web(val url: String) : Screen
}

/** What tells pages apart, whatever a list knew of what they show. */
val Screen.page: Any get() = when (this) {
    is Screen.Thread -> "thread $id $floor"
    is Screen.Program -> "program $id"
    else -> this
}

/** What kind of page it is, by its name in the tally of what is used (鼠洞's app/routes/admin/stats-app.tsx has them in words). */
val Screen.kind: String get() = when (this) {
    Screen.Today -> "today"
    Screen.Forum -> "forum"
    Screen.Schools -> "schools"
    Screen.Me -> "me"
    is Screen.Thread -> "thread"
    is Screen.School -> "school"
    is Screen.College -> "college"
    is Screen.Program -> "program"
    is Screen.User -> "user"
    is Screen.Threads -> "threads"
    is Screen.Search -> "search"
    is Screen.Write -> "write"
    is Screen.Preview -> "preview"
    Screen.Inbox -> "inbox"
    Screen.Drafts -> "drafts"
    Screen.Follows -> "follows"
    is Screen.Relations -> "relations"
    is Screen.Settings -> "settings"
    is Screen.Images -> "images"
    is Screen.Library -> "library"
    is Screen.Read -> "read"
    Screen.Join -> "join"
    is Screen.Badges -> "badges"
    Screen.Coins -> "coins"
    is Screen.Requests -> "requests"
    is Screen.Snapshot -> "snapshot"
    is Screen.Web -> "web"
}

fun Thread.screen(floor: Int? = null, reply: Boolean = false) = Screen.Thread(id, floor, reply, title, floor_count)

enum class Shelf(val label: String) { STORIES("经验"), TALKS("直播"), TOOLS("资源"), CALENDAR("日历"), QUESTIONS("问答") }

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
    private val stacks: Map<Tab, SnapshotStateList<Screen>>, private val tabState: MutableState<Tab>,
    /** The tab already open, picked once more: back to its top, or once there, fetched anew. */
    val again: MutableSharedFlow<Tab> = MutableSharedFlow(extraBufferCapacity = 1), private val beside: Boolean = false,
    /** Told of each page someone goes to, and from which they do. */
    private val onOpen: (from: Screen, to: Screen) -> Unit = { _, _ -> },
) {
    var tab by tabState
        private set

    fun besideWhatItOpens() = Navigator(stacks, tabState, again, beside = true, onOpen)

    val stack get() = stacks.getValue(tab)
    fun stackOf(tab: Tab) = stacks.getValue(tab)
    val here get() = stack.last()

    fun open(screen: Screen) {
        if (here.page == screen.page) return
        onOpen(here, screen)
        if (beside && stack.size > 1) stack.removeRange(1, stack.size)
        // One further down comes up, rather than being there twice.
        else stack.indexOfLast { it.page == screen.page }.takeIf { it > 0 }?.let(stack::removeAt)
        stack.add(screen)
    }

    /** In place of this one, as a merged thread's is by the one it went to. */
    fun replace(screen: Screen) {
        stack[stack.size - 1] = screen
    }

    /** What was being written is a thread now, which takes the place of its page and of its preview. */
    fun published(thread: Screen.Thread) {
        stack.removeRange(stack.indexOfLast { it is Screen.Write }, stack.size)
        stack.add(thread)
    }

    fun pick(to: Tab) {
        when {
            to != tab -> {
                onOpen(here, stackOf(to).last())
                tab = to
            }
            stack.size > 1 -> stack.removeRange(1, stack.size)
            else -> again.tryEmit(tab)
        }
    }

    /** False at the very bottom, where back leaves the app. */
    fun back(): Boolean {
        if (stack.size > 1) stack.removeAt(stack.size - 1)
        else if (tab != Tab.TODAY) tab = Tab.TODAY
        else return false
        return true
    }

    /** From a notification or a link: over the tab it belongs to, so back stays in the app. */
    fun arrive(screen: Screen) {
        val home = when (screen) {
            is Screen.School, is Screen.College, is Screen.Program, is Screen.Requests, is Screen.Snapshot, Screen.Schools -> Tab.SCHOOLS
            is Screen.Settings, is Screen.Library, is Screen.Read, is Screen.Badges, Screen.Coins, Screen.Join, Screen.Drafts, Screen.Follows, is Screen.Relations, Screen.Me -> Tab.ME
            Screen.Forum -> Tab.FORUM
            else -> Tab.TODAY
        }
        tab = home
        if (stack.size > 1) stack.removeRange(1, stack.size)
        if (screen != home.root) stack.add(screen)
    }
}

private fun MutableList<*>.removeRange(from: Int, to: Int) = subList(from, to).clear()

/** A tab's pages, as the phone keeps them once it has ended the app to free memory. */
private val PAGES = Saver<SnapshotStateList<Screen>, String>(
    save = { ApiJson.encodeToString(it.toList()) },
    restore = { ApiJson.decodeFromString<List<Screen>>(it).toMutableStateList() },
)

@Composable
fun rememberNavigator(tab: MutableState<Tab>): Navigator {
    val stacks = Tab.entries.associateWith { key(it) { rememberSaveable(saver = PAGES) { mutableStateListOf(it.root) } } }
    val usage = LocalContext.current.pocket.usage
    return remember { Navigator(stacks, tab) { from, to -> usage.count("page.${to.kind}", "way.${from.kind}.${to.kind}") } }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }

private val FORUM: Uri = BuildConfig.FORUM.toUri()
private val CLOCK: Uri = BuildConfig.CLOCK.toUri()
private val HOME: Uri = BuildConfig.HOME.toUri()

private infix fun Uri.isAt(site: Uri) = authority == site.authority

/** The end of a link the bot sent in a group (鼠洞's docs/design.md §8.10). */
private val PASS = Regex("[a-z0-9]{8}")

private val SHELVES = mapOf("experiences" to Shelf.STORIES, "resources" to Shelf.TOOLS, "talks" to Shelf.TALKS)

/** The app's own page for an address of the group's sites; their page for one it has none for; null elsewhere. */
fun screenFor(address: String): Screen? {
    val url = address.toUri()
    val path = url.pathSegments
    val id = path.getOrNull(1)?.toIntOrNull()
    return when {
        address == Notices.TODAY -> Screen.Today
        url isAt FORUM -> when (path.firstOrNull()) {
            "t" if (id != null && (path.size == 2 || path.size == 3 && PASS.matches(path[2]))) ->
                Screen.Thread(id, url.getQueryParameter("floor")?.toIntOrNull(), pass = path.getOrNull(2))
            "b" if (path.size == 2) -> Screen.Threads(path[1], board = path[1])
            "u" if (id != null) -> Screen.User(id)
            "notifications" -> Screen.Inbox
            "drafts" -> Screen.Drafts
            "badges" -> Screen.Badges(id)
            "coins" -> Screen.Coins
            "frequent" -> Screen.Threads("高频问题", view = FREQUENT, tag = url.getQueryParameter("tag"))
            "search" -> Screen.Search(url.getQueryParameter("q").orEmpty())
            "login", "settings" -> Screen.Settings()
            null -> url.getQueryParameter("tag")?.let { Screen.Threads(it, tag = it) } ?: Screen.Forum
            else -> Screen.Web(address)
        }
        url isAt CLOCK -> when (path.firstOrNull()) {
            "programs" if (id != null && path.size == 2) -> Screen.Program(id)
            "colleges" -> if (id != null) Screen.College(id) else Screen.Schools
            "messages" -> Screen.Inbox
            "requests" -> Screen.Requests()
            "snapshots" if (id != null) -> Screen.Snapshot(id)
            null -> Screen.Schools
            else -> Screen.Web(address)
        }
        url isAt HOME -> when (val part = path.firstOrNull()) {
            null -> Screen.Library(Shelf.CALENDAR)
            in SHELVES if (path.size == 2) -> Screen.Read("/$part/${path[1]}/", url.fragment)
            in SHELVES -> Screen.Library(SHELVES.getValue(part))
            "faq" -> Screen.Library(Shelf.QUESTIONS, url.fragment?.let { "/faq/#$it" })
            "join" -> Screen.Join
            else -> Screen.Web(address)
        }
        else -> null
    }
}

/** Opens the app at an address of the sites', from outside its pages. */
fun Context.arrive(address: String) =
    startActivity(Intent(Intent.ACTION_VIEW, address.toUri(), this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

/** Opens an address wherever it belongs: here, or in the browser. One without a site is the main site's. */
fun Navigator.openLink(context: Context, address: String) {
    val screen = screenFor(siteUrl(BuildConfig.HOME, address))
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
