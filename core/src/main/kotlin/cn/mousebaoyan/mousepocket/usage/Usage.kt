package cn.mousebaoyan.mousepocket.usage

import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.Forbidden
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.Unreachable
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.now
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.encodeToJsonElement
import okhttp3.Interceptor

/** The forum isn't told more often than this, but of a crash. */
private const val EVERY = 6 * 3600L
/** For how many days what it couldn't be told waits. */
private const val WAITS = 14L
/** So many are enough to tell from, of one thing in a day. */
private const val TIMES = 50
private const val CRASHES = 5

/** Where in the code the app ended by itself or, [frozen], stopped answering: never what the error says, which may be what someone wrote. */
@Serializable
data class Crash(val at: Long, val frozen: Boolean, val trace: String)

/** A day of one version of the app: how often each thing happened, and how long each time took. */
@Serializable
data class Tally(
    val day: String, val version: String,
    val counts: Map<String, Int> = emptyMap(), val times: Map<String, List<Int>> = emptyMap(), val crashes: List<Crash> = emptyList(),
)

/** The days the forum hasn't all of, and when it was last told. */
@Serializable
private data class Untold(val tallies: List<Tally> = emptyList(), val toldAt: Long = 0)

/** What someone does that a site is told of, by what it is told. */
private val USES = listOf(
    "POST /threads" to "post",
    "POST /threads/{}/posts" to "reply",
    "PATCH /posts/{}" to "edit",
    "PUT /posts/{}/reaction" to "like",
    "PUT /posts/{}/boost" to "boost",
    "PUT /threads/{}/bookmark" to "bookmark",
    "PUT /threads/{}/subscription" to "subscribe",
    "PUT /threads/{}/poll/vote" to "vote",
    "PUT /threads/{}/lottery/entry" to "enter",
    "PUT /threads/{}/answers/{}" to "accept",
    "POST /posts/{}/report" to "report",
    "POST /uploads" to "picture",
    "PUT /users/{}/follow" to "follow",
    "PUT /users/{}/endorsement" to "endorse",
    "PATCH /me" to "profile",
    "PUT /colleges/{}/follow" to "college",
    "PUT /colleges/{}/tags/{}" to "tag",
    "POST /inclusion-requests" to "request",
    "PUT /programs/{}/application" to "plan",
    "POST /programs/{}/feedback" to "mistake",
).map { (call, name) -> Regex(call.replace("{}", "[^/]+")) to "use.$name" }

/**
 * How the app does on this phone, for the forum's admins to see what to mend (docs/design.md §12): numbers, under
 * names of the app's own. Of what anyone read, planned or looked for there is nothing in it. Nothing is counted unless
 * [wanted]. A tally is of one login: whoever signs in next starts another.
 */
class Usage(private val file: File, private val version: String, private val scope: CoroutineScope, private val wanted: () -> Boolean) {
    // One at a time, and out of the way of what pages wait for.
    private val turns = Dispatchers.IO.limitedParallelism(1)
    private val telling = Mutex()
    private var kept: Untold? = null

    fun count(vararg names: String): Job = note(version) { names.fold(this) { tally, name -> tally.with(name, 1) } }

    fun add(name: String, by: Int): Job = note(version) { with(name, by) }

    private fun Tally.with(name: String, by: Int) = copy(counts = counts + (name to (counts[name] ?: 0) + by))

    /** Something took so long: [name] says in what unit. */
    fun took(name: String, long: Long): Job = note(version) { copy(times = times + (name to (times[name].orEmpty() + long.toInt()).takeLast(TIMES))) }

    /** [version] is the one that crashed. */
    fun crashed(crash: Crash, version: String = this.version): Job = note(version, at = crash.at, urgent = true) { copy(crashes = (crashes + crash).takeLast(CRASHES)) }

    /** Someone leaves, or doesn't want it told: once this is done, nothing of it is on its way either. */
    suspend fun forget() = telling.withLock { withContext(turns) { keep(Untold()) } }

