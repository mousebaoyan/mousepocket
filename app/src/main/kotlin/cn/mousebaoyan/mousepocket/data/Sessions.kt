package cn.mousebaoyan.mousepocket.data

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.PhoneDns
import java.util.concurrent.TimeUnit
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

/**
 * The cookies of the group's sites, kept by the app rather than a WebView: touching that one loads a
 * whole browser (docs/design.md §6). Those that last are written down; the rest, such as a login's
 * under way, are gone with the process.
 */
class Sessions(context: Context) : Interceptor {
    private val saved = context.getSharedPreferences("sessions", Context.MODE_PRIVATE)
    private val cookies = mutableMapOf<String, Cookie>()
    // Goes up as they are cleared, so that what answers a request from before brings nothing back.
    private var cleared = 0

    init {
        for ((name, value) in saved.all) {
            val (site, text) = (value as String).split('\n', limit = 2)
            Cookie.parse(site.toHttpUrl(), text)?.let { cookies[name] = it }
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val (before, own) = synchronized(this) { cleared to of(request.url) }
        val response = chain.proceed(if (own.isEmpty()) request else request.newBuilder().header("Cookie", own.joinToString("; ") { "${it.name}=${it.value}" }).build())
        val given = Cookie.parseAll(request.url, response.headers)
        if (given.isNotEmpty()) synchronized(this) { if (cleared == before) save(request.url, given) }
        return response
    }

    // In development both sites are on localhost, so the port tells them apart.
    private fun place(url: HttpUrl) = "${url.host}:${url.port} "

    private fun save(url: HttpUrl, given: List<Cookie>) = saved.edit {
        for (cookie in given) {
            val name = place(url) + cookie.name
            if (cookie.expiresAt < System.currentTimeMillis()) {
                cookies.remove(name)
                remove(name)
            } else {
                cookies[name] = cookie
                if (cookie.persistent) putString(name, "$url\n$cookie")
            }
        }
    }

    /** What a request to this address takes along. */
    @Synchronized
    fun of(url: HttpUrl): List<Cookie> = cookies.filterKeys { it.startsWith(place(url)) }.values.filter { it.matches(url) }

    @Synchronized
    fun clear() {
        cleared++
        cookies.clear()
        saved.edit { clear() }
    }
}

/** 鼠兜 and the phone, as the forum lists devices: Mousepocket/1.0 (Android 16; Xiaomi 17). */
val USER_AGENT: String = run {
    // Only what a header may hold, and none of what ends the list the site reads.
    val phone = phoneName().filter { it in ' '..'~' && it != ')' && it != ';' }.ifBlank { "Android" }
    "Mousepocket/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE}; $phone)"
}

private fun phoneName(): String {
    val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    return if (Build.MODEL.startsWith(maker, ignoreCase = true)) Build.MODEL else "$maker ${Build.MODEL}"
}

/** What goes to the sites and comes back goes by [others] too. */
fun httpClient(sessions: Sessions, vararg others: Interceptor): OkHttpClient {
    val signed = Interceptor { chain -> chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build()) }
    return OkHttpClient.Builder().dns(PhoneDns())
        .addInterceptor(signed)
        .apply { others.forEach(::addInterceptor) }
        // Between redirects too, as signing in to 鼠钟 goes by several.
        .addNetworkInterceptor(sessions)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}
