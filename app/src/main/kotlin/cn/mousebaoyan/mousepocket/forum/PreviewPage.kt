package cn.mousebaoyan.mousepocket.forum

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.BoardRef
import cn.mousebaoyan.mousepocket.core.Draft
import cn.mousebaoyan.mousepocket.core.Lottery
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Poll
import cn.mousebaoyan.mousepocket.core.PollOption
import cn.mousebaoyan.mousepocket.core.Prize
import cn.mousebaoyan.mousepocket.core.ThreadDetail
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Foot
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A new post as it will stand in the forum. Its author looks it over here, and only from here does it go out (docs/experience.md §8.2). */
@Composable
fun PreviewPage(screen: Screen.Preview) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val now = rememberNow()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val signIn = rememberSignIn()
    val paper = rememberPaper(Papers.nameOf(null), ::NewPaper)
    var looked by remember { mutableStateOf<Proof?>(null) }
    // Anew once what another device wrote was taken in, for that to be looked over as well.
    val refresh = rememberRefresh(paper.filled) {
        snapshotFlow { paper.ready }.first { it }
        val author = pocket.account.me.value
        if (author == null || paper.isBlank) return@rememberRefresh
        val filled = paper.filled
        val sent = paper.toSend(screen.board.slug, screen.tags)
        val blocks = bodyOf(pocket.threads.preview(sent.getValue("content").jsonObject.getValue("markdown").jsonPrimitive.content))
        looked = Proof(filled, paper.rest.asThread(sent.getValue("title").jsonPrimitive.content, screen.board, screen.tags, author), blocks)
    }
    // Not what it was before that came in; once published it stays while the page goes.
    val shown = looked?.takeIf { it.filled == paper.filled || paper.isBlank }
    val anonymous = paper.rest.author_anonymous && paper.rest.kind != "lottery"
    Column(Modifier.fillMaxSize()) {
        TopBar("预览")
        CompositionLocalProvider(LocalTextScale provides choices.textScale) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) {
                if (shown == null && !signIn.signedIn) Blank("登录后可预览和发布，已写的内容会保留", action = "登录", onAction = { signIn.then {} })
                else if (shown == null) Unfetched(refresh)
                else {
                    val thread = shown.thread
                    ThreadHead(thread.title, thread, now)
                    Byline(thread.author, "刚刚", Modifier.padding(top = 12.dp))
                    BodyView(shown.blocks, Modifier.padding(horizontal = EDGE).padding(top = 11.dp, bottom = 8.dp))
                    thread.poll?.let { PollCard(it, now, places, canVote = false, canClose = false, voting = false, onVote = {}, onClose = {}) }
                    thread.lottery?.let { LotteryCard(it, now, "发布后可以参与", onEnter = {}, onUser = {}, onDetails = null) }
                }
            }
        }
        if (paper.rest.kind == "question") Words("发布后消耗 1 鼠币，余额 ${me?.coins ?: 0}", Modifier.padding(horizontal = EDGE).padding(bottom = 6.dp), Type.tiny, colors.soft)
        Foot {
            Pill("返回修改", { navigator.back() }, Modifier.weight(1f), Look.QUIET, wide = true)
            Pill(
                if (paper.going) "正在发布" else if (anonymous) "匿名发布" else "发布", { signIn.then { paper.publish(screen.board.slug, screen.tags) } },
                Modifier.weight(1f), enabled = shown != null && !paper.isBlank && !refresh.busy && !paper.going, wide = true,
            )
        }
    }
}

/** The paper as it was once [filled], laid out by the forum. */
private class Proof(val filled: Int, val thread: ThreadDetail, val blocks: List<Block>)

/** What it will be once it is there, but for its text. */
private fun Draft.asThread(title: String, board: BoardRef, tags: List<String>, me: Me) = ThreadDetail(
    id = 0, board = board, title = title, tags = tags, url = "",
    // The first anonymous one in a thread is who began it.
    author = if (author_anonymous && kind != "lottery") Writer(display_name = "匿名鼠 1", anonymous = true, number = 1) else Writer(me.id, me.display_name, me.avatar_url, me.role, me.level),
    poll = when (kind) {
        "poll" -> poll.orDefault().let { poll ->
            val options = poll.options.map(String::trim).filter(String::isNotEmpty)
            Poll(
                poll.multiple, poll.max_choices?.takeIf { poll.multiple && it < options.size }, poll.anonymous, closes_at = poll.end(),
                options = options.mapIndexed { i, option -> PollOption(i, label = option, votes = 0.takeIf { poll.results == "always" }) },
            )
        }
        "positioning" -> Poll(preset = "positioning", rows = positioning.orDefault().schools.map(String::trim).filter(String::isNotEmpty))
        else -> null
    },
    lottery = if (kind != "lottery") null else lottery.orDefault().let { lottery ->
        Lottery(lottery.prizes.filter { it.name.isNotBlank() }.map { Prize(it.name.trim(), it.winners) }, lottery.entry, lottery.min_level, lottery.end() ?: now())
    },
)
