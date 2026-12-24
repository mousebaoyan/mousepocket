package cn.mousebaoyan.mousepocket.schools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.InclusionRequest
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Still
import cn.mousebaoyan.mousepocket.ui.TopBar
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Unfetched
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.listPadding
import cn.mousebaoyan.mousepocket.ui.rememberRefresh
import cn.mousebaoyan.mousepocket.ui.rememberSending
import cn.mousebaoyan.mousepocket.ui.rememberSignIn

/** 求收录: which college 鼠钟 should watch next, and what others have asked for. */
@Composable
fun RequestsPage(start: String) {
    val pocket = LocalContext.current.pocket
    val signIn = rememberSignIn()
    val focus = LocalFocusManager.current
    val school = rememberTextFieldState(start)
    val college = rememberTextFieldState()
    var requests by remember { mutableStateOf<List<InclusionRequest>?>(null) }
    val refresh = rememberRefresh(Unit) { if (signIn.signedIn) requests = pocket.schools.requests() }
    val sending = rememberSending()
    val ready = school.text.isNotBlank() && college.text.isNotBlank() && !sending.busy
    fun send() = signIn.then {
        sending.go {
            pocket.schools.request(school.text.toString().trim(), college.text.toString().trim())
            college.clearText()
            focus.clearFocus()
            pocket.say("已提交，收录后会提醒你")
            refresh.go()
        }
    }
    Column(Modifier.fillMaxSize().background(colors.ground).imePadding()) {
        TopBar("求收录")
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item("ask") {
                Card {
                    Cell(space = 10.dp) {
                        Words("提交后，鼠钟将收集该学院发布的保研通知", style = Type.small, color = colors.soft)
                        Still(sending.busy) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Field(school, "学校，如「南京大学」", Modifier.fillMaxWidth())
                                Field(college, "学院，如「计算机学院」", Modifier.fillMaxWidth(), onGo = { if (ready) send() })
                            }
                        }
                        sending.error?.let { Words(it, style = Type.small, color = colors.red) }
                        Pill(if (sending.busy) "正在提交" else "提交", ::send, Modifier.fillMaxWidth(), enabled = ready, wide = true)
                    }
                }
            }
            val all = requests
            if (all == null) {
                if (signIn.signedIn) item("others") { Unfetched(refresh) }
            } else if (all.isNotEmpty()) item("others") {
                Card(title = "排队中") {
                    for (request in all) Item(request.college.name, about = "${request.school.name}，${request.votes} 人求收录", aboutLines = 1) {
                        Pill(if (request.mine) "已同求" else "同求", { pocket.act { pocket.schools.vote(request, !request.mine); refresh.go() } }, look = if (request.mine) Look.DONE else Look.TONAL)
                    }
                }
            }
        }
    }
}
