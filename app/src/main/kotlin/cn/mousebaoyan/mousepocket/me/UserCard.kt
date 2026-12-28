package cn.mousebaoyan.mousepocket.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.User
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.timeLeft
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.forum.roleName
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Kind
import cn.mousebaoyan.mousepocket.ui.Avatar
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.Drawing
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Navigator
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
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
    Sheet(onClose, foot = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            user?.value?.let { FollowButton(it, Modifier.weight(1f), wide = true) }
            Pill("查看主页", { onClose(); navigator.open(Screen.User(writer.id)) }, Modifier.weight(1f), Look.QUIET, wide = true)
        }
    }) {
        Portrait(user?.value, writer.display_name, writer.avatar_url, writer.id, standingOf(writer.level, writer.role, writer.title), Modifier.padding(horizontal = 22.dp).clip(CARD).background(colors.ground), onFigure = { onClose(); navigator.openFigure(writer.id, it) })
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
 * (鼠洞's design §8.16). [name] and [avatar] are for until [user] is here; [onFigure] is
 * asked for the part of their page one of their figures counts, or for their followers.
 */
@Composable
fun Portrait(user: User?, name: String, avatar: String?, id: Int, standing: String, modifier: Modifier = Modifier, onFigure: ((Part?) -> Unit)? = null, onOpen: (() -> Unit)? = null) {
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
                        user?.frame?.let { Drawing("frames/${it.key}.svg", Modifier.requiredSize(64.dp * 1.24f)) }
                    }
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Said(user?.display_name ?: name, Type.title, lines = 2)
                        Said(standing, Type.small, color = colors.soft)
                    }
                }
                About(user, onFigure)
            }
        }
    }
}

@Composable
private fun About(user: User?, onFigure: ((Part?) -> Unit)?) {
    if (user == null) return
    // The forum tells only those who can change that.
    user.restriction?.takeIf { (it.until ?: Long.MAX_VALUE) > now() }?.let { held ->
        val what = if (held.type == "ban") "封禁" else "禁言"
        Said(held.until?.let { "${what}中，${timeLeft(it, now())}后解除" } ?: "已永久$what", Type.small, color = colors.red)
    }
    user.user_status?.let { Said("${it.emoji} ${it.text}", Type.small) }
    if (user.bio.isNotBlank()) Said(user.bio, Type.small, color = colors.soft)
    if (user.badges.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (badge in user.badges) BadgeTag(badge, if (LocalHalo.current != null) colors.card.copy(alpha = 0.85f) else colors.bubble)
        }
    }
    val me by LocalContext.current.pocket.account.me.collectAsStateWithLifecycle()
    // On a ground of its own, as the picture behind may be of any colour.
    FlowRow(Modifier.fillMaxWidth().padding(top = 2.dp).clip(RoundedCornerShape(14.dp)).background(if (LocalHalo.current != null) colors.card.copy(alpha = 0.82f) else colors.bubble)) {
        // What was liked is in the first part, under 获赞最多.
        for ((label, count, part) in listOf(
            Triple("帖子", user.stats.threads, Part.THREADS), Triple("回复", user.stats.posts, Part.REPLIES), Triple("获赞", user.stats.likes, Part.ABOUT),
            Triple("被采纳", user.stats.solved, Part.SOLVED), Triple("粉丝", user.stats.followers, null),
        )) {
            val leads = onFigure != null && count > 0 && (part != null || me?.id == user.id || user.relations_public)
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).then(if (leads) Modifier.clickable(role = Role.Button, onClickLabel = "查看") { onFigure(part) } else Modifier)
                    .padding(horizontal = 6.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Words("$count", style = Type.title.copy(fontFeatureSettings = "tnum"))
                Words(label, style = Type.tiny, color = colors.soft)
            }
        }
    }
}

fun Navigator.openFigure(user: Int, part: Part?) = open(if (part != null) Screen.User(user, part, System.currentTimeMillis()) else Screen.Relations(user, Circle.FOLLOWERS))

@Composable
fun FollowButton(user: User, modifier: Modifier = Modifier, wide: Boolean = false, onCard: Boolean = true) {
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
    }, modifier, if (!on) Look.FILLED else if (onCard) Look.DONE else Look.QUIET, Icons.Check.takeIf { on }, wide = wide)
}
