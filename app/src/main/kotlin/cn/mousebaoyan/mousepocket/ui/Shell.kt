package cn.mousebaoyan.mousepocket.ui

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.Version
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.ForumPage
import cn.mousebaoyan.mousepocket.forum.MergePage
import cn.mousebaoyan.mousepocket.forum.PreviewPage
import cn.mousebaoyan.mousepocket.forum.ThreadPage
import cn.mousebaoyan.mousepocket.forum.ThreadsPage
import cn.mousebaoyan.mousepocket.forum.WritePage
import cn.mousebaoyan.mousepocket.inbox.InboxPage
import cn.mousebaoyan.mousepocket.library.LibraryPage
import cn.mousebaoyan.mousepocket.library.ReadPage
import cn.mousebaoyan.mousepocket.login.JoinPage
import cn.mousebaoyan.mousepocket.login.LoginSheet
import cn.mousebaoyan.mousepocket.manage.DutiesPage
import cn.mousebaoyan.mousepocket.me.BadgesPage
import cn.mousebaoyan.mousepocket.me.CoinsPage
import cn.mousebaoyan.mousepocket.me.DraftsPage
import cn.mousebaoyan.mousepocket.me.FollowsPage
import cn.mousebaoyan.mousepocket.me.MePage
import cn.mousebaoyan.mousepocket.me.RelationsPage
import cn.mousebaoyan.mousepocket.me.SettingsPage
import cn.mousebaoyan.mousepocket.me.UserPage
import cn.mousebaoyan.mousepocket.plan.applied
import cn.mousebaoyan.mousepocket.plan.goApply
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.AskToNotify
import cn.mousebaoyan.mousepocket.remind.GuideSheet
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.remind.Notices
import cn.mousebaoyan.mousepocket.schools.CollegeScreen
import cn.mousebaoyan.mousepocket.schools.ProgramPage
import cn.mousebaoyan.mousepocket.schools.RequestsPage
import cn.mousebaoyan.mousepocket.schools.SchoolPage
import cn.mousebaoyan.mousepocket.schools.SchoolsPage
import cn.mousebaoyan.mousepocket.schools.SnapshotPage
import cn.mousebaoyan.mousepocket.search.SearchPage
import cn.mousebaoyan.mousepocket.today.TodayPage
import cn.mousebaoyan.mousepocket.today.Welcome
import cn.mousebaoyan.mousepocket.update.NewsSheet
import cn.mousebaoyan.mousepocket.update.Update
import cn.mousebaoyan.mousepocket.update.UpdateSheet
import cn.mousebaoyan.mousepocket.web.WebPage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** The frame every page is in: the four at the bottom, what is said in passing, signing in. */
@Composable
fun Shell(arrivals: Channel<Intent>) {
    val context = LocalContext.current
    val pocket = context.pocket
    val signIn = pocket.signIn
    val tab = rememberSaveable { mutableStateOf(Tab.TODAY) }
    // Nothing that someone had open or half written is there for whoever comes after them.
    val navigator = key(signIn.left) { rememberNavigator(tab) }
    val snackbar = remember { SnackbarHostState() }
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        // What is said next doesn't wait for what was said before.
        pocket.said.collectLatest {
            val answer = snackbar.showSnackbar(it.words, it.action, duration = if (it.action == null) SnackbarDuration.Short else SnackbarDuration.Long)
            if (answer == SnackbarResult.ActionPerformed) it.act()
        }
    }
    var shared by key(signIn.left) { rememberSaveable { mutableStateOf<String?>(null) } }
    LaunchedEffect(navigator) {
        // Who is signed in is known only once it is read, and what was opened may take an account.
        signIn.know(pocket.store.get(Keys.me)?.value?.id)
        for (intent in arrivals) {
            intent.origin?.let { pocket.usage.count("from.$it") }
            // 鼠洞 counts how many of its mails lead someone on (its docs/design.md §8.6).
            intent.data?.takeIf { it.isHierarchical }?.getQueryParameter("m")?.let { mail -> pocket.scope.launch { pocket.forum.write("POST", "/mail/clicks", json("mail" to mail)) } }
            navigator.receive(intent, signIn) { shared = it }
            val to = navigator.here
            if (intent.data?.fragment == Notices.APPLY && to is Screen.Program) context.goApply(to.id)
        }
    }
    LaunchedEffect(Unit) { context.offerShortcuts() }
    // What someone came to the app for: the page they left it on, or the one a link or a notification has opened by then.
    LaunchedEffect(navigator) {
        pocket.context.visible.collectLatest {
            delay(1000)
            if (it) pocket.usage.count("page.${navigator.here.kind}")
        }
    }

    CompositionLocalProvider(LocalNavigator provides navigator, LocalContentColor provides colors.ink, LocalPassing provides snackbar) {
        Surface(Modifier.fillMaxSize(), color = colors.paper, contentColor = colors.ink) {
            if (!choices.welcomed) return@Surface Welcome()
            Box {
                // By a number, as [navigator] is: what pages save is found again by the keys around them, which have to be the same in a new process.
                key(signIn.left) { PageStack(navigator, pages) }
                Passing(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 64.dp))
            }
            if (signIn.waiting != null && !signIn.signedIn) LoginSheet { if (!signIn.signedIn) signIn.waiting = null }
            shared?.let { Shared(it) { shared = null } }
            key(signIn.left) { Besides() }
        }
    }
}

