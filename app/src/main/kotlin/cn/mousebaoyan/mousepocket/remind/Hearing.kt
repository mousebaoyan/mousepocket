package cn.mousebaoyan.mousepocket.remind

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.PendingIntentCompat
import androidx.core.app.ServiceCompat
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.R
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.Hearing
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Write
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** The forum says something at least every four and a half minutes; past this the line is dead. */
private const val SILENCE = 330L
private const val WATCH_MS = 15 * 60_000L
/** How old the plan may grow while the app isn't opened: 鼠钟 says what is new, but not of every deadline that moves. */
private const val PLAN_FRESH = 6 * 3600L

/**
 * Hears of news from both sites over one line to the forum (docs/reminders.md §4). It only says where
 * there is news; what it is comes from the site itself, so nothing is lost while the line is down.
 */
class Listener(private val pocket: Pocket) {
    private val context = pocket.context
    private val visible = context.visible
    /**
     * Whether the service is to stand, for it to end itself: ended from outside between being asked for and
     * standing, it would take the app with it. True until known, as the system may bring it back first.
     */
    val wanted = MutableStateFlow(true)
    /** While the service stands, the line stays up with the app out of sight. */
    val standing = MutableStateFlow(false)

    /** Its notification was swiped away, and stays away for as long as it stands. */
    val swiped = MutableStateFlow(false)

    /** Goes up at each look, as what is a day away today is not tomorrow. */
    val looks = MutableStateFlow(0)
    val connected = MutableStateFlow(false)
    /** The thread on the screen, which needs no notification of its own. */
    var openThread: Int? = null

    /** The network there is, while the app may use it. */
    val network = MutableStateFlow<Network?>(null)
    /** There is a network and the phone keeps the app off it: by a switch someone set, or with the app out of sight, to save power. */
    val barred = MutableStateFlow(false)
    /** Has the line try again without waiting. */
    private val woken = Channel<Unit>(Channel.CONFLATED)

    init {
        val phone = context.getSystemService(ConnectivityManager::class.java)
        network.value = phone.activeNetwork
        phone.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) = have(null, barred = false)

