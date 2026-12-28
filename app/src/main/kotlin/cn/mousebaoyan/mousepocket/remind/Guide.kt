package cn.mousebaoyan.mousepocket.remind

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.PendingIntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberLook
import kotlinx.coroutines.launch

/** A switch of the phone's that reminders need. [on] is null where an app can't tell. */
private class Step(val title: String, val why: String, val icon: ImageVector, val on: Boolean?, val open: () -> Unit)

/** Where a phone keeps the switch for starting by itself; each maker has its own, and the manifest names them. */
private val AUTOSTART = listOf(
    "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
    "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
    "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
    "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
    "com.oplus.battery" to "com.oplus.startupapp.view.StartupAppListActivity",
    "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
)

private fun Context.autostart(): Intent? = AUTOSTART.map { (pkg, name) -> Intent().setComponent(ComponentName(pkg, name)) }
    .firstOrNull { packageManager.resolveActivity(it, 0) != null }

/** What a maker calls its own switches for an app that goes on by itself, and what to choose there; the phone doesn't tell an app how they are. */
private val OWN: Pair<String, String>? = when (Build.MANUFACTURER.lowercase()) {
    "xiaomi" -> "自启动和省电策略" to "允许「自启动」，「省电策略」选「无限制」"
    "huawei", "honor" -> "应用启动管理" to "关闭鼠兜的「自动管理」，再允许自启动、关联启动和后台活动"
    "vivo" -> "自启动和后台耗电" to "允许「自启动」和「后台高耗电」"
    "oppo", "oneplus", "realme" -> "自启动和后台运行" to "允许「自启动」和「完全后台行为」"
    else -> null
}

/** These cut every app off the network with the screen off, unless told not to; the switch for that has no address of its own. */
private val OFFLINE_ASLEEP = Build.MANUFACTURER.lowercase() in setOf("huawei", "honor")

private fun Context.openAppPage() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

private fun Context.go(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openAppPage()
    } catch (_: SecurityException) {
        // Some makers show their page only to their own apps.
        openAppPage()
    }
}

/** Where the system has the switches for the app's notifications, or only those for this [kind]. */
fun Context.openNotificationSettings(kind: Kind? = null) = go(settingsOf(kind))

fun Context.settingsOf(kind: Kind?): Intent =
    (if (kind == null) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS) else Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, kind.id))
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
/** Said where someone counts on being told while one of these [kinds] wouldn't be seen, with [what] comes of that and the way to change it; it lies in [around]. */
@Composable
fun Held(kinds: Set<Kind>, what: String = "届时不会响铃", around: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val look = rememberLook()
    val (kind, why) = remember(kinds, choices, look) { kinds.firstNotNullOfOrNull { kind -> pocket.notices.held(kind)?.let { kind to it } } } ?: return
    around { HeldLine("$why，$what") { pocket.letThrough(kind) } }
}

@Composable
fun HeldLine(words: String, onOpen: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Words(words, Modifier.weight(1f), Type.small, colors.clay)
    TextAction("前往开启", onOpen)
}

