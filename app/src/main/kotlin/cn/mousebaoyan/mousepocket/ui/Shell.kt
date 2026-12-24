package cn.mousebaoyan.mousepocket.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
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
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.ForumPage
import cn.mousebaoyan.mousepocket.forum.ThreadPage
import cn.mousebaoyan.mousepocket.forum.ThreadsPage
import cn.mousebaoyan.mousepocket.forum.WritePage
import cn.mousebaoyan.mousepocket.inbox.InboxPage
import cn.mousebaoyan.mousepocket.login.LoginSheet
import cn.mousebaoyan.mousepocket.me.DraftsPage
import cn.mousebaoyan.mousepocket.me.FollowsPage
import cn.mousebaoyan.mousepocket.me.FriendsPage
import cn.mousebaoyan.mousepocket.me.MePage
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
import cn.mousebaoyan.mousepocket.schools.SchoolPage
import cn.mousebaoyan.mousepocket.schools.SchoolsPage
import cn.mousebaoyan.mousepocket.search.SearchPage
import cn.mousebaoyan.mousepocket.today.TodayPage
import cn.mousebaoyan.mousepocket.today.Welcome
import cn.mousebaoyan.mousepocket.update.Notes
import cn.mousebaoyan.mousepocket.update.NotesView
import cn.mousebaoyan.mousepocket.update.Update
import cn.mousebaoyan.mousepocket.update.UpdateCard
import cn.mousebaoyan.mousepocket.web.WebPage
import cn.mousebaoyan.mousepocket.widgets.PlanWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            navigator.receive(intent, signIn) { shared = it }
            val to = navigator.here
            if (intent.data?.fragment == Notices.APPLY && to is Screen.Program) context.goApply(to.id)
        }
    }
    LaunchedEffect(Unit) {
        context.offerShortcuts()
        withContext(Dispatchers.Default) { PlanWidget.offer(context) }
    }

    CompositionLocalProvider(LocalNavigator provides navigator, LocalContentColor provides colors.ink) {
        Surface(Modifier.fillMaxSize(), color = colors.paper, contentColor = colors.ink) {
            if (!choices.welcomed) return@Surface Welcome()
            Box {
                val wide = isWide()
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharing provides this) {
                        key(navigator) {
                            NavDisplay(
                                entries = entriesOf(navigator, pages),
                                sceneStrategies = remember(wide) { if (wide) listOf(SideBySide()) else emptyList() },
                                sharedTransitionScope = this,
                                onBack = { navigator.back() },
                                transitionSpec = { moveIn() },
                                popTransitionSpec = { moveOut() },
                                predictivePopTransitionSpec = { moveOut() },
                            )
                        }
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 64.dp)) {
                    Snackbar(it, containerColor = colors.ink, contentColor = colors.paper, actionColor = colors.apricot, shape = RoundedCornerShape(16.dp))
                }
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
    var news by remember { mutableStateOf(emptyList<Notes>()) }
    val update by pocket.updates.state.collectAsStateWithLifecycle()
    var later by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        news = pocket.updates.news()
        pocket.always.launch { pocket.updates.check() }
    }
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
    if (news.isNotEmpty()) Sheet({ news = emptyList() }, "更新内容", full = true) { Column(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(12.dp)) { news.forEach { NotesView(it) } } }
    if (pocket.updates.tooOld) Sheet({}, "需要更新才能继续使用", full = true) {
        Column(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(10.dp)) {
            Words("网站已更新，当前版本不再兼容", style = Type.small, color = colors.soft)
            UpdateCard(update)
        }
    } else if (update is Update.Ready && !later) Sheet({ later = true }, "新版本可以安装", full = true) { Column(Modifier.padding(horizontal = 22.dp)) { UpdateCard(update) } }
}