            // Told of each network as it comes, too.
            override fun onBlockedStatusChanged(network: Network, blocked: Boolean) = have(network.takeIf { !blocked }, blocked)
        })
        pocket.always.launch {
            var line: Job? = null
            combine(visible, standing, pocket.account.me) { seen, stands, me -> me != null && (seen || stands) }.distinctUntilChanged().collect { wanted ->
                line?.cancel()
                line = if (wanted) pocket.always.launch { listen() } else null
                if (!wanted) connected.value = false
            }
        }
    }

    private fun have(network: Network?, barred: Boolean) {
        this.barred.value = barred
        this.network.value = network
        if (network == null) return
        woken.trySend(Unit)
        pocket.scope.launch { pocket.sync.flush() }
    }

    private suspend fun listen() {
        var failures = 0
        while (true) {
            try {
                pocket.forum.stream("/stream", SILENCE, "app" to true).collect { (event, data) ->
                    if (!connected.value) Journal.say("line: open")
                    failures = 0
                    connected.value = true
                    // The phone may sleep again the moment this is handled.
                    awake {
                        when (event) {
                            // Anything may have been missed while the line was down.
                            "open" -> pocket.messages.refreshClock()
                            "unread" -> pocket.messages.refreshForum()
                            "site" -> if (data == pocket.clock.host) pocket.messages.refreshClock()
                        }
                    }
                }
            } catch (e: IOException) {
                Journal.failed("line: closed", e)
                if (connected.value) pocket.usage.count("line_closed")
            } catch (e: ApiException) {
                Journal.say("line: refused, ${e.status}")
                if (e.status == 401) return pocket.account.refresh()
            }
            connected.value = false
            failures++
            // Longer each time, never all phones at once; a network coming back doesn't wait.
            val wait = minOf(5_000L shl minOf(failures, 7), 10 * 60_000L)
            withTimeoutOrNull(wait / 2 + Random.nextLong(wait / 2)) { woken.receive() }
        }
    }

    private suspend fun awake(work: suspend () -> Unit) {
        val lock = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mousepocket:news")
        lock.acquire(20_000)
        try {
            work()
        } catch (e: IOException) {
            Journal.failed("news", e)
        } catch (e: ApiException) {
            Journal.failed("news", e)
        } finally {
            if (lock.isHeld) lock.release()
        }
    }

    /** One look at both. */
    suspend fun look() {
        if (!pocket.account.signedIn()) return
        awake { pocket.messages.refreshForum() }
        awake { pocket.messages.refreshClock() }
        awake { pocket.plans.refresh() }
    }

    private val starting = Mutex()

    /** Has the phone hear as was chosen: on start, on a new choice, and after a restart. */
    suspend fun start() = starting.withLock {
        val how = wished()
        watch(how == Hearing.LIVE)
        // On the thread the service ends itself on, so that it is either standing or not.
        withContext(Dispatchers.Main) {
            wanted.value = how == Hearing.LIVE
            looks.value++
            if (how == Hearing.LIVE) stand()
        }
        if (pocket.account.signedIn()) tellSites(notifies = how == Hearing.LIVE)
    }

    /**
     * For a process started out of sight: once the app is swiped away some phones start it again and leave out the service.
     * The watch stays set as it is, for where this isn't allowed.
     */
    suspend fun back() = starting.withLock {
        if (wished() == Hearing.LIVE) withContext(Dispatchers.Main) { stand() }
    }

    /** Not while the app can't be opened: the emails go instead. */
    private suspend fun wished() = if (!Journal.falling && pocket.account.signedIn() && pocket.notices.allowed) pocket.choices.now.hearing else Hearing.NEVER

    private fun stand() {
        // Asked for once more, it would have to show its notification again.
        if (!standing.value) try {
            context.startForegroundService(Intent(context, LiveService::class.java))
        } catch (e: IllegalStateException) {
            // Not allowed from the background just now: the watch tries again.
            Journal.failed("service: can't start now", e)
        }
    }

    /** Some phones end the service all the same. The alarm is an exact one, as no other lets it start again out of sight. */
    private fun watch(on: Boolean) {
        val manager = context.getSystemService(AlarmManager::class.java)
        fun intent(code: Int) = checkNotNull(PendingIntentCompat.getBroadcast(context, code, Intent(WATCH, null, context, AlarmReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT, false))
        val (intent, spare) = intent(3) to intent(5)
        if (!on) {
            pocket.choices.change { copy(cuts = 0) }
            return listOf(intent, spare).forEach(manager::cancel)
        }
        val at = SystemClock.elapsedRealtime() + WATCH_MS
        when {
            // Up to Android 11 any alarm may start the service, and a phone that sleeps lets an app ring once in nine minutes, which is left to the reminders.
            Build.VERSION.SDK_INT < 31 -> manager.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, intent)
            pocket.alarms.exact -> {
                manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, intent)
                // It may be lost without a word there, as a reminder may (Alarms.call). Each look sets both anew, and the two at once would count as two.
                if (Build.VERSION.SDK_INT <= 32) manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at + 60_000, spare)
            }
            else -> {
                manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, intent)
                manager.cancel(spare)
            }
        }
    }

    /** The watch: brings the service back when it was ended, and sees what was missed meanwhile. */
    suspend fun watched() {
        val ended = !standing.value
        pocket.usage.count("watch")
        if (ended) {
            Journal.say("service: was ended, starting it again")
            pocket.usage.count("cut_off")
        }
        pocket.choices.change { looked(ended) }
        start()
        // The system gives a receiver a minute.
        withTimeoutOrNull(30_000) {
            if (ended) look() else if (!pocket.store.isFresh(Keys.plan, PLAN_FRESH)) awake { pocket.plans.refresh() }
        }
        pocket.report()
        // The package may take longer, which the service standing leaves it time for.
        pocket.always.launch { pocket.updates.alone() }
    }

    /** The sites hold an email back only for a phone that will really show it, and where that is enough. */
    private suspend fun tellSites(notifies: Boolean) {
        if (pocket.store.get(Keys.phoneTold)?.value == notifies) return
        pocket.sync.act {
            for (toClock in listOf(false, true)) send(Write(toClock, "PUT", "/me/phone", json("notifies" to notifies), slot = "phone $toClock"))
            put(Keys.phoneTold, notifies)
        }
    }

    companion object {
        /** What the watch comes as. */
        const val WATCH = "cn.mousebaoyan.mousepocket.WATCH"
    }
}

