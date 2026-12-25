package cn.mousebaoyan.mousepocket.login

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.QQGroup
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.CARD
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Lead
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Tone
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.copy
import cn.mousebaoyan.mousepocket.ui.rememberCopy

private val QQ = listOf("com.tencent.mobileqq", "com.tencent.tim", "com.tencent.qqlite")

/** [missing] is what to say on a phone without it. */
fun Context.openQQ(missing: String) {
    val qq = QQ.firstNotNullOfOrNull(packageManager::getLaunchIntentForPackage)
    if (qq != null) startActivity(qq) else pocket.say(missing)
}

/** The group's own page in QQ, where one asks to be let in. */
private fun Context.openGroup(group: QQGroup) {
    val card = "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=${group.number}&card_type=group&source=qrcode".toUri()
    try {
        startActivity(Intent(Intent.ACTION_VIEW, card).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openQQ("未找到 QQ，群号已复制")
    }
}

/** Which of the groups to ask to be let into goes by the school one studies at; choosing copies its number and goes on to QQ. */
@Composable
fun JoinChoices(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val copy = rememberCopy()
    val content by context.pocket.library.content.collectAsStateWithLifecycle()
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        Words("请选择你的本科院校层次", style = Type.small, color = colors.soft)
        Column(Modifier.clip(CARD), Arrangement.spacedBy(2.dp)) {
            for (group in content.groups.sortedByDescending { it.everyone }) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(colors.bubble).clickable(role = Role.Button, onClickLabel = "复制群号并打开 QQ") { copy(group.number); context.openGroup(group) }.padding(horizontal = 16.dp, vertical = 14.dp),
                Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
            ) {
                Lead(if (group.everyone) Icons.Cap else Icons.Sprout, if (group.everyone) Tone.TEAL else Tone.SUN)
                Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                    Words(if (group.everyone) "985、211 或双一流" else "其他院校", style = Type.item)
                    Words("群号 ${group.number}", style = Type.small, color = colors.soft)
                }
                Mark(Icons.Out, 18.dp, colors.teal)
            }
        }
        Words("点击后复制群号并打开 QQ，申请时请填写年级和本科院校", style = Type.small, color = colors.soft)
    }
}

@Composable
fun JoinPage() {
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        TopBar("加入鼠群")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Card { Cell { JoinChoices() } }
            Words("其他院校的同学可以同时加入两个群", Modifier.padding(horizontal = 24.dp, vertical = 6.dp), Type.small, colors.soft)
        }
    }
}
