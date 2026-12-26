package cn.mousebaoyan.mousepocket.web

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.USER_AGENT
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Blank
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.LocalNavigator
import cn.mousebaoyan.mousepocket.ui.Screen
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.ask
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.openLink
import cn.mousebaoyan.mousepocket.ui.rememberSignIn
import cn.mousebaoyan.mousepocket.ui.screenFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl

private val OURS = listOf(BuildConfig.FORUM, BuildConfig.CLOCK, BuildConfig.HOME)

private fun isOurs(url: Uri) = OURS.any { it.toUri().authority == url.authority }

/** The app's sessions go into the web view, never back out of it (docs/design.md §6). */
private fun Context.lendSessions() {
    val cookies = CookieManager.getInstance()
    for (site in listOf(BuildConfig.FORUM, BuildConfig.CLOCK)) for (cookie in pocket.sessions.of("$site/".toHttpUrl())) cookies.setCookie(site, cookie.toString())
    cookies.flush()
    pocket.scope.launch { pocket.store.put(Keys.lent, true) }
}

/** The account is gone, and with it whatever its pages left in the web view. */
fun Context.forgetLent() {
    pocket.scope.launch(Dispatchers.Main) {
        // Only where there is something: this loads a whole browser.
        if (pocket.store.get(Keys.lent) == null) return@launch
        CookieManager.getInstance().apply { removeAllCookies(null); flush() }
        WebStorage.getInstance().deleteAllData()
        pocket.store.remove(Keys.lent)
    }
}

/** In the browser even where the app opens such links itself. */
private fun Context.browse(address: String) {
    val any = Intent(Intent.ACTION_VIEW, "https://".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    try {
        startActivity(Intent(Intent.ACTION_VIEW, address.toUri()).apply { selector = any })
    } catch (_: ActivityNotFoundException) {
        pocket.say("未找到浏览器")
    }
}

/** The oldest of Chrome's versions the sites are made for (鼠洞's vite.config.ts). A phone's web view may be older, and shows them in disorder. */
private const val SITES_NEED = 100
private val CHROME = Regex("Chrome/(\\d+)")

private val NOT_IN_NAMES = Regex("[\\\\/:*?\"<>|]")

/** A file of the sites' into the phone's downloads, whose notification opens it. */
fun Context.download(url: String, name: String) {
    val cookies = pocket.sessions.of(url.toHttpUrl()).joinToString("; ") { "${it.name}=${it.value}" }
    getSystemService(DownloadManager::class.java).enqueue(
        DownloadManager.Request(url.toUri()).setTitle(name).addRequestHeader("User-Agent", USER_AGENT).addRequestHeader("Cookie", cookies)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name.replace(NOT_IN_NAMES, "_")),
    )
    pocket.say("已开始下载，完成后可在通知中打开")
}

/**
 * A page of the sites' own, for what the app has none for. What it has one for opens there instead,
 * wherever in the page it was come to.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPage(address: String) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val signIn = rememberSignIn()
    var title by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    var deeper by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    // Coming back from a page of the app, it goes on from where it was.
    var at by rememberSaveable { mutableStateOf(address) }
    var chosen by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        chosen?.onReceiveValue(files.toTypedArray())
        chosen = null
    }
    BackHandler(deeper) { view?.goBack() }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(title) {
            Tap(Icons.Refresh, "刷新", { failed = false; view?.reload() })
            Tap(Icons.Open, "在浏览器中打开", { context.browse(view?.url ?: address) })
        }
        if (progress < 1f) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), colors.teal, colors.paper)
        val old = remember(view) { view?.settings?.userAgentString?.let(CHROME::find)?.groupValues?.get(1)?.toInt()?.let { it < SITES_NEED } == true }
        if (old) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Words("当前页面可能显示异常", Modifier.weight(1f), Type.small, colors.soft)
            TextAction("在浏览器中打开", { context.browse(view?.url ?: address) })
        }
        val paper = colors.paper.toArgb()
        val dark = colors.dark
        Box(Modifier.weight(1f).navigationBarsPadding()) {
            AndroidView(
                { activity ->
                    activity.lendSessions()
                    WebView(activity).apply {
                        view = this
                        setBackgroundColor(paper)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = "${settings.userAgentString} $USER_AGENT"
                        settings.allowFileAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (isOurs(request.url)) return false
                                navigator.openLink(activity, request.url.toString())
                                return true
                            }

                            // The sites move between their pages without loading, which only this hears of.
                            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                                deeper = view.canGoBack()
                                if (isReload) return
                                // The page that was opened, which may say in its address how far down it is.
                                if (url.toUri().path == address.toUri().path) {
                                    at = url
                                    return
                                }
                                val screen = screenFor(url)
                                // Signing in is the app's to do.
                                if (url.toUri().path == "/login") {
                                    view.goBack()
                                    signIn.then { activity.lendSessions(); view.reload() }
                                    return
                                }
                                if (screen == null || screen is Screen.Web || screen == Screen.Forum || screen == Screen.Schools) {
                                    at = url
                                    return
                                }
                                view.goBack()
                                navigator.open(screen)
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                // The same theme as around it; the sites keep their choice under this name.
                                view.evaluateJavascript("try{localStorage.setItem('theme','${if (dark) "dark" else "light"}');document.documentElement.dataset.theme='${if (dark) "dark" else "light"}'}catch{}", null)
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) failed = true
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress / 100f }
                            override fun onReceivedTitle(view: WebView, text: String?) { title = text.orEmpty().substringBefore(" - ").substringBefore(" · ") }
                            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                                chosen?.onReceiveValue(null)
                                chosen = callback.takeIf { pick.ask(activity, params.acceptTypes.filter { it.contains('/') }.ifEmpty { listOf("*/*") }.toTypedArray()) }
                                return chosen != null
                            }
                        }
                        setDownloadListener { url, _, disposition, mime, _ -> activity.download(url, URLUtil.guessFileName(url, disposition, mime)) }
                        loadUrl(at)
                    }
                },
                Modifier.fillMaxSize(),
                onRelease = { it.destroy() },
            )
            if (failed) Surface(Modifier.fillMaxSize(), color = colors.paper) { Blank("页面加载失败，请检查网络", action = "重试", onAction = { failed = false; view?.reload() }) }
        }
    }
}
