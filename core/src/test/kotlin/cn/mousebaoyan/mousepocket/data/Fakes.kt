package cn.mousebaoyan.mousepocket.data

import cn.mousebaoyan.mousepocket.core.Site
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.joinAll
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient

/** SQLite, as the phone has it. */
class MemoryDb : Db {
    private val connection = DriverManager.getConnection("jdbc:sqlite::memory:").apply { createStatement().use { TABLES.forEach(it::execute) } }

    override fun <T> transaction(work: () -> T): T {
        connection.autoCommit = false
        try {
            return work().also { connection.commit() }
        } catch (e: Throwable) {
            connection.rollback()
            throw e
        } finally {
            connection.autoCommit = true
        }
    }

    override fun run(sql: String, vararg with: Any?): Int = connection.prepareStatement(sql).use { statement ->
        with.forEachIndexed { i, value -> statement.setObject(i + 1, value) }
        statement.executeUpdate()
    }

    override fun <T> rows(sql: String, vararg with: String, read: (Db.Row) -> T): List<T> = connection.prepareStatement(sql).use { statement ->
        with.forEachIndexed { i, value -> statement.setString(i + 1, value) }
        statement.executeQuery().use { rows -> buildList { while (rows.next()) add(read(Here(rows))) } }
    }

    override fun text(sql: String, with: String): String? = connection.prepareStatement(sql).use { statement ->
        statement.setString(1, with)
        statement.executeQuery().use { if (it.next()) it.getString(1) else null }
    }

    private class Here(private val rows: ResultSet) : Db.Row {
        /** As on the phone, where a row is no longer than two megabytes. */
        override fun text(at: Int): String? = rows.getString(at + 1)?.also { check(it.length < 2_000_000) { "Row too big to fit into CursorWindow" } }
        override fun number(at: Int): Long = rows.getLong(at + 1)
    }
}

/** A site that has [heard] all it was asked, and [says] what a test has it say: a status and JSON, or null to break off. */
class FakeSite(holds: String, private val says: FakeSite.(what: String, body: String) -> Pair<Int, String>?) {
    val heard = CopyOnWriteArrayList<String>()
    val keys = CopyOnWriteArrayList<String>()
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val what = "${request.method} ${request.target.removePrefix("/api/v1")}"
                val body = request.body?.utf8().orEmpty()
                heard += what
                request.headers["Idempotency-Key"]?.let(keys::add)
                val (status, answer) = says(what, body) ?: return MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
                return MockResponse.Builder().code(status).body(answer).addHeader("Content-Type", "application/json").apply { if (status == 429) addHeader("Retry-After", 1) }.build()
            }
        }
        start()
    }
    val site = Site(server.url("/").toString().trimEnd('/'), holds, OkHttpClient.Builder().retryOnConnectionFailure(false).build())

    fun close() = server.close()
}

fun refused(status: Int, code: String, more: String = "") = status to """{"error":{"code":"$code","message":"不行：$code"}$more}"""

/** Until nothing goes on in it any more. */
suspend fun Stay.quiet() {
    while (true) now.value.children.toList().ifEmpty { return }.joinAll()
}
