package cn.mousebaoyan.mousepocket.today

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.core.together
import cn.mousebaoyan.mousepocket.core.unbroken
import cn.mousebaoyan.mousepocket.data.Choices
import cn.mousebaoyan.mousepocket.me.COHORT_ICONS
import cn.mousebaoyan.mousepocket.me.cohorts
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.schools.DIRECTIONS
import cn.mousebaoyan.mousepocket.ui.Card
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.PickRow
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.TextAction
import cn.mousebaoyan.mousepocket.ui.Tick
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.said
import cn.mousebaoyan.mousepocket.ui.toggleable
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Two questions, both of which can be passed by, and in (docs/experience.md §12). No signing in. */
@Composable
fun Welcome() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    fun done() = pocket.choices.change { copy(welcomed = true) }
    BackHandler(step == 1) { step = 0 }
    LaunchedEffect(Unit) {
        pocket.scope.launch {
            try {
                together({ pocket.schools.refreshSchools() }, { pocket.threads.refreshTags() }, { pocket.library.refresh() })
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
        }
    }
    Column(Modifier.fillMaxSize().background(colors.ground).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(Modifier.said("第 ${step + 1} 步，共 2 步"), Arrangement.spacedBy(5.dp)) {
                for (i in 0..1) {
                    val wide by animateDpAsState(if (i == step) 22.dp else 7.dp, label = "step")
                    Box(Modifier.size(wide, 7.dp).background(if (i == step) colors.teal else colors.edge, CircleShape))
                }
            }
            TextAction("跳过", ::done, Modifier.padding(horizontal = 12.dp), colors.soft)
        }
        AnimatedContent(step, Modifier.weight(1f), { slideInHorizontally { if (targetState == 1) it else -it } togetherWith slideOutHorizontally { if (targetState == 1) -it else it } }, label = "step") { at ->
            if (at == 0) Cohorts { change ->
                pocket.choices.change(change)
                step = 1
            } else Picks(choices)
        }
        if (step == 1) Row(Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
            Pill("上一步", { step = 0 }, Modifier.weight(1f), Look.QUIET, wide = true)
            Pill(if (choices.picked.isEmpty()) "完成" else "完成，已选 ${choices.picked.size} 所学校", ::done, Modifier.weight(1.8f), wide = true)
        }
    }
}

/** Whom the app is for decides what it shows. What is picked is seen to be, and goes on by itself. */
@Composable
private fun Cohorts(onPick: (Choices.() -> Choices) -> Unit) {
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.SpaceBetween) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 28.dp, bottom = 26.dp), Arrangement.spacedBy(8.dp)) {
            Mouse(size = 104.dp, asleep = false)
            Words("欢迎使用鼠兜", Modifier.padding(top = 14.dp), Type.hero)
            Words("选择你的届别，查看可以报名的项目", color = colors.soft)
        }
        Card(Modifier.padding(bottom = 18.dp)) {
            cohorts().forEachIndexed { i, (label, note, change) ->
                PickRow(label, picked == i, {
                    if (picked == null) scope.launch {
                        picked = i
                        delay(220)
                        onPick(change)
                    }
                }, note, COHORT_ICONS[i].first, COHORT_ICONS[i].second)
            }
        }
    }
}

/** Directions and schools, with what they are asked for: whoever has landed knows them, whoever applies wants them. */
@Composable
private fun Picks(choices: Choices) {
    val pocket = LocalContext.current.pocket
    SchoolPicks(choices.picked, { name -> pocket.choices.change { copy(picked = if (name in picked) picked - name else picked + name) } }, Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 8.dp)) {
            Words(if (choices.landed) "选择熟悉的方向和学校" else "选择关注的方向和学校", Modifier.padding(top = 14.dp), Type.hero.copy(fontSize = 26.sp))
            Words(if (choices.landed) "优先显示相关的提问，便于你解答" else "优先显示相关项目，有新通知时提醒你", Modifier.padding(top = 6.dp), color = colors.soft)
            Heading("方向，可多选")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (d in DIRECTIONS) Chip(d, d in choices.directions, { pocket.choices.change { copy(directions = if (d in directions) directions - d else directions + d) } })
            }
            Heading("学校，可多选")
        }
    }
}

/** Every school 鼠钟 knows by its emblem, the most talked about first; [head] goes before them. */
@Composable
fun SchoolPicks(picked: Set<String>, onPick: (String) -> Unit, modifier: Modifier = Modifier, head: @Composable () -> Unit) {
    val places by LocalContext.current.pocket.schools.places.collectAsStateWithLifecycle()
    LazyVerticalGrid(GridCells.Adaptive(82.dp), modifier, contentPadding = PaddingValues(start = EDGE, end = EDGE, bottom = 12.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) { head() }
        items(places.filter { it.school != null }.sortedByDescending { it.threads }, key = { it.name }) { place ->
            val on = place.name in picked
            Column(
                Modifier.clip(RoundedCornerShape(16.dp)).toggleable(on, role = Role.Checkbox) { onPick(place.name) }.padding(horizontal = 4.dp, vertical = 8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Box {
                    SchoolLogo(place.name, place.school?.logo, 50.dp)
                    if (on) Box(Modifier.align(Alignment.BottomEnd).size(22.dp).background(colors.paper, CircleShape).padding(1.5.dp)) { Tick(true, size = 19.dp) }
                }
                Words(unbroken(place.name), Modifier.heightIn(min = 34.dp), Type.tiny, if (on) colors.teal else colors.ink, lines = 2, align = TextAlign.Center, weight = if (on) FontWeight.SemiBold else null)
            }
        }
    }
}