    private fun note(version: String, at: Long = now(), urgent: Boolean = false, change: Tally.() -> Tally) = scope.launch(turns) {
        if (!wanted()) return@launch
        val (tallies, toldAt) = untold()
        val day = at.beijingDay().toString()
        val since = now().beijingDay().minusDays(WAITS).toString()
        val before = tallies.find { it.day == day && it.version == version }
        keep(Untold((tallies - before + (before ?: Tally(day, version)).change()).filterNotNull().filter { it.day > since }, if (urgent) 0 else toldAt))
    }

    /** Tells the [forum] what it hasn't heard yet, and which [switches] are on now. */
    suspend fun tell(forum: Site, switches: List<String>) = telling.withLock {
        val (tallies, toldAt) = withContext(turns) { untold() }
        // One yet to come was made with the phone's clock wrong.
        if (tallies.isEmpty() || now() - toldAt in 0..<EVERY) return@withLock
        for (tally in tallies) {
            if (!wanted()) return@withLock
            try {
                forum.write("PUT", "/me/phone/days/${tally.day}", tally.told(switches))
            } catch (_: Unreachable) {
                return@withLock
            } catch (e: ApiException) {
                // What it won't take now, as of a day the phone got wrong, it won't later.
                if (e.status != 400) return@withLock
            }
            // Of a day gone by there is no more to come, but for what was found out about it just now.
            if (tally.day != now().beijingDay().toString()) withContext(turns) { keep(untold().copy(tallies = untold().tallies - tally)) }
        }
        val crashes = tallies.flatMap { it.crashes }
        // A crash that was found out about meanwhile goes the next time.
        withContext(turns) { keep(untold().run { copy(toldAt = if (this.tallies.all { crashes.containsAll(it.crashes) }) now() else 0) }) }
    }

    private fun Tally.told(switches: List<String>) = json(
        "version" to version, "counts" to ApiJson.encodeToJsonElement(counts), "times" to ApiJson.encodeToJsonElement(times),
        "switches" to switches, "crashes" to ApiJson.encodeToJsonElement(crashes),
    )

    private fun untold(): Untold = kept ?: (try {
        ApiJson.decodeFromString<Untold>(file.readText())
    } catch (_: IOException) {
        Untold()
    } catch (_: IllegalArgumentException) {
        Untold()
    }).also { kept = it }

    private fun keep(new: Untold) {
        kept = new
        // Whole or not at all, as the phone may end the app at any time.
        val next = File("$file.new")
        next.writeText(ApiJson.encodeToString(new))
        next.renameTo(file)
    }

    /**
     * Sees what goes to the sites and comes back, whose names go by where they are: counts what someone does there, and
     * what goes wrong on the way while the phone is [online].
     */
    fun watching(sites: Map<String, String>, online: () -> Boolean) = Interceptor { chain ->
        val request = chain.request()
        val site = sites.entries.find { request.url.toString().startsWith(it.key) }?.value ?: "elsewhere"
        try {
            chain.proceed(request).also { response ->
                val done = "${request.method} ${request.url.encodedPath.removePrefix("/api/v1")}"
                if (response.isSuccessful) USES.find { (call) -> call.matches(done) }?.let { (_, name) -> count(name) }
                else if (response.code == 429 || response.code >= 500) count("failed.$site.${if (response.code == 429) "limited" else "down"}")
            }
        } catch (e: IOException) {
            // Nobody waits for it any more, or there is no network and that is no fault of anyone's.
            if (!chain.call().isCanceled() && online()) count("failed.$site.${why(e)}")
            throw e
        }
    }
}

private fun why(e: IOException) = when (e) {
    is Forbidden -> "forbidden"
    is UnknownHostException -> "dns"
    is InterruptedIOException -> "timeout"
    is SSLException -> "tls"
    is ConnectException -> "refused"
    else -> "broken"
}
