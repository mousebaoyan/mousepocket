package cn.mousebaoyan.mousepocket.forum

private const val READ_MS = 2000L
private const val IDLE_MS = 3 * 60_000L
private const val REPORT_MS = 60_000L

/**
 * What is read of a thread, and for how long, which levels go by, counted as the site's own pages do (鼠洞's design §8.9): a floor
 * once it has been in sight for two seconds, and the time while someone does something now and then. [tell] has it each minute and
 * as they leave, every floor once. The times are in milliseconds of one clock.
 */
class Reading(private val tell: (floors: List<Pair<Int, Int>>, seconds: Int) -> Unit) {
    private val seen = HashMap<Int, Long>()
    private val read = HashSet<Int>()
    private val fresh = sortedSetOf<Int>()
    private var millis = 0L
    private var at = 0L
    private var told = 0L
    private var active = 0L
    private var did: Any? = null

    /** Someone looks at it, or looks again. */
    fun start(now: Long) {
        at = now
        told = now
        active = now
    }

    /** The floors [inSight] since the last look, without those read before; [doing] is something else each time they have done something. */
    fun look(now: Long, inSight: List<Int>, doing: Any) {
        val passed = now - at
        at = now
        if (doing != did) active = now
        did = doing
        if (now - active < IDLE_MS) millis += passed
        for (floor in inSight) if (floor !in read) {
            val time = seen.merge(floor, passed, Long::plus)!!
            if (time < READ_MS) continue
            read += floor
            fresh += floor
        }
        if (now - told >= REPORT_MS) stop(now)
    }

    /** They look no longer, or for a minute already. */
    fun stop(now: Long) {
        val seconds = (millis / 1000).toInt()
        if (fresh.isEmpty() && seconds == 0) return
        val floors = merge(fresh.map { it to it })
        fresh.clear()
        millis -= seconds * 1000L
        told = now
        tell(floors, seconds)
    }
}
