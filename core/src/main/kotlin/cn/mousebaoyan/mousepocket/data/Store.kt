package cn.mousebaoyan.mousepocket.data

import cn.mousebaoyan.mousepocket.core.ApiJson
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.serializer

private const val RECENT = 80

fun now(): Long = System.currentTimeMillis() / 1000

/** What is kept under a name. [mine] goes when the account signs out; the rest is anyone's. */
class Key<T>(val name: String, val mine: Boolean, val serializer: KSerializer<T>)

inline fun <reified T> key(name: String, mine: Boolean = true) = Key<T>(name, mine, serializer())

/** [at] is when it came from the site, and [tag] the site's name for that version of it. */
data class Kept<T>(val value: T, val at: Long, val tag: String? = null)

/**
 * Something to tell a site. With a [slot], what it says replaces what is waiting under the same one:
 * liked and taken back offline is only taken back. Without, it is something written, sent once under
 * [once] however often the connection breaks. Of those in one [line], none overtakes another.
 * [over] names what it changed here, which the site doesn't have so until it is told.
 */
@Serializable
data class Write(
    val toClock: Boolean = false,
    val method: String,
    val path: String,
    val body: JsonElement? = null,
    val slot: String? = null,
    val once: String? = if (slot == null) UUID.randomUUID().toString() else null,
    val line: String = path,
    val over: List<String> = emptyList(),
)

/** Something that is or isn't so: [on] puts it, and otherwise it is taken away. */
fun switch(path: String, on: Boolean, body: JsonElement? = null, toClock: Boolean = false, line: String = path) =
    Write(toClock, if (on) "PUT" else "DELETE", path, body.takeIf { on }, slot = path, line = line)

/** [error] is why the site wouldn't take something written, which waits for its author to decide. */
data class Waiting(val id: Long, val write: Write, val at: Long, val error: String? = null)

/**
 * Everything pages show, as the sites last gave it, and what the sites have yet to be told
 * (docs/design.md §4.2, §4.4). Pages watch a key and whoever fetches puts it, so what is kept shows at
 * once and what is new replaces it in place. [since] is when this version of the app came to the phone.
 */
