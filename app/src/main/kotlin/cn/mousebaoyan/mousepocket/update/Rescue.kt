package cn.mousebaoyan.mousepocket.update

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import cn.mousebaoyan.mousepocket.App
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.MainActivity
import cn.mousebaoyan.mousepocket.Speaking
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.PocketTheme
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import java.io.IOException
import kotlinx.coroutines.launch

/**
 * In place of the app once it has ended by itself again and again as it was opened: the way to a version that doesn't
 * (docs/design.md §11). Nothing the app is made of is used here, as any of it may be what fails.
 */
class RescueActivity : Speaking() {
    private var update by mutableStateOf<Update?>(null)
    /** What there is to say in place of a new version, or of its installation. */
    private var told by mutableStateOf("正在检查新版本")
    private val releases by lazy { Releases(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(Unit) { refused.collect { told = it } }
            PocketTheme { Rescue(update, told, ::look, ::fetch, { lifecycleScope.launch { releases.install() } }, ::again, ::pass) }
        }
        look()
    }

    private fun look() = lifecycleScope.launch {
        // One that is here already needs no network.
        val here = releases.last?.takeIf { it.code > BuildConfig.VERSION_CODE && releases.has(it) }
        if (here != null) offer(here) else told = "正在检查新版本"
        try {
            val release = releases.look()
            if (release.code > BuildConfig.VERSION_CODE) offer(release) else told = "暂无新版本，请稍后重试，或在鼠群中反馈"
        } catch (_: IOException) {
            if (here == null) told = "无法检查新版本，请检查网络后重试"
        }
    }

    private fun offer(release: Release) {
        // What is on its way goes on.
        if (update !is Update.Loading) update = if (releases.has(release)) Update.Ready(release) else Update.Found(release)
        told = "请更新到新版本 ${release.version}，草稿和计划均会保留"
    }

    private fun fetch(release: Release) {
        lifecycleScope.launch {
            update = Update.Loading(release, 0f)
            update = try {
                releases.download(release) { update = Update.Loading(release, it) }
                Update.Ready(release)
            } catch (_: IOException) {
                Update.Failed(release)
            }
            // The system may ask them first, which it can't from behind other apps.
            if (update is Update.Ready) withResumed { lifecycleScope.launch { releases.install() } }
        }
    }

    /** It may have been something that is over by now. */
    private fun again() {
        Journal.risen()
        (application as App).begin()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun pass() {
        lifecycleScope.launch {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, Journal.gather(this@RescueActivity)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
        }
    }
}

@Composable
private fun Rescue(update: Update?, told: String, look: () -> Unit, fetch: (Release) -> Unit, install: () -> Unit, again: () -> Unit, pass: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(colors.ground).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 40.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Mouse(size = 84.dp)
        Words("鼠兜连续意外退出", Modifier.padding(top = 8.dp), Type.page, colors.ink, align = TextAlign.Center)
        Words(told, Modifier.padding(bottom = 16.dp), color = colors.soft, align = TextAlign.Center)
        if (update != null) UpdateButton(update, fetch, install) else Pill("重新检查", look, Modifier.fillMaxWidth(), wide = true)
        Pill("重新打开鼠兜", again, Modifier.fillMaxWidth(), Look.QUIET, wide = true)
        TextAction("分享运行日志", pass)
    }
}