/** Stands in the shade so that the system lets the line stay up. */
class LiveService : Service() {
    private var showing: Job? = null
    private var last = 0
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Brought back by the system after the app ended by itself. It may have been asked for just before that, and ended without having stood it would take the app with it.
        if (Journal.falling) {
            stand(NotificationCompat.Builder(this, Kind.LIVE.id).setSmallIcon(R.drawable.notify).build())
            stopSelf()
            return START_NOT_STICKY
        }
        last = startId
        val pocket = pocket
        if (!stand(pocket.notices.standing(pocket.notices.nextIn(pocket.plans.plan.value)))) {
            stopSelf()
            return START_NOT_STICKY
        }
        pocket.listener.standing.value = true
        // One asked for since then keeps it up, and is asked the same.
        if (!pocket.listener.wanted.value) stopSelf(startId)
        // On the thread that ends the service, so nothing is shown after that.
        if (showing == null) showing = pocket.always.launch(Dispatchers.Main) {
            launch {
                pocket.listener.wanted.collect {
                    if (it) return@collect
                    pocket.listener.standing.value = false
                    stopSelf(last)
                }
            }
            // Only what it says anew is worth showing, and to nobody who has swiped it away.
            combine(pocket.plans.plan, pocket.listener.looks) { plan, _ -> pocket.notices.nextIn(plan) }.distinctUntilChanged().drop(1).collect {
                if (pocket.notices.open(Kind.LIVE) && !pocket.listener.swiped.value) getSystemService(NotificationManager::class.java).notify(2, pocket.notices.standing(it))
            }
        }
        return START_STICKY
    }

    /** Whether the system lets it. Where it brought it back when it doesn't, the watch starts it again. */
    private fun stand(shown: Notification): Boolean = try {
        ServiceCompat.startForeground(this, 2, shown, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0)
        true
    } catch (e: IllegalStateException) {
        Journal.failed("service: can't stand now", e)
        false
    }

    override fun onDestroy() {
        if (showing == null) return super.onDestroy()
        showing?.cancel()
        pocket.listener.standing.value = false
        pocket.listener.swiped.value = false
        super.onDestroy()
    }
}

/** Sending what waited for a network, which the system starts once there is one. */
class SyncJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        // It is asked for again as the app is opened.
        if (Journal.falling) return false
        // Up to 0.1.4 one could look for news every quarter of an hour, and the system goes on starting that.
        if (params.jobId != SEND) {
            getSystemService(JobScheduler::class.java).cancel(params.jobId)
            return false
        }
        work = pocket.scope.launch {
            var sent = false
            try {
                sent = pocket.sync.flush()
            } finally {
                jobFinished(params, !sent)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val SEND = 2

        /** Has the system send what waits once there is a network, even with the app gone; or, not [wanted] any more, leave it. */
        fun later(context: Context, wanted: Boolean) {
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (!wanted) return jobs.cancel(SEND)
            jobs.schedule(JobInfo.Builder(SEND, ComponentName(context, SyncJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(10_000).setPersisted(true).build())
        }
    }
}