class Store(private val db: Db, private val always: CoroutineScope, private val since: Long = 0) {
    // One thread takes every turn, so a change always builds on the one before.
    private val turns = Dispatchers.IO.limitedParallelism(1)
    private val live = ConcurrentHashMap<String, WeakReference<MutableStateFlow<Kept<*>?>>>()
    // Those used last stay in memory though no page shows them, so that coming back to one takes no time.
    private val recent = object : LinkedHashMap<String, Any>(RECENT * 2, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Any>) = size > RECENT
    }
    private val unsent = MutableStateFlow(readUnsent())

    /** What the sites have yet to be told, oldest first. */
    val waiting: StateFlow<List<Waiting>> = unsent

    // How often the account has changed, and what is kept under each name.
    private var owner = 0
    private val changes = HashMap<String, Int>()

    fun <T> watch(key: Key<T>): Flow<Kept<T>?> = flow { emitAll(withContext(turns) { flowOf(key) }) }

    suspend fun <T> get(key: Key<T>): Kept<T>? = withContext(turns) { flowOf(key).value }

    /** An earlier version of the app left out what it didn't know of, which the site won't send again by itself. */
    fun isWhole(kept: Kept<*>) = kept.at >= since

    /** Whether what is kept came within the last [seconds], and needn't be asked for again. */
    suspend fun isFresh(key: Key<*>, seconds: Long): Boolean = get(key)?.let { isWhole(it) && it.at >= now() - seconds } == true

    /** Reads these before anything asks, so that pages find them in memory. */
    fun warm(vararg keys: Key<*>) = runBlocking(turns) { for (key in keys) flowOf(key) }

    /** What is in memory already, without waiting for the rest. */
    @Suppress("UNCHECKED_CAST")
    fun <T> peek(key: Key<T>): Kept<T>? = live[key.name]?.get()?.value as Kept<T>?

    /** What [flow] makes of what is kept, at hand for pages to start with and never of someone who left. The first to ask waits for it, which takes a moment. */
    fun <T> held(flow: Flow<T>): Lazy<StateFlow<T>> = lazy { flow.stateIn(always, SharingStarted.Eagerly, runBlocking { flow.first() }) }

    /** All of [work] is written at once or not at all, and shown only then. Nothing else comes in between. */
    suspend fun <R> turn(work: Turn.() -> R): R = withContext(turns) {
        val turn = Turn()
        db.transaction { turn.work() }.also { turn.show() }
    }

    suspend fun <T> put(key: Key<T>, value: T, tag: String? = null) = turn { put(key, value, tag) }

    suspend fun <T> update(key: Key<T>, none: T? = null, change: (T) -> T) = turn { update(key, none, change) }

    /** The site says that what is kept is still so. */
    suspend fun confirm(key: Key<*>) = turn { confirm(key) }

    suspend fun remove(key: Key<*>) = turn { remove(key) }

    /** All but the latest [keep] of those whose names start so. */
    suspend fun trim(prefix: String, keep: Int) = withContext(turns) {
        db.run("DELETE FROM kept WHERE name GLOB ? AND name NOT IN (SELECT name FROM kept WHERE name GLOB ? ORDER BY at DESC LIMIT ?)", "$prefix*", "$prefix*", keep)
    }

    /**
     * Keeps what a site answers, unless someone signed in or out while it was on its way: then it is nobody's.
     * Where one of [over] was changed meanwhile, as by something done here, the answer doesn't know of that
     * and isn't kept either: false, for it to be asked again.
     */
    suspend fun <T> take(vararg over: Key<*>, ask: suspend () -> T, keep: Turn.(T) -> Unit): Boolean {
        fun now() = over.map { changes[it.name] }
        val (whose, before) = withContext(turns) { owner to now() }
        val answer = ask()
        return turn {
            if (owner != whose) return@turn true
            (now() == before).also { if (it) keep(answer) }
        }
    }

    inner class Turn internal constructor() {
        private val changed = LinkedHashMap<String, Kept<*>?>()
        private val shown = mutableListOf<() -> Unit>()
        private var told = false

        @Suppress("UNCHECKED_CAST")
        fun <T> get(key: Key<T>): Kept<T>? = if (key.name in changed) changed[key.name] as Kept<T>? else flowOf(key).value

        fun <T> put(key: Key<T>, value: T, tag: String? = null, at: Long = now()) {
            db.run(
                "INSERT OR REPLACE INTO kept (name, mine, value, at, tag) VALUES (?, ?, ?, ?, ?)",
                key.name, if (key.mine) 1 else 0, ApiJson.encodeToString(key.serializer, value), at, tag,
            )
            set(key, Kept(value, at, tag))
        }

        fun <T> confirm(key: Key<T>) {
            val kept = get(key)?.copy(at = now()) ?: return
            db.run("UPDATE kept SET at = ? WHERE name = ?", kept.at, key.name)
            set(key, kept)
        }

        private fun <T> set(key: Key<T>, kept: Kept<T>) {
            changed[key.name] = kept
            shown += { flowOf(key) { kept }.value = kept }
        }

        /** Changes what is kept, as when something is liked. Nothing is kept yet: starts from [none], or leaves it so. */
        fun <T> update(key: Key<T>, none: T? = null, change: (T) -> T) {
            val old = get(key) ?: none?.let { Kept(it, now()) } ?: return
            val new = change(old.value)
            if (new != old.value) put(key, new, old.tag, old.at)
        }

        private fun <T> all(first: Key<T>) = db.rows("SELECT name FROM kept WHERE name GLOB ?", "${first.name}*") { it.text(0)!! }.map { Key(it, first.mine, first.serializer) }

        /** Each of those whose names start with that of [first]. */
        fun <T> updateAll(first: Key<T>, change: (T) -> T) = all(first).forEach { update(it, change = change) }
        fun removeAll(first: Key<*>) = all(first).forEach(::remove)

        fun remove(key: Key<*>) {
            db.run("DELETE FROM kept WHERE name = ?", key.name)
            gone(key.name)
        }

        private fun gone(name: String) {
            changed[name] = null
            shown += { live[name]?.get()?.value = null }
        }

        /** To be sent once it can be, after what waits already; [over] is what was changed here for it. */
        fun send(write: Write, vararg over: Key<*>) {
            // One in the same slot makes way for it, and it goes to the end.
            db.run("INSERT OR REPLACE INTO outbox (write, slot, at) VALUES (?, ?, ?)", ApiJson.encodeToString(write.copy(over = over.map { it.name })), write.slot, now())
            told = true
        }

        /** What waits, as it was before this turn. */
        val waiting: List<Waiting> get() = unsent.value

        /** It is sent, or not to be: false when it wasn't waiting any more. */
        fun drop(id: Long): Boolean = db.run("DELETE FROM outbox WHERE id = ?", id).also { told = true } > 0

        /** With an [error] it waits for its author; without, it is to be sent as if written now. */
        fun mark(id: Long, error: String?) {
            if (error == null) db.run("UPDATE outbox SET error = NULL, at = ? WHERE id = ?", now(), id) else db.run("UPDATE outbox SET error = ? WHERE id = ?", error, id)
            told = true
        }

        /** It is to go elsewhere, and waits as it did. */
        fun redirect(id: Long, path: String) {
            val write = waiting.find { it.id == id }?.write ?: return
            db.run("UPDATE outbox SET write = ? WHERE id = ?", ApiJson.encodeToString(write.copy(path = path, line = path)), id)
            told = true
        }

        /** What is on its way from the sites is nobody's to keep any more. */
        fun disown() {
            owner++
        }

        /** Signed out, or in as someone else: nothing of the last one stays. */
        fun forgetMine() {
            disown()
            val names = db.rows("SELECT name FROM kept WHERE mine = 1") { it.text(0)!! }
            db.run("DELETE FROM kept WHERE mine = 1")
            names.forEach(::gone)
            db.run("DELETE FROM outbox")
            told = true
        }

        internal fun show() {
            for (name in changed.keys) changes[name] = (changes[name] ?: 0) + 1
            shown.forEach { it() }
            if (told) unsent.value = readUnsent()
        }
    }

    private fun <T> flowOf(key: Key<T>, first: () -> Kept<T>? = { read(key) }): MutableStateFlow<Kept<T>?> {
        // A name always has one type, so the flow under it is of that.
        @Suppress("UNCHECKED_CAST")
        val flow = live[key.name]?.get() as MutableStateFlow<Kept<T>?>? ?: MutableStateFlow(first()).also { live[key.name] = WeakReference(it as MutableStateFlow<Kept<*>?>) }
        recent[key.name] = flow
        return flow
    }

    private fun <T> read(key: Key<T>): Kept<T>? {
        val (at, tag) = db.rows("SELECT at, tag FROM kept WHERE name = ?", key.name) { it.number(0) to it.text(1) }.firstOrNull() ?: return null
        // Kept by a version of the app that had it otherwise: fetched again.
        return runCatching { ApiJson.decodeFromString(key.serializer, value(key.name)) }.getOrNull()?.let { Kept(it, at, tag) }
    }

    private fun value(name: String) = db.text("SELECT value FROM kept WHERE name = ?", name)!!

    private fun write(id: Long) = db.text("SELECT write FROM outbox WHERE id = ?", "$id")!!

    /** Everything written here and not sent yet, as it is kept. */
    suspend fun written(): List<String> = withContext(turns) {
        db.rows("SELECT name FROM kept WHERE name GLOB 'draft:*' OR name GLOB 'edit:*'") { it.text(0)!! }.map(::value) + db.rows("SELECT id FROM outbox") { it.number(0) }.map(::write)
    }

    private fun readUnsent(): List<Waiting> = db.rows("SELECT id, at, error FROM outbox ORDER BY id") { Triple(it.number(0), it.number(1), it.text(2)) }
        .map { (id, at, error) -> Waiting(id, ApiJson.decodeFromString(write(id)), at, error) }
}
