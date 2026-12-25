package cn.mousebaoyan.mousepocket.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Change
import cn.mousebaoyan.mousepocket.core.Version
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import kotlinx.coroutines.launch

private val Change.icon get() = when (this) {
    Change.NEW -> Icons.Gift
    Change.BETTER -> Icons.Rise
    Change.FIXED -> Icons.Wrench
}

private val Change.tone get() = when (this) {
    Change.NEW -> Tone.TEAL
    Change.BETTER -> Tone.SKY
    Change.FIXED -> Tone.SUN
}

/** What versions changed, told as one: by kind, each with how many, then by what they are about. Of several, each says which it came with. */
@Composable
fun Changes(versions: List<Version>, modifier: Modifier = Modifier) {
    val told = remember(versions) { versions.together() }
    Column(modifier, Arrangement.spacedBy(18.dp)) {
        for ((change, areas) in told) Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.semantics { heading() }, Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Mark(change.icon, 18.dp, change.tone.ink)
                Words(change.label, style = Type.small, color = change.tone.ink, weight = FontWeight.SemiBold)
                Words("${areas.values.sumOf { it.size }}", style = Type.tiny, color = colors.soft)
            }
            for ((about, notes) in areas) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Words(about, Modifier.width(46.dp), Type.small, colors.soft)
                Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                    for ((note, version) in notes) {
                        val from = SpanStyle(colors.soft, Type.tiny.fontSize)
                        Text(buildAnnotatedString { append(note.text); if (versions.size > 1) withStyle(from) { append("　${version.name}") } }, style = Type.small)
                    }
                }
            }
        }
    }
}

/** What can be done about a new version, as far as it has come. */
@Composable
fun UpdateButton(update: Update) {
    val pocket = LocalContext.current.pocket
    fun install() = pocket.always.launch { pocket.updates.install() }
    fun fetch(release: Release) = pocket.always.launch { if (pocket.updates.download(release)) pocket.updates.install() }
    when (update) {
        is Update.None -> Unit
        is Update.Found -> Pill("下载并安装（${(update.release.size + 500_000) / 1_000_000} MB）", { fetch(update.release) }, Modifier.fillMaxWidth(), wide = true)
        is Update.Loading -> Column(Modifier.fillMaxWidth().heightIn(min = 50.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            Words("正在下载，${(update.share * 100).toInt()}%", style = Type.small)
            LinearProgressIndicator({ update.share }, Modifier.fillMaxWidth(), colors.teal, colors.line)
        }
        is Update.Ready -> Pill("安装", { install() }, Modifier.fillMaxWidth(), wide = true)
        is Update.Failed -> Pill("下载失败，点击重试", { fetch(update.release) }, Modifier.fillMaxWidth(), wide = true)
    }
}

/** A new version and what it brings, with the button always in reach; [onLater] is null where there is no going on without it. */
@Composable
fun UpdateSheet(update: Update, onLater: (() -> Unit)?) {
    val release = update.release
    Sheet(onLater ?: {}, if (onLater == null) "需要更新才能继续使用" else "新版本 ${release?.version.orEmpty()}", full = true) {
        Words(if (onLater == null) "网站已更新，当前版本不再兼容" else "当前版本 ${BuildConfig.VERSION_NAME}", Modifier.padding(horizontal = 22.dp).padding(bottom = 14.dp), Type.small, colors.soft)
        if (release != null) Changes(release.brings(), Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp))
        Column(Modifier.padding(horizontal = 22.dp).padding(top = 18.dp)) {
            UpdateButton(update)
            if (onLater != null) TextAction("暂不更新", onLater, Modifier.align(Alignment.CenterHorizontally), colors.soft)
        }
    }
}

/** Once after an update: what came with all the versions since the one before. */
@Composable
fun NewsSheet(versions: List<Version>, onClose: () -> Unit) = Sheet(onClose, "已更新到 ${versions.first().name}", full = true) {
    if (versions.size > 1) Words("以下是 ${versions.size} 个版本的更新", Modifier.padding(horizontal = 22.dp).padding(bottom = 14.dp), Type.small, colors.soft)
    Changes(versions, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp))
    Pill("完成", onClose, Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 18.dp), wide = true)
}
