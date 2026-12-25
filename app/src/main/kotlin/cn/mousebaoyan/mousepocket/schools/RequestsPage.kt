package cn.mousebaoyan.mousepocket.schools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.InclusionRequest
import cn.mousebaoyan.mousepocket.core.meant
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Cell
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.Field
import cn.mousebaoyan.mousepocket.ui.Item
import cn.mousebaoyan.mousepocket.ui.Labelled
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.Screen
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

/** What someone typed as an address of a site, made one: people leave out how it starts. Null where it can't be one. */
private fun siteOf(typed: String): String? = (if ("://" in typed) typed else "https://$typed").takeIf { Regex("https?://[^\\s/]+\\.[^\\s/]{2,}(/\\S*)?").matches(it) }

/** The shortest whole name there is has as many characters: 北京大学, 软件学院. */
private const val WHOLE = 4

/** 求收录: which college 鼠钟 should watch next, and what others have asked for. */
@Composable
fun RequestsPage(screen: Screen.Requests) {
    val pocket = LocalContext.current.pocket
    val signIn = rememberSignIn()
    val focus = LocalFocusManager.current
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    val school = rememberTextFieldState(screen.school)
    val college = rememberTextFieldState()
    val site = rememberTextFieldState(screen.site)
    var requests by remember { mutableStateOf<List<InclusionRequest>?>(null) }
    val refresh = rememberRefresh(Unit) { if (signIn.signedIn) requests = pocket.schools.requests() }
    val sending = rememberSending()
    val (name, part, link) = listOf(school, college, site).map { it.text.toString().trim() }
    val lacking = when {
        name.length < WHOLE -> "请填写学校全称"
        part.length < WHOLE -> "请填写学院全称"
        link.isNotEmpty() && siteOf(link) == null -> "请填写完整的学院官网链接"
        else -> null
    }
    // Said once someone means to send it, and gone as soon as it is mended.
    var tried by remember { mutableStateOf(false) }
    fun send() {
        tried = lacking != null
        if (lacking == null) signIn.then {
            sending.go {
                pocket.schools.request(name, part, link.ifEmpty { null }?.let(::siteOf))
                // Another college of the same school may be next, which has a site of its own.
                college.clearText()
                site.clearText()
                focus.clearFocus()
                pocket.say("已提交，收录后会提醒你")
                refresh.go()
            }
        }
    }
    Column(Modifier.fillMaxSize().background(colors.ground).imePadding()) {
        TopBar("求收录")
        LazyColumn(Modifier.weight(1f), contentPadding = listPadding()) {
            item("ask") {
                Card {
                    Cell(space = 14.dp) {
                        Words("提交后，鼠钟将收集该学院发布的保研通知", style = Type.small, color = colors.soft)
                        Still(sending.busy) {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Labelled("学校全称") {
                                    Field(school, "如「西安电子科技大学」", Modifier.fillMaxWidth(), keys = NEXT)
                                    val meant = places.meant(name).take(4)
                                    if (meant.isNotEmpty() && places.none { it.name == name }) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (one in meant) Chip(one, false, { school.setTextAndPlaceCursorAtEnd(one) }) }
                                }
                                Labelled("学院全称") { Field(college, "如「计算机科学与技术学院」", Modifier.fillMaxWidth(), keys = NEXT) }
                                Labelled("学院官网链接", optional = true) {
                                    Field(site, "如 https://cs.xidian.edu.cn", Modifier.fillMaxWidth(), keys = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done), onGo = ::send)
                                }
                            }
                        }
                        (lacking?.takeIf { tried } ?: sending.error)?.let { Words(it, style = Type.small, color = colors.red) }
                        Pill(if (sending.busy) "正在提交" else "提交", ::send, Modifier.fillMaxWidth(), enabled = !sending.busy, wide = true)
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

private val NEXT = KeyboardOptions(imeAction = ImeAction.Next)
