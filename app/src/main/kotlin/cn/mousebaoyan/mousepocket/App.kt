package cn.mousebaoyan.mousepocket

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.currentCohort
import cn.mousebaoyan.mousepocket.core.newest
import cn.mousebaoyan.mousepocket.core.outOfSight
import cn.mousebaoyan.mousepocket.data.ChoiceStore
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.PhoneDb
import cn.mousebaoyan.mousepocket.data.Sessions
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.ThreadQuery
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.httpClient
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.Drafts
import cn.mousebaoyan.mousepocket.forum.Papers
import cn.mousebaoyan.mousepocket.forum.Pictures
import cn.mousebaoyan.mousepocket.forum.Threads
import cn.mousebaoyan.mousepocket.forum.repliesTo
import cn.mousebaoyan.mousepocket.inbox.Messages
import cn.mousebaoyan.mousepocket.library.Library
import cn.mousebaoyan.mousepocket.login.Account
import cn.mousebaoyan.mousepocket.login.proveGenuine
import cn.mousebaoyan.mousepocket.manage.Moderation
import cn.mousebaoyan.mousepocket.me.People
import cn.mousebaoyan.mousepocket.plan.Plans
import cn.mousebaoyan.mousepocket.remind.Alarms
import cn.mousebaoyan.mousepocket.remind.Badge
import cn.mousebaoyan.mousepocket.remind.DeviceCalendar
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.remind.Listener
import cn.mousebaoyan.mousepocket.remind.Notices
import cn.mousebaoyan.mousepocket.remind.SyncJob
import cn.mousebaoyan.mousepocket.remind.openNotificationSettings
import cn.mousebaoyan.mousepocket.schools.Schools
import cn.mousebaoyan.mousepocket.today.UNANSWERED
import cn.mousebaoyan.mousepocket.today.UNREAD
import cn.mousebaoyan.mousepocket.today.mySchools
import cn.mousebaoyan.mousepocket.ui.SignIn
import cn.mousebaoyan.mousepocket.ui.arrive
import cn.mousebaoyan.mousepocket.update.Updates
import cn.mousebaoyan.mousepocket.usage.Usage
import cn.mousebaoyan.mousepocket.web.forgetLent
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import okio.Path.Companion.toOkioPath

class App : Application(), SingletonImageLoader.Factory {
    val pocket by lazy { Pocket(this) }
    /** Whether any of it is on the screen. */
    val visible = MutableStateFlow(false)
    private lateinit var warming: Thread

    override fun onCreate() {
        super.onCreate()
        Journal.open(this)
        if (!Journal.falling) begin()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var shown = 0
            private var since = 0L
            override fun onActivityStarted(activity: Activity) { if (++shown == 1) seen(true) }
            override fun onActivityStopped(activity: Activity) { if (--shown == 0) seen(false) }
            private fun seen(on: Boolean) {
                visible.value = on
                Journal.seen(on)
                val now = SystemClock.elapsedRealtime()
                if (!Journal.falling) if (on) pocket.usage.count("opened") else pocket.usage.add("seconds", ((now - since) / 1000).toInt())
                since = now
            }
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** Puts together what the app is made of, ahead of the first page. */
    fun begin() {
        warming = thread { pocket.warm() }
        // For the pages after the first, which doesn't wait for it.
        thread {
            warmed()
            pocket.schools.places.value
            pocket.warmRest()
            // What started the process may be about to start the service, or to open the app.
            pocket.always.launch { delay(3000); if (!visible.value) pocket.listener.back() }
        }
    }

    /** What 今天 showed last is read while the system gets the window ready; the first frame has it. */
    fun warmed() = warming.join()

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { pocket.client }))
            add(AnimatedImageDecoder.Factory())
        }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images").toOkioPath()).maxSizeBytes(200L * 1024 * 1024).build() }
        .build()
}

val Context.pocket: Pocket get() = (applicationContext as App).pocket

/** A word in passing at the foot of the screen, and what can be done about it. */
class Said(val words: String, val action: String?, val act: () -> Unit)

/** Everything the app is made of, put together by hand. */
class Pocket(val context: App) {
    /** For whichever page is open to show. */
    val said = MutableSharedFlow<Said>(extraBufferCapacity = 8)

    fun say(words: String, action: String? = null, act: () -> Unit = {}) {
        said.tryEmit(Said(words, action, act))
    }

