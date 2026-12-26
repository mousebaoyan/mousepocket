package cn.mousebaoyan.mousepocket.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Go
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Tabs
import cn.mousebaoyan.mousepocket.ui.To
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.leaveFor
import cn.mousebaoyan.mousepocket.ui.rememberNow
import cn.mousebaoyan.mousepocket.ui.rememberToday
import cn.mousebaoyan.mousepocket.ui.share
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
    }
    val crashed = remember { Journal.crashed }
    Card {
        Go(
            "分享运行日志", { pocket.scope.launch { context.share(Journal.gather(context), "text/plain") } }, Icons.Info, if (crashed) Tone.ROSE else Tone.PLUM,
            about = if (crashed) "上次意外退出，可分享日志" else "反馈问题时附上",
        )
    }
    Card(title = "开源") {
        Go("鼠兜的源代码", { context.leaveFor("https://github.com/mousebaoyan/mousepocket") }, Icons.Code, about = "MIT 许可证", to = To.OUT)
    }
}

/** 更新日志: a version at a time, the newest first, the others by their names or a swipe. */
@Composable
fun ChangesPage() {
    val versions = LocalContext.current.pocket.updates.versions
    val year = rememberToday().year
    val pager = rememberPagerState { versions.size }
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("更新日志")
        Tabs(remember(versions) { versions.map { it.name } }, pager)
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val version = versions[page]
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(vertical = 8.dp)) {
                Card(title = version.day.text(year), note = "当前版本".takeIf { version.name == BuildConfig.VERSION_NAME }) { Cell { Changes(listOf(version)) } }
            }
        }
    }
}
