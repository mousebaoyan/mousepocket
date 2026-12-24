package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.UserStats
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.roleName
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberKept
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.siteUrl
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/** Who someone is, without leaving the page. */
@Composable
fun UserCard(writer: Writer, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val navigator = LocalNavigator.current
    val user by rememberKept(Keys.user(writer.id))
    LaunchedEffect(writer.id) { pocket.scope.launch { pocket.people.open(writer.id) } }
    Sheet(onClose, full = true) {
        Column(Modifier.padding(bottom = 12.dp)) {
            Portrait(user?.value, writer.display_name, writer.avatar_url, writer.id, standingOf(writer.level, writer.role, writer.title), Modifier.padding(horizontal = 22.dp, vertical = 12.dp))
            Row(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(10.dp)) {
                user?.value?.let { FollowButton(it) }
                Pill("查看主页", { onClose(); navigator.open(Screen.User(writer.id)) }, look = Look.QUIET)
            }
        }
    }
}

fun standingOf(level: Int, role: String, title: String): String = listOfNotNull(
    roleName(Writer(display_name = "", role = role)),
    "L$level".takeIf { role != "bot" },
    title.ifEmpty { null },
).joinToString("，")

/** Someone as others see them: what they chose to stand before, and in what frame (鼠洞's design §8.16). */
@Composable
fun Portrait(user: User?, name: String, avatar: String?, id: Int, standing: String, modifier: Modifier = Modifier) {
    val behind = user?.background?.let { it.profile_url?.let { url -> siteUrl(BuildConfig.FORUM, url) } ?: it.preset?.let { preset -> "file:///android_asset/backdrops/$preset.webp" } }
    Column {
        // Words go under it rather than on it, as it may be of any colour.
        if (behind != null) AsyncImage(behind, null, Modifier.fillMaxWidth().height(96.dp), alpha = (user.background_opacity / 100f).coerceIn(0.2f, 1f), contentScale = ContentScale.Crop)
        Column(modifier, Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(62.dp)) {
                    Avatar(name, avatar, id, 62.dp)
                    user?.frame?.let { AsyncImage("file:///android_asset/frames/${it.key}.svg", null, Modifier.requiredSize(62.dp * 1.24f)) }
                }
                Column(Modifier.weight(1f)) {
                    Words(name, style = Type.title, lines = 2)
                    Words(standing, style = Type.small, color = colors.soft)
                }
            }
            About(user)
        }
    }
}

@Composable
private fun About(user: User?) {
    if (user == null) return
    if (user.members_only) return Words("TA 的内容仅成员可见，登录后可查看", style = Type.small, color = colors.soft)
    user.user_status?.let { Words("${it.emoji} ${it.text}", style = Type.small) }
    if (user.bio.isNotBlank()) Words(user.bio, style = Type.small, color = colors.soft)
    if (user.badges.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (badge in user.badges) Words(
                "${TIERS[badge.tier].orEmpty()} ${badge.name}", Modifier.border(1.dp, colors.line, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), Type.tiny,
            )
        }
    }
    Numbers(user.stats)
}

private val TIERS = mapOf("gold" to "🥇", "silver" to "🥈", "bronze" to "🥉")

@Composable
private fun Numbers(stats: UserStats) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for ((label, count) in listOf("帖子" to stats.threads, "回复" to stats.posts, "获赞" to stats.likes, "被采纳" to stats.solved, "粉丝" to stats.followers)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Words("$count", weight = FontWeight.SemiBold)
                Words(label, style = Type.tiny, color = colors.soft)
            }
        }
    }
}

@Composable
fun FollowButton(user: User) {
    val pocket = LocalContext.current.pocket
    val signIn = rememberSignIn()
    val me by pocket.account.me.collectAsStateWithLifecycle()
    if (me?.id == user.id) return
    val on = user.followed == true
    Pill(if (on) "已关注" else "关注", {
        signIn.then {
            pocket.scope.launch { pocket.people.follow(user, !on) }
            if (!on) pocket.asking.value = Kind.THREAD
        }
    }, look = if (on) Look.PICKED else Look.FILLED)
}