/** How to let reminders through on this phone, and a way to see that they do (docs/reminders.md §6). */
@SuppressLint("BatteryLife")
@Composable
fun GuideSheet(onClose: () -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val look = rememberLook()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val battery = context.getSystemService(PowerManager::class.java)
    val start = remember { context.autostart() }
    val steps = remember(look, choices.notify) {
        listOfNotNull(
            Step("允许通知", "关闭时无法显示提醒", Icons.Bell, pocket.notices.allowed) {
                // The system puts its question once; from then on there is its page.
                val first = pocket.choices.now.notify != true
                pocket.choices.change { copy(notify = true) }
                if (Build.VERSION.SDK_INT >= 33 && first) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if (!pocket.notices.allowed) context.openNotificationSettings()
                pocket.looked()
            },
            if (Build.VERSION.SDK_INT in 31..32) Step("闹钟和提醒", "关闭时提醒可能延迟", Icons.Clock, pocket.alarms.exact) {
                context.go(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
            } else null,
            // Where its list can't be opened, the app's own page in the system's settings leads to them.
            OWN?.let { (name, what) -> Step(name, what, Icons.Refresh, null) { if (start != null) context.go(start) else context.openAppPage() } },
            if (OFFLINE_ASLEEP) Step("锁屏时保持联网", "在系统设置中搜索「休眠时始终保持网络连接」并开启", Icons.Link, null) { context.go(Intent(Settings.ACTION_SETTINGS)) } else null,
            Step("不限制后台耗电", "避免提醒被省电功能阻止", Icons.Phone, battery.isIgnoringBatteryOptimizations(context.packageName)) {
                context.go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
            },
            if (OWN != null) Step("横幅通知", "允许「悬浮通知」或「横幅」", Icons.Eye, null) { context.openNotificationSettings(Kind.DEADLINE) } else null,
        )
    }
    Sheet(onClose, "确保提醒准时", foot = {
        Pill("发送测试提醒", { context.testAlarm(); pocket.say("请锁定屏幕并等待 1 分钟"); onClose() }, Modifier.fillMaxWidth(), wide = true, enabled = pocket.notices.held(Kind.DEADLINE) == null)
    }) {
        for (step in steps) Item(step.title, onClick = step.open, about = step.why, lead = { Lead(step.icon, if (step.on == true) Tone.TEAL else Tone.SUN) }) {
            // The phone tells of some whether they are on, and of others not.
            if (step.on == true) Mark(Icons.Check, 20.dp, colors.teal, "已开启") else Words(if (step.on == null) "前往确认" else "前往开启", style = Type.button, color = if (step.on == null) colors.teal else colors.red)
        }
        if (pocket.notices.allowed) {
            Item("使用闹钟提醒", onClick = {
                pocket.choices.change { copy(asAlarmClock = !asAlarmClock) }
                pocket.hear()
            }, about = "仍有延迟时开启，会显示闹钟图标", lead = { Lead(Icons.Clock, if (choices.asAlarmClock) Tone.TEAL else Tone.SUN) }) {
                if (choices.asAlarmClock) Mark(Icons.Check, 20.dp, colors.teal, "已开启") else Words("开启", style = Type.button, color = colors.teal)
            }
            // Without any notifications the first step says so already.
            Column(Modifier.padding(horizontal = 22.dp)) { Held(setOf(Kind.DEADLINE)) }
        }
    }
}

private fun Context.testAlarm() {
    val intent = checkNotNull(PendingIntentCompat.getBroadcast(this, 9, Intent(this, TestReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT, false))
    val manager = getSystemService(AlarmManager::class.java)
    val at = System.currentTimeMillis() + 60_000
    if (pocket.alarms.exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent) else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
}

class TestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.pocket.notices.test()
}

/** The first time there may be something of this [kind]: whether to tell of it. */
@Composable
fun AskToNotify(kind: Kind) {
    val context = LocalContext.current
    val pocket = context.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    fun done(yes: Boolean) {
        pocket.choices.change { copy(notify = yes) }
        pocket.hear()
        if (yes) if (pocket.notices.allowed) pocket.guide.value = true else pocket.say("通知未开启，届时不会提醒", "前往开启") { pocket.guide.value = true }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { done(true) }
    // Saying yes lets all kinds through, though only this one is what brought it up.
    val first = when (kind) {
        Kind.DEADLINE -> "截止前 3 天、当天上午和前 3 小时提醒你"
        Kind.COLLEGE -> "关注的学院发布通知时提醒你"
        Kind.THREAD -> "关注的人和帖子有新内容时提醒你"
        Kind.WON -> "开奖后提醒你"
        else -> "收到回复时提醒你"
    }
    Sheet({ done(false) }, foot = {
        Pill("开启", { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else done(true) }, Modifier.fillMaxWidth(), wide = true)
        TextAction("暂不开启", { done(false) }, Modifier.align(Alignment.CenterHorizontally), colors.soft)
    }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Lead(Icons.Bell, Tone.SUN, 64.dp)
            Words("开启提醒", Modifier.padding(top = 10.dp), Type.page)
            Words(first, color = colors.soft, align = TextAlign.Center)
            Words("可随时在设置中关闭", style = Type.small, color = colors.soft, align = TextAlign.Center)
        }
    }
}
