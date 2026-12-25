package cn.mousebaoyan.mousepocket.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.core.ago
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.remind.Toggle
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.copy
import cn.mousebaoyan.mousepocket.ui.leaveFor
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberToday
import cn.mousebaoyan.mousepocket.ui.share
import cn.mousebaoyan.mousepocket.ui.upTo
import kotlinx.coroutines.launch

/** 关于和更新: which version this is and what each brought. */
@Composable
fun AboutBody() {
    val context = LocalContext.current
    val pocket = context.pocket
    val navigator = LocalNavigator.current
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val update by pocket.updates.state.collectAsStateWithLifecycle()
    val looked by pocket.updates.looked.collectAsStateWithLifecycle()
    val now = rememberNow()
    var checking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        Mouse(size = 84.dp, asleep = false)
        Words("鼠兜", Modifier.padding(top = 6.dp), Type.page)
        Words("版本 ${BuildConfig.VERSION_NAME}", style = Type.small, color = colors.soft)
    }
    Card {
        val release = update.release
        val told = when {
            checking -> "正在检查"
            looked.error != null -> looked.error
            release != null -> "当前版本 ${BuildConfig.VERSION_NAME}"
            looked.at == 0L -> null
            else -> "已是最新版本，${ago(looked.at, now)}检查"
        }
        Item(release?.let { "有新版本 ${it.version}" } ?: "检查更新", onClick = {
            if (!checking) {
                checking = true
                pocket.always.launch { pocket.updates.check() }.invokeOnCompletion { checking = false }
            }
        }, about = told, lead = { Lead(Icons.Download) })
        if (release != null) Cell(space = 14.dp) {
            Changes(release.brings())
            UpdateButton(update)
        }
        Go("更新日志", { navigator.open(Screen.Settings("changes")) }, Icons.Draft, Tone.SUN)
        Toggle("自动检查更新", "打开应用时检查，使用无线网络时自动下载，安装前由你确认", choices.looksForUpdates) { pocket.choices.change { copy(looksForUpdates = it) } }
    }
    val crashed = remember { Journal.crashed }
    Card {
        Go(
            "分享运行日志", { pocket.scope.launch { context.share(Journal.gather(context), "text/plain") } }, Icons.Info, if (crashed) Tone.ROSE else Tone.PLUM,
            about = if (crashed) "上次意外退出，分享日志后便于维护者排查" else "反馈问题时附上，不含帖子、计划和账号的内容",
        )
    }
    Card(title = "开源") {
        Go("鼠兜的源代码", { context.leaveFor("https://github.com/mousebaoyan/mousepocket") }, Icons.Code, about = "MIT 许可证", to = To.OUT)
        Go("鼠群的 GitHub 组织", { context.leaveFor("https://github.com/mousebaoyan") }, Icons.Pack, Tone.PLUM, about = "官网、鼠洞、鼠钟等项目", to = To.OUT)
    }
}

/** How many versions are listed before the rest is asked for. */
private const val FEW = 8

/** 更新日志: every version there has been, the newest first. */
@Composable
fun ChangesBody() {
    val pocket = LocalContext.current.pocket
    val year = rememberToday().year
    val all = pocket.updates.versions
    var more by rememberSaveable { mutableStateOf(false) }
    val some = if (more) all else all.upTo(FEW)
    for (version in some) Card(title = version.name, note = version.day.text(year)) { Cell { Changes(listOf(version)) } }
    if (some.size < all.size) TextAction("展开更早的 ${all.size - some.size} 个版本", { more = true }, Modifier.padding(horizontal = EDGE, vertical = 6.dp))
}
