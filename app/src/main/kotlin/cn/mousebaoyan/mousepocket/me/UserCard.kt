package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.forum.roleName
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.EDGE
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
        Portrait(user?.value, writer.display_name, writer.avatar_url, writer.id, standingOf(writer.level, writer.role, writer.title), Modifier.padding(horizontal = 12.dp).clip(CARD).background(colors.ground))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
            user?.value?.let { FollowButton(it, Modifier.weight(1f), wide = true) }
            Pill("查看主页", { onClose(); navigator.open(Screen.User(writer.id)) }, Modifier.weight(1f), Look.QUIET, wide = true)
        }
    }
}

fun standingOf(level: Int, role: String, title: String): String = listOfNotNull(
    roleName(Writer(display_name = "", role = role)),
    "L$level".takeIf { role != "bot" },
    title.ifEmpty { null },
).joinToString("，")

/** Around words that lie on someone's own picture, whatever its colours. */
private val LocalHalo = compositionLocalOf<Shadow?> { null }

@Composable
private fun Said(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = colors.ink, lines: Int = Int.MAX_VALUE, weight: FontWeight? = null) =
    Words(text, modifier, style.copy(shadow = LocalHalo.current), color, lines, weight)

/**
 * Someone as others see them: on what they chose to stand before, out to its edges, and in what frame
 * (鼠洞's design §8.16). [name] and [avatar] are for until [user] is here.
 */
@Composable
fun Portrait(user: User?, name: String, avatar: String?, id: Int, standing: String, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null) {
    val behind = user?.background?.let { it.card_url?.let { url -> siteUrl(BuildConfig.FORUM, url) } ?: it.preset?.let { preset -> "file:///android_asset/backdrops/$preset.webp" } }
    Box(modifier.fillMaxWidth()) {
        if (behind != null) {
            AsyncImage(behind, null, Modifier.matchParentSize(), alpha = user.background_opacity / 100f, contentScale = ContentScale.Crop)
            // They are drawn for the light.
            if (colors.dark) Box(Modifier.matchParentSize().background(colors.card.copy(alpha = 0.55f)))
        }
        CompositionLocalProvider(LocalHalo provides if (behind != null) Shadow(colors.card, blurRadius = 16f) else null) {
            Column(Modifier.then(if (onOpen != null) Modifier.clickable(onClickLabel = "查看主页", onClick = onOpen) else Modifier).padding(horizontal = EDGE, vertical = 18.dp), Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp)) {
                        Avatar(user?.display_name ?: name, if (user != null) user.avatar_url else avatar, id, 64.dp)
                        user?.frame?.let { AsyncImage("file:///android_asset/frames/${it.key}.svg", null, Modifier.requiredSize(64.dp * 1.24f)) }
                    }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Said(user?.display_name ?: name, Type.title, lines = 2)
                        Said(standing, Type.small, color = colors.soft)
                    }
                }
                About(user)
            }
        }
    }
}

@Composable
private fun About(user: User?) {
    if (user == null) return
    if (user.members_only) return Said("TA 的内容仅成员可见，登录后可查看", Type.small, color = colors.soft)
    user.user_status?.let { Said("${it.emoji} ${it.text}", Type.small) }
    if (user.bio.isNotBlank()) Said(user.bio, Type.small, color = colors.soft)
    if (user.badges.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (badge in user.badges) Words("${MEDALS[badge.tier].orEmpty()} ${badge.name}", Modifier.background(colors.card.copy(alpha = 0.8f), CircleShape).border(1.dp, colors.edge, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), Type.tiny)
        }
    }
    // On a ground of its own, as the picture behind may be of any colour.
    Row(Modifier.fillMaxWidth().padding(top = 2.dp).background(if (LocalHalo.current != null) colors.card.copy(alpha = 0.82f) else colors.bubble, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 9.dp), Arrangement.SpaceBetween) {
        for ((label, count) in listOf("帖子" to user.stats.threads, "回复" to user.stats.posts, "获赞" to user.stats.likes, "被采纳" to user.stats.solved, "粉丝" to user.stats.followers)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Words("$count", style = Type.title.copy(fontFeatureSettings = "tnum"))
                Words(label, style = Type.tiny, color = colors.soft)
            }
        }
    }
}

val MEDALS = mapOf("gold" to "🥇", "silver" to "🥈", "bronze" to "🥉")

@Composable
fun FollowButton(user: User, modifier: Modifier = Modifier, wide: Boolean = false) {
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
    }, modifier, if (on) Look.DONE else Look.FILLED, wide = wide)
}