/** What comes up over any page: how applying went, whether to remind, what an update brought. */
@Composable
private fun Besides() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val plan by pocket.plans.plan.collectAsStateWithLifecycle()
    var back by remember { mutableStateOf<Planned?>(null) }
    val navigator = LocalNavigator.current
    val follows by pocket.schools.follows.collectAsStateWithLifecycle()
    val asking by pocket.asking.collectAsStateWithLifecycle()
    val guide by pocket.guide.collectAsStateWithLifecycle()
    var news by remember { mutableStateOf(emptyList<Version>()) }
    val update by pocket.updates.state.collectAsStateWithLifecycle()
    var offered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { news = pocket.updates.news() }
    // Where nobody is in the middle of anything.
    val idle = navigator.here == navigator.tab.root
    LaunchedEffect(update, idle) { if (idle && pocket.updates.offers(update)) offered = true }
    LifecycleResumeEffect(Unit) {
        // Kept on the way out to the form, so in front again with it is coming back from there.
        val looking = pocket.scope.launch {
            val left = pocket.store.get(Keys.applying)?.value ?: return@launch
            pocket.store.remove(Keys.applying)
            if ((pocket.plans.of(left.program.id)?.stage ?: Stage.WANT) == Stage.WANT) back = left
        }
        onPauseOrDispose { looking.cancel() }
    }
    back?.let { left ->
        Ask("是否已完成${left.program.school.name}的报名？", "已报名", { back = null; pocket.applied(left.program) }, { back = null }, "标为已报名后，截止提醒将停止，改为提醒后续活动", no = "尚未报名")
    }
    // Whether to notify is asked once there is something to tell of: right after what brings it, and for a plan or
    // colleges followed on the sites before, where nobody is in the middle of anything.
    val about = asking ?: when {
        navigator.here != navigator.tab.root -> null
        plan.any { it.stage == Stage.WANT } -> Kind.DEADLINE
        follows.isNotEmpty() -> Kind.COLLEGE
        else -> null
    }
    if (about != null && choices.notify == null) {
        if (!pocket.notices.allowed) AskToNotify(about)
        // The phone lets them through already: nothing to ask, only what else may hold them back to show.
        else LaunchedEffect(Unit) {
            pocket.choices.change { copy(notify = true) }
            pocket.guide.value = true
        }
    }
    if (guide) GuideSheet { pocket.guide.value = false }
    if (pocket.updates.tooOld) UpdateSheet(update, null)
    else if (news.isNotEmpty()) NewsSheet(news) { news = emptyList() }
    else if (offered && idle && update !is Update.None) UpdateSheet(update) {
        offered = false
        pocket.updates.putOff()
    }
}

