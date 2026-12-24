package cn.mousebaoyan.mousepocket.me

import cn.mousebaoyan.mousepocket.core.Site
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.Store
import cn.mousebaoyan.mousepocket.data.Sync
import cn.mousebaoyan.mousepocket.data.switch

class People(private val store: Store, private val forum: Site, private val sync: Sync) {
    suspend fun open(id: Int) {
        sync.fetch(false, Keys.user(id), ask = { forum.get<User>("/users/$id") }) { put(Keys.user(id), it) }
        store.trim("user:", 100)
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
