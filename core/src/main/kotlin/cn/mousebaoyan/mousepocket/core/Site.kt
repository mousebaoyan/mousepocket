package cn.mousebaoyan.mousepocket.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.serializer
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.coroutines.executeAsync
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** What a site says when it turns a request down: [message] is written for people. */
class ApiException(
    val status: Int,
    val code: String,
    override val message: String,
    val retryAfterSeconds: Long?,
    /** What came beside the error, such as where a merged thread went. */
    val details: JsonObject,
) : Exception(message)

val ApiJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

private val THREAD = Regex("""^/api/v1/threads/(\d+)(?:/|$)""")
private val JSON = "application/json".toMediaType()
private val EMPTY = ByteArray(0).toRequestBody()

/** Nothing came back from a site that can be used: no answer, one of what stands in front of it, or one this version can't read. */
class Unreachable(val site: Site, cause: Exception? = null) : IOException("${site.origin} can't be reached", cause)

/** The phone keeps the app off the network, by a switch of its own that says nothing of being online. */
class Forbidden(cause: SecurityException) : UnknownHostException("The phone allows no network") {
    init {
        initCause(cause)
    }
}

/** Looks names up as the [system] does, which takes a phone's refusal for a mistake of the app's and would end it. */
class PhoneDns(private val system: Dns = Dns.SYSTEM) : Dns {
    override fun lookup(hostname: String): List<InetAddress> = try {
        system.lookup(hostname)
    } catch (e: SecurityException) {
        throw Forbidden(e)
    }
}

private fun Request.Builder.ahead() = header("Sec-Purpose", "prefetch")

/** While the app isn't [visible] nobody looks at what it fetches, which the sites are told too: 鼠洞 takes only what is looked at for a visit (its docs/design.md §6.8). */
fun outOfSight(visible: () -> Boolean) = Interceptor { chain ->
    val request = chain.request()
    chain.proceed(if (visible() || request.method != "GET") request else request.newBuilder().ahead().build())
}

/** One of the group's sites and its API. [holds] is what of the app comes from there, for people. */
class Site(val origin: String, val holds: String, private val client: OkHttpClient) {
    /** As sites are told apart in news, with its port when that isn't the usual one. */
    val host: String = origin.substringAfter("://")

    /**
     * Of threads opened by a link the bot sent in a group, the end of that link: with it 鼠洞 shows the
     * thread to someone signed out (its docs/api.md §1).
     */
    val passes = ConcurrentHashMap<Int, String>()

    private fun request(url: HttpUrl): Request.Builder {
        val request = Request.Builder().url(url)
        val thread = THREAD.find(url.encodedPath)?.groupValues?.get(1)?.toIntOrNull()
        passes[thread ?: return request]?.let { request.header("X-Pass", "$thread.$it") }
        return request
    }

    fun url(path: String, vararg query: Pair<String, Any?>): HttpUrl =
        "$origin$path".toHttpUrl().newBuilder().apply {
            for ((name, value) in query) for (one in value as? List<*> ?: listOfNotNull(value)) addQueryParameter(name, one.toString())
        }.build()

    /** [ahead]: nobody has asked for it yet, which the site is told, as browsers do of a page they fetch ahead. */
    suspend inline fun <reified T> get(path: String, vararg query: Pair<String, Any?>, ahead: Boolean = false): T =
        read(serializer<T>(), getText(url("/api/v1$path", *query), ahead))

    /** What was asked for, out of [answer]. A site that has moved on from this version must not end the app, or it couldn't be updated. */
    fun <T> read(type: DeserializationStrategy<T>, answer: String): T = try {
        ApiJson.decodeFromString(type, answer)
    } catch (e: RuntimeException) {
        // It isn't JSON, or not of this type, or has a day in it that is none.
        throw Unreachable(this, e)
    }

    suspend fun getText(url: HttpUrl, ahead: Boolean = false): String =
        text(request(url).apply { if (ahead) ahead() }.build())

