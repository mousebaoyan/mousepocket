package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.Narrowings
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.TagCount
import cn.mousebaoyan.mousepocket.data.FREQUENT
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.MOST_TAGS
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Filters
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.PeriodChips
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Refresh
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.rememberToday
import java.time.LocalDate

/** What to look at; those marked so are one's own. */
enum class View(val key: String, val label: String, val mine: Boolean = false) {
    LATEST("latest", "最新"),
    HOT("hot", "热门"),
    CREATED("created", "最新发布"),
    UNREAD("unread", "未读", mine = true),
    UNSOLVED("unsolved", "待解答"),
    UNANSWERED("unanswered", "暂无回复"),
    UNVOTED("unvoted", "待投票", mine = true),
}

/** What someone has narrowed a list of threads to. */
data class Narrowed(val view: View = View.LATEST, val board: String? = null, val tags: List<String> = emptyList(), val period: Period = Period.ALL) : java.io.Serializable {
    /** Those of the [list] that are left. */
    fun of(list: ThreadQuery, today: LocalDate) = ThreadQuery(if (view == View.LATEST) list.view else view.key, list.board ?: board, list.tags + tags, period.on(today))

    fun turned(tag: String) = copy(tags = if (tag in tags) tags - tag else tags + tag)
}

/** Whether a list is of whatever there is, for someone to choose what to look at. */
private val ThreadQuery.ofAll get() = view == View.LATEST.key

/** The tags the threads of a list can be told apart by, but for those it has [chosen]. */
private fun Narrowings.telling(chosen: List<String>) = if (chosen.size >= MOST_TAGS) emptyList() else tags.filter { it.count < total && it.name !in chosen }

/** What the threads of a query can be narrowed to, how many they are once that is [known], and the fetching of it. */
class Further(val narrowings: Narrowings?, val known: Boolean, val refresh: Refresh)

@Composable
fun rememberFurther(query: ThreadQuery): Further {
    val pocket = LocalContext.current.pocket
    val refresh = rememberRefresh(query) { pocket.threads.refreshNarrowings(query) }
    val kept by rememberKept(Keys.narrowings(query))
    // What the query before could be stands in until this is known, for nothing to jump; but not for good, as the numbers are others.
    var before by remember { mutableStateOf<Narrowings?>(null) }
    LaunchedEffect(kept) { kept?.let { before = it.value } }
    return Further(kept?.value ?: before.takeIf { refresh.error == null }, kept != null, refresh)
}

/** What a list is narrowed to, each let go of with a tap; and what [more] there is to narrow it to. */
@Composable
fun NarrowedTo(narrowed: Narrowed, more: List<TagCount> = emptyList(), onChange: (Narrowed) -> Unit) {
    val boards by rememberKept(Keys.boards)
    val year = rememberToday().year
    Filters {
        if (narrowed.view != View.LATEST) Chip(narrowed.view.label, true, { onChange(narrowed.copy(view = View.LATEST)) }, icon = Icons.Close)
        if (!narrowed.period.isAll) Chip(narrowed.period.label(year), true, { onChange(narrowed.copy(period = Period.ALL)) }, icon = Icons.Close)
        narrowed.board?.let { slug -> Chip(boards?.value?.find { it.slug == slug }?.name ?: slug, true, { onChange(narrowed.copy(board = null)) }, icon = Icons.Close) }
        for (tag in narrowed.tags) Chip("#$tag", true, { onChange(narrowed.turned(tag)) }, icon = Icons.Close)
        for (tag in more) Chip("${tag.name} ${tag.count}", false, { onChange(narrowed.turned(tag.name)) })
    }
}

/** The same over the threads of a [query], with a few of the tags [further] to narrow it to at once. Nothing is said when they can't be had: the list itself says why. */
@Composable
fun NarrowRow(query: ThreadQuery, narrowed: Narrowed, further: Further, onChange: (Narrowed) -> Unit) {
    val more = further.narrowings?.telling(query.tags).orEmpty().take(FEW)
    // The list may be there before them.
    AnimatedVisibility(narrowed != Narrowed() || more.isNotEmpty()) { NarrowedTo(narrowed, more, onChange) }
}

private const val FEW = 12

/** All that a list can be narrowed to, at once behind the sheet. [boards] are left out where the page has them side by side. */
@Composable
fun NarrowSheet(
    list: ThreadQuery, narrowed: Narrowed, onClose: () -> Unit, boards: Boolean = true, further: Further = rememberFurther(narrowed.of(list, rememberToday())),
    onChange: (Narrowed) -> Unit,
) {
    val signIn = rememberSignIn()
    val query = narrowed.of(list, rememberToday())
    val found = further.narrowings
    val typed = rememberTextFieldState()
    val words = typed.text.toString().trim()
    val called = rememberKept(Keys.tags).value?.value.orEmpty().filter { it.goesBy(words) }.mapTo(mutableSetOf()) { it.name }
    // While a tag is typed, what is found has the little room above the keyboard.
    val whole = words.isEmpty()
    Sheet(onClose, "筛选", foot = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (narrowed != Narrowed()) TextAction("清除筛选", { onChange(Narrowed()) }, color = colors.soft)
            Pill(if (found != null && further.known) "查看 ${found.total} 个帖子" else "查看帖子", onClose, Modifier.weight(1f), wide = true)
        }
    }) {
        // The sheet's own, as it is a window by itself.
        val keyboard = LocalSoftwareKeyboardController.current
        Column(Modifier.padding(horizontal = 22.dp)) {
            if (whole && list.ofAll) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (view in View.entries) Chip(view.label, view == narrowed.view, {
                    val then = narrowed.copy(view = view)
                    if (view.mine) signIn.then { onChange(then) } else onChange(then)
                })
            }
            // Those are the ones asked lately as it is.
            if (whole && list.view != FREQUENT) {
                Heading("时间")
                PeriodChips(narrowed.period) { onChange(narrowed.copy(period = it)) }
            }
            if (found == null) return@Column Unfetched(further.refresh)
            if (whole && boards && list.board == null && list.view != FREQUENT && (found.boards.size > 1 || narrowed.board != null)) {
                Heading("版块")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (board in found.boards) Chip("${board.name} ${board.count}", board.slug == narrowed.board, { onChange(narrowed.copy(board = board.slug.takeIf { it != narrowed.board })) })
                }
            }
            val tags = found.telling(query.tags)
            if (tags.isEmpty() && narrowed.tags.isEmpty()) return@Column
            Heading("标签", note = "可多选")
            if (tags.size > MANY || !whole) Field(typed, "搜索标签：学校、方向、话题", Modifier.fillMaxWidth())
            if (narrowed.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (tag in narrowed.tags) Chip(tag, true, { onChange(narrowed.turned(tag)) }) }
            for ((kind, label) in listOf("topic" to "话题", "school" to "院校", "major" to "方向")) {
                val some = tags.filter { it.kind == kind && (it.name in called || it.name.contains(words, ignoreCase = true)) }
                if (some.isNotEmpty()) Tags(label, some.take(if (whole) SHOWN else MANY)) {
                    typed.clearText()
                    keyboard?.hide()
                    onChange(narrowed.turned(it))
                }
            }
        }
    }
}

/** Tags of a kind before one is searched for, and how many are found at a glance. */
private const val SHOWN = 18
private const val MANY = 40

@Composable
private fun Tags(kind: String, tags: List<TagCount>, onPick: (String) -> Unit) {
    Heading(kind)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (tag in tags) Chip("${tag.name} ${tag.count}", false, { onPick(tag.name) }) }
}