private val pages: (NavKey) -> NavEntry<NavKey> = entryProvider {
    entry<Screen.Today>({ Tab.TODAY.name }) { WithTabs(Tab.TODAY) { TodayPage() } }
    entry<Screen.Forum>({ Tab.FORUM.name }) { WithTabs(Tab.FORUM) { ForumPage() } }
    entry<Screen.Schools>({ Tab.SCHOOLS.name }) { WithTabs(Tab.SCHOOLS) { SchoolsPage() } }
    entry<Screen.Me>({ Tab.ME.name }) { WithTabs(Tab.ME) { MePage() } }
    entry<Screen.Thread>({ "thread ${it.id} ${it.floor}" }) { ThreadPage(it) }
    entry<Screen.Threads> { ThreadsPage(it) }
    entry<Screen.School> { SchoolPage(it) }
    entry<Screen.College> { CollegeScreen(it) }
    entry<Screen.Program>({ "program ${it.id}" }) { ProgramPage(it) }
    entry<Screen.User> { UserPage(it.id) }
    entry<Screen.Search> { SearchPage(it.query) }
    entry<Screen.Write> { WritePage(it) }
    entry<Screen.Inbox> { InboxPage() }
    entry<Screen.Drafts> { DraftsPage() }
    entry<Screen.Follows> { FollowsPage() }
    entry<Screen.Friends> { FriendsPage() }
    entry<Screen.Settings> { SettingsPage(it.page) }
    entry<Screen.Images>(metadata = mapOf(WHOLE to true)) { ImagesPage(it) }
    entry<Screen.Web> { WebPage(it.url) }
}

/** The pages of the tab that is open, over 今天, where back leads from the others. */
@Composable
private fun entriesOf(navigator: Navigator, pages: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
    val stacks = Tab.entries.associateWith { tab ->
        key(tab) {
            rememberDecoratedNavEntries(
                navigator.stackOf(tab), listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()), pages,
            )
        }
    }
    val open = stacks.getValue(navigator.tab)
    return if (navigator.tab == Tab.TODAY) open else stacks.getValue(Tab.TODAY).take(1) + open
}

private typealias Moving = AnimatedContentTransitionScope<Scene<NavKey>>

/** Between the four at the bottom nothing moves: they are places side by side, not one in another. */
private fun Moving.amongTabs() = listOf(initialState, targetState).all { it.key in ROOTS }

private fun Moving.moveIn(): ContentTransform =
    if (amongTabs()) EnterTransition.None togetherWith ExitTransition.None
    else (slideInHorizontally(spring(stiffness = 700f)) { it / 5 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 8 } + fadeOut())

private fun Moving.moveOut(): ContentTransform =
    if (amongTabs()) EnterTransition.None togetherWith ExitTransition.None
    else (slideInHorizontally(spring(stiffness = 700f)) { -it / 8 } + fadeIn()) togetherWith (slideOutHorizontally { it / 5 } + fadeOut())

@Composable
private fun WithTabs(tab: Tab, page: @Composable () -> Unit) {
    // Beside another page the four are down the side of both.
    if (LocalWide.current) return Box(Modifier.navigationBarsPadding()) { page() }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { page() }
        Rule()
        Row(Modifier.fillMaxWidth().background(colors.paper).navigationBarsPadding().padding(horizontal = 10.dp), Arrangement.SpaceAround) {
            for (item in Tab.entries) TabItem(item, item == tab, Modifier.weight(1f))
        }
    }
}

/** One of the four, at the bottom or down the side. */
@Composable
fun TabItem(tab: Tab, on: Boolean, modifier: Modifier = Modifier) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val color = if (on) colors.ink else colors.soft
    Box(modifier.heightIn(min = 56.dp).clickable(null, null, role = Role.Tab) { navigator.pick(tab) }.semantics { selected = on }, Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val fill = if (on) colors.apricot else null
            val icon = remember(on, color, fill) {
                when (tab) {
                    Tab.TODAY -> Icons.today(fill, color)
                    Tab.FORUM -> Icons.forum(fill, color)
                    Tab.SCHOOLS -> Icons.schools(fill, color)
                    Tab.ME -> Icons.me(fill, color)
                }
            }
            Image(rememberVectorPainter(icon), null, Modifier.size(25.dp))
            Words(tab.label, style = Type.tiny.copy(fontSize = 11.sp), color = color, weight = if (on) FontWeight.SemiBold else null)
        }
        // 今天 has the bell itself.
        if (tab != Tab.TODAY || on) return@Box
        val unread by pocket.messages.unread.collectAsStateWithLifecycle()
        if (unread > 0) Words(
            if (unread > 99) "99+" else "$unread",
            Modifier.align(Alignment.TopCenter).offset(x = 15.dp, y = 4.dp).background(colors.sun, CircleShape).widthIn(min = 16.dp).padding(horizontal = 4.dp)
                .semantics { contentDescription = "$unread 条未读消息" },
            Type.tiny.copy(fontSize = 11.sp), Color(0xFF1F2A28), weight = FontWeight.SemiBold,
        )
    }
}