private val pages: (Screen) -> NavEntry<Screen> = entryProvider {
    entry<Screen.Today>({ Tab.TODAY.name }) { TodayPage() }
    entry<Screen.Forum>({ Tab.FORUM.name }) { ForumPage() }
    entry<Screen.Schools>({ Tab.SCHOOLS.name }) { SchoolsPage() }
    entry<Screen.Me>({ Tab.ME.name }) { MePage() }
    entry<Screen.Thread>({ it.page }) { ThreadPage(it) }
    entry<Screen.Threads> { ThreadsPage(it) }
    entry<Screen.Merge> { MergePage(it) }
    entry<Screen.Duties> { DutiesPage() }
    entry<Screen.School> { SchoolPage(it) }
    entry<Screen.College> { CollegeScreen(it) }
    entry<Screen.Program>({ it.page }) { ProgramPage(it) }
    entry<Screen.User>({ it.page }) { key(it.asked) { UserPage(it.id, it.part) } }
    entry<Screen.Search>(metadata = mapOf(FADES to true)) { SearchPage(it) }
    entry<Screen.Write> { WritePage(it) }
    entry<Screen.Preview> { PreviewPage(it) }
    entry<Screen.Inbox> { InboxPage() }
    entry<Screen.Drafts> { DraftsPage() }
    entry<Screen.Follows> { FollowsPage() }
    entry<Screen.Relations> { RelationsPage(it.id, it.first) }
    entry<Screen.Settings> { SettingsPage(it.page) }
    entry<Screen.Images>(metadata = mapOf(WHOLE to true, FADES to true)) { ImagesPage(it) }
    entry<Screen.Library> { LibraryPage(it) }
    entry<Screen.Read> { ReadPage(it) }
    entry<Screen.Join> { JoinPage() }
    entry<Screen.Badges> { BadgesPage(it.id) }
    entry<Screen.Coins> { CoinsPage() }
    entry<Screen.Requests> { RequestsPage(it) }
    entry<Screen.Snapshot> { SnapshotPage(it.id) }
    entry<Screen.Web> { WebPage(it.url) }
}

/** The four at the bottom. */
@Composable
fun TabBar(navigator: Navigator) {
    Row(Modifier.fillMaxWidth().background(colors.card).navigationBarsPadding().padding(horizontal = 8.dp), Arrangement.SpaceAround) {
        for (tab in Tab.entries) TabItem(tab, tab == navigator.tab, Modifier.weight(1f))
    }
}

/** One of the four, at the bottom or down the side. */
@Composable
fun TabItem(tab: Tab, on: Boolean, modifier: Modifier = Modifier) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val color = if (on) colors.ink else colors.soft
    // The ground under the one that is open grows from its middle.
    val wide by animateFloatAsState(if (on) 1f else 0f, spring(0.8f, 500f), label = "wide")
    val wash = colors.apricot
    Box(modifier.heightIn(min = 66.dp).clickable(shows = false, role = Role.Tab) { navigator.pick(tab) }.semantics { selected = on }, Alignment.Center) {
        Column(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            val fill = if (on) colors.apricot else null
            val icon = remember(on, color, fill) {
                when (tab) {
                    Tab.TODAY -> Icons.today(fill, color)
                    Tab.FORUM -> Icons.forum(fill, color)
                    Tab.SCHOOLS -> Icons.schools(fill, color)
                    Tab.ME -> Icons.me(fill, color)
                }
            }
            Box(
                Modifier.size(58.dp, 32.dp).drawBehind {
                    val half = size.width / 2 * wide
                    drawRoundRect(wash.copy(alpha = 0.4f * wide.coerceIn(0f, 1f)), Offset(size.width / 2 - half, 0f), Size(half * 2, size.height), CornerRadius(size.height / 2))
                }, Alignment.Center,
            ) {
                Image(rememberVectorPainter(icon), null, Modifier.size(25.dp))
                // 今天 has the bell itself.
                if (tab == Tab.TODAY && !on) Unread(Modifier.align(Alignment.TopStart).offset(x = 36.dp, y = (-3).dp))
            }
            Words(tab.label, style = Type.tiny, color = color, weight = if (on) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}

/** How many messages wait: in a circle for one figure, which grows to the right for more; they stand in its middle, however narrow a 1 is. */
@Composable
private fun Unread(modifier: Modifier) {
    val unread by LocalContext.current.pocket.messages.unread.collectAsStateWithLifecycle()
    if (unread > 0) Words(
        if (unread > 99) "99+" else "$unread",
        modifier.background(colors.sun, CircleShape).layout { figures, constraints ->
            val placed = figures.measure(constraints)
            val high = maxOf(placed.height, 16.dp.roundToPx())
            val wide = maxOf(placed.width + 8.dp.roundToPx(), high)
            layout(wide, high) { placed.place((wide - placed.width) / 2, (high - placed.height) / 2) }
        }.semantics { contentDescription = "$unread 条未读消息" },
        Type.tiny.copy(fontSize = 11.sp), Color(0xFF1F2A28), weight = FontWeight.SemiBold,
    )
}
