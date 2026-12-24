package cn.mousebaoyan.mousepocket.library

import cn.mousebaoyan.mousepocket.core.ApiJson
import cn.mousebaoyan.mousepocket.core.HomeContent
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.data.Key
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val DAY = 86_400L

private const val LIST = "/app.json"

private fun bodyOf(path: String) = path.trimEnd('/') + ".json"

/**
 * What the main site has: the year's calendar, what there is to read, the groups to join. It is slow to
 * reach from here, so all of it came with the app: [packed] is one of its files as it was then, or null.
 */
class Library(private val store: Store, private val home: Site, private val packed: (file: String) -> String?) {
    private val first by lazy { came(Keys.home, LIST)!! }

    val content: StateFlow<HomeContent> by store.held(store.watch(Keys.home).map { it?.takeIf(store::isWhole)?.value ?: first })

    private fun <T> came(key: Key<T>, file: String): T? = packed(file)?.let { ApiJson.decodeFromString(key.serializer, it) }

    suspend fun refresh() = fetch(Keys.home, LIST)

    /** Something to read, by its address on the site; null until it is here. */
    fun <T> reading(key: Key<T>, path: String): Flow<T?> =
        store.watch(key).map { it?.takeIf(store::isWhole)?.value ?: came(key, bodyOf(path)) }.flowOn(Dispatchers.IO)

    suspend fun <T> open(key: Key<T>, path: String) = fetch(key, bodyOf(path))

    /** What was written since the app was built, before any of it is opened. The rest is looked at again as it is. */
    suspend fun fetchAhead() {
        val all = content.value
        suspend fun <T> have(key: Key<T>, path: String) { if (reading(key, path).first() == null) open(key, path) }
        for (it in all.experiences) have(Keys.story(it.url), it.url)
        for (it in all.resources) have(Keys.tool(it.url), it.url)
        for (it in all.talks) have(Keys.recording(it.url), it.url)
    }

    private val going = ConcurrentHashMap<String, Mutex>()

    /** It changes every few days at most. What is on its way already is waited for. */
    private suspend fun <T> fetch(key: Key<T>, path: String) = going.getOrPut(key.name) { Mutex() }.withLock {
        if (!store.isFresh(key, DAY)) store.put(key, ApiJson.decodeFromString(key.serializer, home.getText(home.url(path))))
    }
}
