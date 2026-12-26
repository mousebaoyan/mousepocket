package cn.mousebaoyan.mousepocket.login

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.ClockMe
import cn.mousebaoyan.mousepocket.core.LoginCode
import cn.mousebaoyan.mousepocket.core.LoginMethods
import cn.mousebaoyan.mousepocket.core.Me
import cn.mousebaoyan.mousepocket.core.Proof
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Stay
import cn.mousebaoyan.mousepocket.data.Store
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** One account for everything: 鼠洞's, which opens 鼠钟 as well (docs/design.md §6). */
class Account(
    private val store: Store,
    /** The cookies of both sites. */
    private val forgetSessions: () -> Unit,
    private val forum: Site,
    private val clock: Site,
    private val stay: Stay,
    private val always: CoroutineScope,
) {
    val me: StateFlow<Me?> by store.held(store.watch(Keys.me).map { it?.value })

    /** Run when someone has signed in, when they have left this phone, and when their session ended without anyone here asking for it. */
    var onSignedIn: () -> Unit = {}
    var onLeft: () -> Unit = {}
    var onLapsed: () -> Unit = {}

    /** Run as someone leaves, with nothing else going on for them any more. */
    var onLeaving: suspend () -> Unit = {}

    suspend fun signedIn(): Boolean = store.get(Keys.me) != null

    suspend fun methods(): LoginMethods = forum.get("/auth/methods")

    /** Six digits to send 鼬鼬bot from one's QQ. */
    suspend fun askCode(): LoginCode = ApiJson.decodeFromString(forum.write("POST", "/auth/code"))

    /** Whether the bot has had the code; it has once this signs in. */
    suspend fun checkCode(): Boolean {
        val answer: LoginCode = forum.get("/auth/code")
        if (answer.status != "confirmed") return false
        welcome()
        return true
    }

    suspend fun sendEmail(qq: Long) {
        forum.write("POST", "/auth/email", json("qq" to qq))
    }

    suspend fun verifyEmail(qq: Long, code: String) {
        forum.write("POST", "/auth/email/verify", json("qq" to qq, "code" to code))
        welcome()
    }

    /** The site has let the phone in already, so this goes on to its end even as the page it was asked on closes. */
    private suspend fun welcome() = withContext(NonCancellable) {
        val who = forum.get<Me>("/me")
        val before = store.get(Keys.lapsed)?.value
        if (before != null && before != who.id) leave()
        store.turn {
            // Whoever comes back after their session ended finds everything as it was; what was asked for by nobody isn't theirs.
            if (before == who.id) disown() else forgetMine()
            remove(Keys.lapsed)
            remove(Keys.proof)
            put(Keys.me, who)
        }
        // 鼠钟 being down doesn't keep anyone out: it is opened again when first needed.
        try {
            openClock()
        } catch (_: IOException) {
        } catch (_: ApiException) {
        }
        onSignedIn()
    }

    /** Has the forum see by these [certificates], which the phone made out for this login, that it is in the app itself; null when someone else is here by then. */
    suspend fun prove(certificates: List<String>): Proof? {
        var proof: Proof? = null
        store.take(ask = { forum.read(Proof.serializer(), forum.write("PUT", "/me/phone/proof", json("certificates" to certificates))) }) {
            put(Keys.proof, it.genuine)
            proof = it
        }
        return proof
    }

    /** Asks again who this is: a level gained, a mute, or a session ended elsewhere. */
    suspend fun refresh() {
        if (!signedIn()) return
        try {
            store.take(ask = { forum.get<Me>("/me") }) { put(Keys.me, it) }
        } catch (e: ApiException) {
            // Not here, as what found out is among what this ends.
            if (e.status == 401) always.launch { lapse() } else throw e
        }
    }

    private val opening = Mutex()
    @Volatile private var opened = 0

    /**
     * Goes round by the forum, which already knows who this is, and comes back with 鼠钟's session. Two at once spoil
     * each other there, so of several that found it closed the first opens it for all: [before] is how often it had
     * been opened when they asked.
     */
    private suspend fun openClock(before: Int = opened) = opening.withLock {
        if (opened != before) return@withLock
        clock.getText(clock.url("/login", "next" to "/healthz"))
        store.take(ask = { clock.get<ClockMe>("/me") }) {
            put(Keys.clockMe, it)
            // A new session there hasn't heard of the phone.
            remove(Keys.phoneTold)
            // Not of someone who has left meanwhile.
            opened++
        }
    }

    /** Runs [ask] on 鼠钟, signing in there first when its session has ended. */
    suspend fun <T> onClock(ask: suspend () -> T): T {
        val before = opened
        return try {
            ask()
        } catch (e: ApiException) {
            if (e.status != 401 || !signedIn()) throw e
            openClock(before)
            ask()
        }
    }

    private val leaving = Mutex()

    /** What isn't sent, the drafts and the plan stay for when the same one comes back. */
    private suspend fun lapse() = leaving.withLock {
        // Of several turned away at once, the first tells of it.
        val who = store.get(Keys.me)?.value ?: return@withLock
        stay.end {
            store.turn {
                disown()
                forgetSessions()
                put(Keys.lapsed, who.id)
                remove(Keys.me)
            }
        }
        onLapsed()
    }

    fun signOut() = always.launch {
        // Without a network the sessions stay on the sites' lists until they end; here they are gone either way.
        withTimeoutOrNull(5000) {
            try {
                together({ clock.write("POST", "/auth/logout") }, { forum.write("POST", "/auth/logout") })
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
        }
        leave { forgetSessions() }
    }

    /** Whoever was here isn't any more, having signed out or let someone else sign in: nothing of theirs stays. */
    private suspend fun leave(also: () -> Unit = {}) = leaving.withLock {
        stay.end {
            onLeaving()
            store.turn {
                forgetMine()
                also()
            }
        }
        onLeft()
    }
}
