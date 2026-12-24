package cn.mousebaoyan.mousepocket.login

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.LoginCode
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberCopy
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Signing in over whatever page asked for it (docs/design.md §6). */
@Composable
fun LoginSheet(onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    var byEmail by remember { mutableStateOf(false) }
    var emailWorks by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            emailWorks = pocket.account.methods().email
        } catch (_: IOException) {
        } catch (_: ApiException) {
        }
    }
    Sheet(onClose, "使用鼠洞账号登录", full = true) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 22.dp), Arrangement.spacedBy(12.dp)) {
            Words("登录后可同时使用鼠洞和鼠钟。鼠群成员均已有账号，无需注册", style = Type.small, color = colors.soft)
            if (byEmail) ByEmail(onClose) else ByCode(onClose)
            if (emailWorks || byEmail) TextAction(if (byEmail) "改用口令登录" else "改用 QQ 邮箱验证码登录", { byEmail = !byEmail })
        }
    }
}

/** Six digits sent to the group's bot from one's QQ, which tells the forum who asked. */
@Composable
private fun ByCode(onDone: () -> Unit) {
    val context = LocalContext.current
    val pocket = context.pocket
    val copy = rememberCopy()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var code by remember { mutableStateOf<LoginCode?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(again) {
        error = null
        code = null
        try {
            code = pocket.account.askCode()
        } catch (_: IOException) {
            error = "网络未连接"
        } catch (e: ApiException) {
            error = e.message
        }
        val until = code?.expires_at ?: return@LaunchedEffect
        // Looks at once on coming back from QQ, then every two seconds.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (now() < until && code != null) {
                try {
                    if (pocket.account.checkCode()) {
                        onDone()
                        return@repeatOnLifecycle
                    }
                } catch (_: IOException) {
                } catch (e: ApiException) {
                    if (e.status == 410) break
                    error = e.message
                }
                delay(2000)
            }
            code = null
            error = "口令已过期"
        }
    }
    val digits = code?.code.orEmpty()
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        // The site words this to go above the digits.
        if (error == null) Words(code?.hint?.ifEmpty { null } ?: "私聊鼬鼬bot，发送下方的 6 位口令", style = Type.small, color = colors.soft)
        else Words(error!!, style = Type.small, color = colors.clay)
        Words(
            digits.chunked(3).joinToString(" ").ifEmpty { "··· ···" },
            Modifier.padding(vertical = 8.dp).semantics { contentDescription = "口令 ${digits.toList().joinToString(" ")}" },
            Type.page.copy(fontSize = 40.sp, letterSpacing = 0.06.em, fontFeatureSettings = "tnum"), if (digits.isEmpty()) colors.soft else colors.ink, weight = FontWeight.Bold,
        )
        if (error == null) Pill("复制并打开 QQ", { copy(digits); context.openQQ() }, Modifier.fillMaxWidth(), enabled = digits.isNotEmpty(), wide = true)
        else Pill("更换口令", { again++ }, Modifier.fillMaxWidth(), wide = true)
    }
}

private fun Context.openQQ() {
    val qq = listOf("com.tencent.mobileqq", "com.tencent.tim", "com.tencent.qqlite").firstNotNullOfOrNull(packageManager::getLaunchIntentForPackage)
    if (qq != null) startActivity(qq) else pocket.say("未找到 QQ，口令已复制")
}

@Composable
private fun ByEmail(onDone: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val scope = rememberCoroutineScope()
    val qq = rememberTextFieldState()
    val code = rememberTextFieldState()
    var sentAt by remember { mutableLongStateOf(0) }
    var clock by remember { mutableLongStateOf(now()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(sentAt) {
        while (sentAt > 0 && clock < sentAt + 60) {
            clock = now()
            delay(1000)
        }
    }
    val number = qq.text.toString().toLongOrNull()?.takeIf { it in 10_000..99_999_999_999 }
    fun ask(act: suspend (Long) -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                act(number!!)
            } catch (_: IOException) {
                error = "网络未连接"
            } catch (e: ApiException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }
    val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
    Field(qq, "QQ 号", Modifier.fillMaxWidth(), keys = digits, only = InputTransformation.maxLengthTrim(11))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(code, "6 位验证码", Modifier.weight(1f).focusRequester(focus), keys = digits, only = InputTransformation.maxLengthTrim(6))
        val wait = sentAt + 60 - clock
        Pill(if (sentAt > 0 && wait > 0) "$wait 秒后重发" else "发送验证码", { ask { pocket.account.sendEmail(it); sentAt = now(); clock = sentAt; focus.requestFocus() } }, look = Look.QUIET, enabled = number != null && !busy && wait <= 0)
    }
    error?.let { Words(it, style = Type.small, color = colors.clay) }
        ?: if (sentAt > 0) Words("验证码已发送至 ${qq.text}@qq.com，10 分钟内有效。如未收到，请检查垃圾箱", style = Type.small, color = colors.soft) else Unit
    Pill("登录", { ask { pocket.account.verifyEmail(it, code.text.toString()); onDone() } }, Modifier.fillMaxWidth(), enabled = number != null && code.text.length == 6 && !busy, wide = true)
}
