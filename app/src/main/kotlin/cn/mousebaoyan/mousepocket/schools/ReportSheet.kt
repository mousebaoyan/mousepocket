package cn.mousebaoyan.mousepocket.schools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.ProgramDetail
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Labelled
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Sheet
import cn.mousebaoyan.mousepocket.ui.Still
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.rememberSending

/** Says what about a program isn't right, for the members who look after 鼠钟's data to correct. */
@Composable
fun ReportSheet(program: ProgramDetail, onClose: () -> Unit) {
    val pocket = LocalContext.current.pocket
    val reason = rememberTextFieldState()
    val basis = rememberTextFieldState()
    var field by rememberSaveable { mutableStateOf<String?>(null) }
    val sending = rememberSending()
    Sheet(onClose, "反馈信息有误", full = true) {
        // The button stays in sight above the keyboard.
        Column(Modifier.imePadding().padding(horizontal = 22.dp), Arrangement.spacedBy(10.dp)) {
            Still(sending.busy, Modifier.weight(1f, fill = false)) {
                Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                    Words("请选择有误的内容", style = Type.small, color = colors.soft)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("整个项目", field == null, { field = null })
                        for (item in program.fields) Chip(item.label, field == item.field, { field = item.field })
                    }
                    val box = RoundedCornerShape(16.dp)
                    Labelled("问题说明") { Field(reason, "如「截止时间与原文不一致」", Modifier.fillMaxWidth(), lines = 4, shape = box, only = InputTransformation.maxLengthTrim(500)) }
                    Labelled("依据", optional = true) { Field(basis, "如原文链接或信息来源", Modifier.fillMaxWidth(), lines = 3, shape = box, only = InputTransformation.maxLengthTrim(2000)) }
                }
            }
            sending.error?.let { Words(it, style = Type.small, color = colors.red) }
            Pill(if (sending.busy) "正在提交" else "提交反馈", {
                sending.go {
                    pocket.schools.report(program.id, field, reason.text.toString().trim(), basis.text.toString().trim())
                    pocket.say("反馈已提交，处理后会通知你")
                    onClose()
                }
            }, Modifier.fillMaxWidth(), enabled = reason.text.isNotBlank() && !sending.busy, wide = true)
        }
    }
}