    /** For what goes on whoever is here, such as watching the network. */
    val always = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e ->
            when (e) {
                // Pages say they show what was kept; there is nothing else to do about it.
                is IOException -> Unit
                is ApiException -> say(e.message)
                else -> {
                    Journal.failed("work in the background", e)
                    throw e
                }
            }
        },
    )

    /** Work that outlives the page that asked for it. */
    val scope = Stay(always)

    /** What someone may hear of from now on by what they just did: the first time, whether to tell them is asked. */
    val asking = MutableStateFlow<Kind?>(null)

    /** Whether the phone's switches are listed, for someone to turn on what holds reminders back. */
    val guide = MutableStateFlow(false)

    /** Does what someone asked for even when they leave the page, and says so when it couldn't be done. */
    fun act(work: suspend () -> Unit): Job = scope.launch {
        try {
            work()
        } catch (_: Unreachable) {
            say("网络未连接，操作未完成")
        }
    }

    val choices = ChoiceStore(context)
    val store = Store(PhoneDb(context), always, since = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime / 1000)
    val sessions = Sessions(context)

    /** How the app does on this phone, for the forum's admins, as long as that is wanted. */
    val usage: Usage = Usage(File(context.filesDir, "usage.json"), BuildConfig.VERSION_NAME, always) { choices.now.tellsUsage && account.me.value != null }
    val client = httpClient(
        sessions,
        outOfSight { context.visible.value },
        usage.watching(mapOf(BuildConfig.FORUM to "forum", BuildConfig.CLOCK to "clock", BuildConfig.HOME to "home")) { context.getSystemService(ConnectivityManager::class.java).activeNetwork != null },
    )
    val forum = Site(BuildConfig.FORUM, "讨论", client)
    val clock = Site(BuildConfig.CLOCK, "院校", client)

    /** Who is signed in, and what waits for someone to be. */
    val signIn = SignIn()
    val account = Account(store, sessions::clear, forum, clock, scope, always)
    val sync = Sync(store, forum, clock, scope, onClock = { account.onClock(it) }, later = { SyncJob.later(context, it) })
    val threads = Threads(store, forum, sync, scope)
    val drafts = Drafts(store, forum, sync)
    val pictures = Pictures(context, store, forum, scope)
    /** What is being written. */
    val papers = Papers(this)
    val people = People(store, forum, sync)
    val schools = Schools(store, clock, account, sync)
    val library = Library(store, Site(BuildConfig.HOME, "保研资料", client)) { file ->
        try {
            context.assets.open("home$file").bufferedReader().use { it.readText() }
        } catch (_: FileNotFoundException) {
            // Written since the app was built.
            null
        }
    }
    val plans = Plans(store, clock, account, sync, scope)
    val messages = Messages(store, forum, clock, account, sync, scope)
    val moderation = Moderation(store, forum, clock, account, threads, scope, always)
    val notices = Notices(this)
    val alarms = Alarms(this)
    val listener by lazy { Listener(this) }
    val calendar = DeviceCalendar(this)
    val updates = Updates(this)

    /** The files of the emblems that came with the app. */
    val emblems: Set<String> by lazy { context.assets.list("logos").orEmpty().toSet() }

    init {
        threads.onRead = { id, floors -> with(messages) { readIn(id, floors) } }
        always.launch { messages.unread.collect { Badge.show(context, it) } }
        combine(store.watch(Keys.notifications), store.watch(Keys.messages)) { forum, clock -> notices.settle(forum?.value.orEmpty(), clock?.value.orEmpty()) }.launchIn(always)
        plans.onChanged = { plan ->
            alarms.set()
            calendar.write(plan)
        }
        plans.onMoved = notices::moved
        messages.onNews = { news -> notices.forum(news, listener.openThread.takeIf { context.visible.value }) }
        messages.onClockNews = { news ->
            // The alarms move with the deadlines; should that fail, each asks once more before it rings.
            if (news.any { it.kind == "deadline_changed" }) try {
                plans.refresh()
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
            notices.clock(news, store.get(Keys.plan)?.value.orEmpty().associateBy { it.program.id })
        }
        // Once the first page is up, which it isn't to wait for.
        always.launch { context.visible.collect { if (it) always.launch { delay(2000); report(); scope.launch { proveGenuine() }; updates.opened() } } }
        always.launch(Dispatchers.Main) { store.watch(Keys.me).map { it?.value?.id }.distinctUntilChanged().collect { signIn.know(it) } }
        account.onSignedIn = {
            always.launch { usage.forget() }
            start()
            // The plan brings its reminders, whichever page this was done on.
            scope.launch { plans.refresh() }
            scope.launch { proveGenuine() }
        }
        moderation.onLost = { say("网络未连接，操作未完成") }
        account.onLeaving = { withContext(Dispatchers.Main) { papers.clear() } }
        account.onLeft = {
            always.launch(Dispatchers.Main) { signIn.leave() }
            always.launch { usage.forget() }
            notices.clear()
            start()
            context.forgetLent()
            pictures.forget()
        }
        account.onLapsed = {
            start()
            context.forgetLent()
            say("登录已过期，草稿和计划均已保留", "登录") { signIn.then {} }
        }
        sync.onStranger = account::refresh
        // Its pictures may take long, and what another device wrote meanwhile is asked for after that.
        sync.onSend = { write -> pictures.settle(write).also { drafts.ready(it) } }
        sync.onSent = { write, answer, latest ->
            with(threads) { sent(write, answer) }
            with(drafts) { sent(write, latest) }
        }
        drafts.onLook = { withContext(Dispatchers.Main) { papers.draft(it)?.save() } }
        drafts.onNews = { threadId, became -> withContext(Dispatchers.Main) { papers.draft(threadId)?.takeIn(became) } }
        sync.elsewhere = { write, error ->
            val into = error.details["thread_id"]?.jsonPrimitive?.int?.takeIf { error.code == "thread_merged" && write.repliesTo() != null }
            if (into != null) say("原帖已合并，回复将发布到合并后的帖子", "查看") { context.arrive("${BuildConfig.FORUM}/t/$into") }
            into?.let { "/threads/$it/posts" }
        }
        sync.onRefused = { write, error ->
            val thread = write.repliesTo()
            // Said from the shade, it is told of there.
            if (thread != null && !context.visible.value) notices.refused(thread, error.message) else say(error.message)
        }
    }

    /** Reads what the first page shows into memory. */
    fun warm() {
        store.warm(Keys.me, Keys.lately, Keys.plan, Keys.notifications, Keys.messages, Keys.follows, Keys.home, Keys.schools, Keys.tags, Keys.seen, Keys.threads(UNANSWERED), Keys.threads(UNREAD))
        listOf(account.me, plans.plan, messages.entries, messages.unread, library.content, schools.follows).forEach { it.value }
        store.peek(Keys.lately)?.value.orEmpty().newest(choices.now.todaySince, mySchools(schools.follows.value, choices.now)).firstOrNull()?.let { store.warm(Keys.posts(it.id)) }
        signIn.know(store.peek(Keys.me)?.value?.id)
    }

    /** And what the other three show, which are put together soon after. */
    fun warmRest() {
        val cohort = choices.now.cohort ?: currentCohort(now())
        store.warm(Keys.boards, Keys.threads(ThreadQuery()), Keys.programs(cohort), Keys.expected(cohort), Keys.level, Keys.user(account.me.value?.id ?: 0))
    }

    private var allowed: Boolean? = null
    /** In front again, perhaps from the system's pages, where notifications may have been let through or held back. */
    fun looked() {
        choices.change { countAnew() }
        val before = allowed
        allowed = notices.allowed
        if (before != null && before != allowed) hear()
    }

    /** Has the phone tell of things as far as it may now. */
    fun hear() = scope.launch {
        alarms.set()
        listener.start()
    }

    private var heldSaid = false
    /** A college is followed for what it will have to tell: asks whether to, or says once that nothing will be told. Many follow dozens at a time. */
    fun followed() {
        asking.value = Kind.COLLEGE
        val held = notices.held(Kind.COLLEGE) ?: return
        if (heldSaid || choices.now.notify == null) return
        heldSaid = true
        say("已关注。$held，有新通知时不会提醒", "前往开启") { letThrough(Kind.COLLEGE) }
    }

    /** Turns on what kept [kind] from being seen: the app's own switch at once, the phone's by showing where. */
    fun letThrough(kind: Kind) {
        choices.change { copy(muted = muted - kind) }
        if (!notices.allowed) guide.value = true else if (notices.held(kind) != null) context.openNotificationSettings(kind)
        hear()
    }

    /** Whether the forum is told how the app does here. Once it isn't to be, it forgets what it was told, too. */
    fun tellUsage(on: Boolean) {
        choices.change { copy(tellsUsage = on) }
        if (!on) scope.launch {
            usage.forget()
            sync.act { send(Write(method = "DELETE", path = "/me/phone/days", slot = "usage")) }
        }
    }

    /** Tells the forum so, a few times a day. */
    fun report() = scope.launch { usage.tell(forum, switches()) }

    /** Those that are on: the phone's that reminders hang on, and what was chosen in the app. */
    private fun switches(): List<String> = with(choices.now) {
        listOfNotNull(
            "notifications".takeIf { notices.allowed }, "exact".takeIf { alarms.exact },
            "battery".takeIf { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) },
            "hearing.${hearing.name.lowercase()}", "alarm_clock".takeIf { asAlarmClock }, "unseen.${unseen.name.lowercase()}", "quiet".takeIf { quiet }, "calendar".takeIf { calendar },
            "theme.${theme.name.lowercase()}", "large".takeIf { textScale > 1f }, "by_floor".takeIf { byFloor },
        ) + muted.map { "muted.${it.id}" } + hidden.map { "hidden.${it.name.lowercase()}" }
    }

    /** On opening the app, whose alarms and service may have been stopped meanwhile, and as someone comes or goes. */
    fun start() {
        notices.cancel("updated")
        scope.launch {
            alarms.set()
            listener.start()
            calendar.write(store.get(Keys.plan)?.value.orEmpty())
            // Schools picked in the welcome, before there was an account to follow them with.
            val picked = choices.now.picked
            if (picked.isNotEmpty() && !choices.now.landed && account.signedIn()) {
                schools.follow(picked, choices.now.directions)
                choices.change { copy(picked = emptySet()) }
            }
            pictures.tidy()
        }
        sync.resume()
    }
}
