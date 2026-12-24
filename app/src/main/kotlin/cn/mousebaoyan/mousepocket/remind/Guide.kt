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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.PendingIntentCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.data.Hearing
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.SheetItem
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberLook
import kotlinx.coroutines.launch

/** A switch of the phone's that reminders need. [on] is null where an app can't tell. */
private class Step(val title: String, val why: String, val on: Boolean?, val open: () -> Unit)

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

/** Xiaomi's phones have both of their switches on the app's page of the system's settings. */
private val XIAOMI = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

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
fun Context.openNotificationSettings(kind: Kind? = null) = go(
    (if (kind == null) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS) else Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, kind.id))
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
)

/** Said where reminders are set while one of these [kinds] wouldn't be seen, with the way to change that. */
@Composable
fun Held(kinds: Set<Kind>) {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val look = rememberLook()
    val (kind, why) = remember(kinds, choices, look) { kinds.firstNotNullOfOrNull { kind -> pocket.notices.held(kind)?.let { kind to it } } } ?: return
    HeldLine("$why，届时不会响铃") { pocket.letThrough(kind) }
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
            Step("允许通知", "未开启时无法显示任何提醒", pocket.notices.allowed) {
                // The system puts its question once; from then on there is its page.
                val first = pocket.choices.now.notify != true
                pocket.choices.change { copy(notify = true) }
                if (Build.VERSION.SDK_INT >= 33 && first) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if (!pocket.notices.allowed) context.openNotificationSettings()
                pocket.looked()
            },
            if (Build.VERSION.SDK_INT in 31..32) Step("闹钟和提醒", "未开启时，提醒可能延迟几分钟到几十分钟", pocket.alarms.exact) {
                context.go(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri()))
            } else null,
            if (XIAOMI) Step("自启动和省电策略", "请允许「自启动」，并将「省电策略」设为「无限制」。否则离开鼠兜后，提醒会延迟到下次打开时", null) { context.openAppPage() } else null,
            start?.let { Step("自启动", "重启手机后仍可提醒。请在打开的列表中允许鼠兜自启动", null) { context.go(it) } },
            Step("不限制后台耗电", "省电功能可能会阻止后台提醒", battery.isIgnoringBatteryOptimizations(context.packageName)) {
                context.go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
            },
            if (XIAOMI || start != null) Step("横幅通知", "部分手机默认关闭新应用的横幅通知，请在打开的页面中允许「悬浮通知」或「横幅」", null) { context.openNotificationSettings(Kind.DEADLINE) } else null,
        )
    }
    Sheet(onClose, "确保提醒准时", full = true) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { index, step ->
                Row(Modifier.fillMaxWidth().clickable(onClick = step.open).padding(vertical = 9.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).background(if (step.on == true) colors.tealWash else colors.clayWash, CircleShape), Alignment.Center) {
                        if (step.on == true) Mark(Icons.Check, 16.dp, colors.teal, "已开启") else Words("${index + 1}", style = Type.small, color = colors.clay, weight = FontWeight.SemiBold)
                    }
                    Column(Modifier.weight(1f)) {
                        Words(step.title)
                        Words(step.why, style = Type.small, color = colors.soft)
                    }
                    if (step.on != true) Words(if (step.on == null) "前往确认" else "前往开启", style = Type.button, color = colors.teal)
                }
            }
            if (steps.any { it.on == null }) Words("标有「前往确认」的设置，鼠兜无法检测是否已开启，请自行确认", Modifier.padding(top = 6.dp), Type.small, colors.soft)
            Words("设置完成后可以测试：点击下方按钮并锁定屏幕，1 分钟后应收到提醒。如未收到，请检查以上设置", Modifier.padding(top = 6.dp), Type.small, colors.soft)
            // Without any notifications the first step says so already.
            if (pocket.notices.allowed) Held(setOf(Kind.DEADLINE))
            Pill("1 分钟后发送测试提醒", { context.testAlarm(); pocket.say("请锁定屏幕并等待 1 分钟"); onClose() }, Modifier.fillMaxWidth(), wide = true, enabled = pocket.notices.held(Kind.DEADLINE) == null)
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

/** The first time there may be something of this [kind]: whether to tell of it, and how to hear of the rest. */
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
        Kind.DEADLINE -> "截止前 3 天、当天上午和截止前 3 小时各提醒一次，断网时也会提醒"
        Kind.COLLEGE -> "学院发布新通知时会提醒你"
        Kind.THREAD -> "关注的人发布新帖、关注的帖子有新回复时会提醒你"
        Kind.WON -> "抽奖开奖后会提醒你"
        else -> "收到回复时会提醒你"
    }
    Sheet({ done(false) }, "开启提醒？", full = true) {
        Words("$first。其他提醒将一并开启，可在设置中分别关闭", Modifier.padding(horizontal = 22.dp), Type.small, colors.soft)
        for (hearing in Hearing.entries) SheetItem(hearing.label, { pocket.choices.change { copy(hearing = hearing) } }, note = hearing.about, on = choices.hearing == hearing)
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), Arrangement.spacedBy(10.dp)) {
            Pill("暂不开启", { done(false) }, Modifier.weight(1f), Look.QUIET, wide = true)
            Pill("开启提醒", { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else done(true) }, Modifier.weight(1f), wide = true)
        }
    }
}