    /** The answer and its tag, or null while it is still what was tagged [etag]. */
    suspend fun getUnlessSame(path: String, etag: String?, vararg query: Pair<String, Any?>): Pair<String, String?>? {
        val request = request(url("/api/v1$path", *query))
        if (etag != null) request.header("If-None-Match", etag)
        return answer(request.build()) { if (it.code == 304) null else it.checked() to it.header("ETag") }
    }

    /** [key] has the site do it once, however often it is sent. */
    suspend fun write(method: String, path: String, body: JsonElement? = null, key: String? = null): String {
        val content = body?.toString()?.toRequestBody(JSON) ?: EMPTY
        return write(method, path, content, key)
    }

    suspend fun write(method: String, path: String, body: RequestBody, key: String? = null): String {
        val request = Request.Builder().url(url("/api/v1$path")).method(method, body)
            // The sites turn down forms, and writes without a body, that don't say they come from there.
            .header("Origin", origin)
        if (key != null) request.header("Idempotency-Key", key)
        return text(request.build())
    }

    /**
     * What the site has to say as it happens, as (event, data): ends with an exception when the line
     * breaks. [silence] is how long it may say nothing, its heartbeat and some.
     */
    fun stream(path: String, silence: Long, vararg query: Pair<String, Any?>): Flow<Pair<String, String>> = callbackFlow {
        val patient = client.newBuilder().readTimeout(silence, TimeUnit.SECONDS).build()
        val request = request(url("/api/v1$path", *query)).header("Accept", "text/event-stream").build()
        val source = EventSources.createFactory(patient).newEventSource(
            request,
            object : EventSourceListener() {
                override fun onOpen(eventSource: EventSource, response: Response) {
                    trySend("open" to "")
                }

                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    trySend((type ?: "message") to data)
                }

                override fun onClosed(eventSource: EventSource) {
                    close(IOException("The stream ended"))
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    close(
                        if (response != null && !response.isSuccessful) ApiException(response.code, "http_${response.code}", "连接被拒绝", null, JsonObject(emptyMap()))
                        else IOException("The stream broke", t),
                    )
                }
            },
        )
        awaitClose { source.cancel() }
    }

    private suspend fun text(request: Request): String = answer(request) { it.checked() }

    private suspend fun <T> answer(request: Request, read: (Response) -> T): T = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).executeAsync().use { response ->
                // The API's own errors are JSON; anything else is the proxy, saying the site is down.
                if (response.code in 502..504 && response.body.contentType()?.subtype != "json") throw Unreachable(this@Site)
                read(response)
            }
        } catch (e: IOException) {
            throw e as? Unreachable ?: Unreachable(this@Site, e)
        }
    }
}

/** Runs all of these, each to its end whatever becomes of the others; then throws what went wrong first. */
suspend fun together(vararg tasks: suspend () -> Unit) {
    val failures = coroutineScope {
        tasks.map { task ->
            async {
                try {
                    task()
                    null
                } catch (e: Unreachable) {
                    e
                } catch (e: ApiException) {
                    e
                }
            }
        }.awaitAll()
    }
    failures.firstNotNullOfOrNull { it }?.let { throw it }
}

private fun Response.checked(): String {
    val text = body.string()
    if (isSuccessful) return text
    val answer = runCatching { ApiJson.parseToJsonElement(text).jsonObject }.getOrDefault(JsonObject(emptyMap()))
    val error = answer["error"] as? JsonObject
    fun said(name: String) = (error?.get(name) as? JsonPrimitive)?.content
    throw ApiException(
        status = code,
        code = said("code") ?: "http_$code",
        message = said("message") ?: if (code >= 500) "网站暂时出错，请稍后重试" else "请求失败（$code）",
        retryAfterSeconds = header("Retry-After")?.toLongOrNull(),
        details = answer,
    )
}

fun json(vararg fields: Pair<String, Any?>) = JsonObject(fields.associate { (name, value) -> name to element(value) })

private fun element(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is Boolean -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is String -> JsonPrimitive(value)
    is List<*> -> JsonArray(value.map(::element))
    else -> error("Not JSON: ${value::class}")
}
