package cn.mousebaoyan.mousepocket.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cn.mousebaoyan.mousepocket.pocket

fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", text))
    // From Android 13 on the system says so itself.
    if (Build.VERSION.SDK_INT < 33) pocket.say("已复制")
}

/** To another app, which the system asks for. */
fun Context.share(text: String) = share(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))

/** A picture among the phone's own. */
fun Context.share(file: Uri, type: String = "image/png") = share(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))

private fun Context.share(what: Intent) {
    pocket.usage.count("use.share")
    startActivity(Intent.createChooser(what, null))
}

@Composable
fun rememberCopy(): (String) -> Unit {
    val context = LocalContext.current
    return remember { { text -> context.copy(text) } }
}
