package cn.mousebaoyan.mousepocket.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.core.net.toUri
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.MainActivity
import cn.mousebaoyan.mousepocket.core.Thread
import cn.mousebaoyan.mousepocket.data.FREQUENT
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Notices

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

/** Has another app give something back, such as pictures: false, having said so, where there is none for it. */
fun <I> ActivityResultLauncher<I>.ask(context: Context, input: I): Boolean = try {
    launch(input)
    true
} catch (_: ActivityNotFoundException) {
    context.pocket.say("未找到可用的应用")
    false
}
