package cn.mousebaoyan.mousepocket.login

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import cn.mousebaoyan.mousepocket.ui.rememberSending
import java.io.IOException
import kotlinx.coroutines.delay

private enum class Way { CODE, EMAIL, JOIN }

/** Signing in over whatever page asked for it (docs/design.md §6). */
@Composable
fun LoginSheet(onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    var way by rememberSaveable { mutableStateOf(Way.CODE) }
    var emailWorks by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            emailWorks = pocket.account.methods().email
        } catch (_: IOException) {
        } catch (_: ApiException) {
        }
    }
    Sheet(onClose, if (way == Way.JOIN) "加入鼠群" else "使用鼠洞账号登录", full = true) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).animateContentSize(), Arrangement.spacedBy(14.dp)) {
            when (way) {
                Way.CODE -> ByCode(onClose)
                Way.EMAIL -> ByEmail(onClose)
                Way.JOIN -> JoinChoices()
            }
            Column {
                if (way != Way.CODE) TextAction(if (way == Way.JOIN) "已加入鼠群，返回登录" else "改用口令登录", { way = Way.CODE })
                else if (emailWorks) TextAction("改用 QQ 邮箱验证码登录", { way = Way.EMAIL })
                if (way != Way.JOIN) TextAction("尚未加入鼠群？申请加入", { way = Way.JOIN })
            }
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
            error = "口令已过期，请更换口令"
        }
    }
    val digits = code?.code.orEmpty()
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        // The site words this to go above the digits.
        Words(code?.hint?.ifEmpty { null } ?: "私聊鼬鼬bot，发送下方的 6 位口令", Modifier.fillMaxWidth(), Type.small, colors.soft)
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(colors.bubble, RoundedCornerShape(18.dp)).padding(vertical = 14.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Words(
                digits.chunked(3).joinToString(" ").ifEmpty { "··· ···" }, Modifier.semantics { contentDescription = "口令 ${digits.toList().joinToString(" ")}" },
                Type.page.copy(fontSize = 38.sp, letterSpacing = 0.06.em, fontFeatureSettings = "tnum"), if (digits.isEmpty()) colors.soft else colors.ink, weight = FontWeight.Bold,
            )
            error?.let { Words(it, style = Type.small, color = colors.red) } ?: Left(code?.expires_at)
        }
        if (error == null) Pill("复制口令并打开 QQ", { copy(digits); context.openQQ("未找到 QQ，口令已复制") }, Modifier.fillMaxWidth(), enabled = digits.isNotEmpty(), wide = true)
        else Pill("更换口令", { again++ }, Modifier.fillMaxWidth(), wide = true)
    }
}

private fun digital(seconds: Long) = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** How long the forum takes a code it mailed. */
private const val MAILED = 600L

/** How long the digits still work, by the second. */
@Composable
private fun Left(until: Long?) {
    val left by produceState(until?.minus(now()), until) {
        while (until != null) {
            value = until - now()
            delay(1000)
        }
    }
    Words(left?.coerceAtLeast(0)?.let { "${digital(it)} 后过期" } ?: "正在获取口令", style = Type.small.copy(fontFeatureSettings = "tnum"), color = if ((left ?: 60) < 60) colors.clay else colors.soft)
}

@Composable
private fun ByEmail(onDone: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val sending = rememberSending()
    val qq = rememberTextFieldState()
    val code = rememberTextFieldState()
    var sentAt by rememberSaveable { mutableLongStateOf(0) }
    var sentTo by rememberSaveable { mutableLongStateOf(0) }
    var clock by remember { mutableLongStateOf(now()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(sentAt) {
        while (sentAt > 0 && clock < sentAt + MAILED) {
            clock = now()
            delay(1000)
        }
    }
    val number = qq.text.toString().toLongOrNull()?.takeIf { it in 10_000..99_999_999_999 }
    val digits = KeyboardOptions(keyboardType = KeyboardType.Number)
    Words("仅限已加入鼠群的 QQ 号，验证码将发送到对应的 QQ 邮箱", style = Type.small, color = colors.soft)
    Field(qq, "QQ 号", Modifier.fillMaxWidth(), keys = digits, only = InputTransformation.maxLengthTrim(11))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field(code, "6 位验证码", Modifier.weight(1f).focusRequester(focus), keys = digits, only = InputTransformation.maxLengthTrim(6))
        val wait = sentAt + 60 - clock
        Pill(if (sentAt > 0 && wait > 0) "$wait 秒后重发" else "发送验证码", { sending.go { pocket.account.sendEmail(number!!); sentTo = number; sentAt = now(); clock = sentAt; focus.requestFocus() } }, look = Look.QUIET, enabled = number != null && !sending.busy && wait <= 0)
    }
    sending.error?.let { Words(it, style = Type.small, color = colors.red) }
        ?: if (sentAt > 0) {
            val left = sentAt + MAILED - clock
            Words(if (left > 0) "验证码已发送至 $sentTo@qq.com，${digital(left)} 后过期。如未收到，请检查垃圾箱" else "验证码已过期，请重新发送", style = Type.small.copy(fontFeatureSettings = "tnum"), color = colors.soft)
        } else Unit
    Pill("登录", { sending.go { pocket.account.verifyEmail(number!!, code.text.toString()); onDone() } }, Modifier.fillMaxWidth(), enabled = number != null && code.text.length == 6 && !sending.busy, wide = true)
}
