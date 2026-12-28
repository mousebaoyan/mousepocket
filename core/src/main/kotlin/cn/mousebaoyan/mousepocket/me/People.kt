package cn.mousebaoyan.mousepocket.me

import cn.mousebaoyan.mousepocket.core.About
import cn.mousebaoyan.mousepocket.core.Digest
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Showcase
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.WonBadge
import cn.mousebaoyan.mousepocket.core.json
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.switch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject

class People(private val store: Store, private val forum: Site, private val sync: Sync) {
    suspend fun open(id: Int) {
        sync.fetchShared(Keys.user(id), ask = { forum.get<User>("/users/$id") }) { put(Keys.user(id), it) }
        store.trim("user:", 100)
    }

    /** The rest of their page, which a card has no use for. */
    suspend fun look(id: Int) = coroutineScope {
        val showcase = async { forum.get<Showcase>("/users/$id/showcase") }
        val digest = async { forum.get<Digest>("/users/$id/summary") }
        val badges = async { forum.get<Items<WonBadge>>("/users/$id/badges").items }
        store.put(Keys.about(id), About(showcase.await(), digest.await(), badges.await()))
        store.trim("about:", 50)
    }

    suspend fun follow(user: User, on: Boolean) = sync.act {
        update(Keys.user(user.id)) { it.copy(followed = on, stats = it.stats.copy(followers = it.stats.followers + if (on) 1 else -1)) }
        send(switch("/users/${user.id}/follow", on), Keys.user(user.id))
    }

    suspend fun endorse(user: User, on: Boolean) = sync.act {
        update(Keys.user(user.id)) { it.copy(endorsed = on, stats = it.stats.copy(endorsements = it.stats.endorsements + if (on) 1 else -1)) }
        send(switch("/users/${user.id}/endorsement", on), Keys.user(user.id))
    }

    // ---- What moderators and admins can do about someone; how they are then is asked again

    /** A `mute` or a `ban`, [until] when, or for good. */
    suspend fun restrict(id: Int, type: String, until: Long?, reason: String) = manage(id, "PUT", "/users/$id/restriction", json("type" to type, "until" to until, "reason" to reason))

    suspend fun lift(id: Int) = manage(id, "DELETE", "/users/$id/restriction", json())

    /** Null goes by what they are in the group again. */
    suspend fun setRole(id: Int, role: String?) = manage(id, "PATCH", "/users/$id", json("role" to role))

    /** [locked] it stays, whatever they do. */
    suspend fun setLevel(id: Int, level: Int, locked: Boolean) = manage(id, "PUT", "/users/$id/level", json("level" to level, "locked" to locked))

    /** Their `background`, `status` or `showcase`, where that isn't fit to be seen. */
    suspend fun clear(id: Int, item: String, reason: String) {
        manage(id, "DELETE", "/users/$id/customization/$item", json("reason" to reason))
        if (item == "showcase") look(id)
    }

    private suspend fun manage(id: Int, method: String, path: String, body: JsonObject) {
        forum.write(method, path, body)
        open(id)
    }
}
