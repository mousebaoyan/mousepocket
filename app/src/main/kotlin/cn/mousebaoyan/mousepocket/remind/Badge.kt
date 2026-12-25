package cn.mousebaoyan.mousepocket.remind

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Bundle
import androidx.core.net.toUri
import cn.mousebaoyan.mousepocket.Journal
import cn.mousebaoyan.mousepocket.MainActivity

/**
 * How many messages are unread, on the app's icon, where the phone's home screen takes the number from the app itself, as
 * Huawei's and Honor's do. The others count the notifications in the shade by themselves.
 */
object Badge {
    private val HOMES = listOf("com.huawei.android.launcher.settings", "com.hihonor.android.launcher.settings")

    fun show(context: Context, count: Int) {
        // One of the phone's own, not an app's under the same name.
        val home = HOMES.find { context.packageManager.resolveContentProvider(it, 0)?.applicationInfo?.run { flags and ApplicationInfo.FLAG_SYSTEM != 0 } == true } ?: return
        val number = Bundle().apply {
            putString("package", context.packageName)
            putString("class", MainActivity::class.java.name)
            putInt("badgenumber", count)
        }
        try {
            context.contentResolver.call("content://$home/badge/".toUri(), "change_badge", null, number)
        } catch (e: RuntimeException) {
            // A home screen of another version may refuse, and there is no number then.
            Journal.failed("badge", e)
        }
    }
}
