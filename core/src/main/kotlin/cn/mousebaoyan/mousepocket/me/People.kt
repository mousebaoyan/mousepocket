package cn.mousebaoyan.mousepocket.me

import cn.mousebaoyan.mousepocket.core.About
import cn.mousebaoyan.mousepocket.core.Digest
import cn.mousebaoyan.mousepocket.core.Items
import cn.mousebaoyan.mousepocket.core.Showcase
import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.WonBadge
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.switch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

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
}
