package cn.mousebaoyan.mousepocket.today

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.mousebaoyan.mousepocket.core.ApiException
import cn.mousebaoyan.mousepocket.me.WhoChoice
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.schools.DIRECTIONS
import cn.mousebaoyan.mousepocket.ui.Chip
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Heading
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Look
import cn.mousebaoyan.mousepocket.ui.Mark
import cn.mousebaoyan.mousepocket.ui.Mouse
import cn.mousebaoyan.mousepocket.ui.Pill
import cn.mousebaoyan.mousepocket.ui.SchoolLogo
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import java.io.IOException
import kotlinx.coroutines.launch

/** Two questions, both of which can be passed by, and in (docs/experience.md §12). No signing in. */
@Composable
fun Welcome() {
    val pocket = LocalContext.current.pocket
    val choices by pocket.choices.flow.collectAsStateWithLifecycle()
    val places by pocket.schools.places.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    fun done() = pocket.choices.change { copy(welcomed = true) }
    BackHandler(step == 1) { step = 0 }
    LaunchedEffect(Unit) {
        pocket.scope.launch {
            try {
                pocket.schools.refreshDaily()
                pocket.threads.refreshTags()
            } catch (_: IOException) {
            } catch (_: ApiException) {
            }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), Arrangement.End) { Pill("跳过", ::done, look = Look.QUIET) }
        if (step == 0) Column(Modifier.weight(1f).padding(horizontal = EDGE), Arrangement.Center) {
            Mouse(size = 92.dp, asleep = false)
            Words("选择届别", Modifier.padding(top = 18.dp, bottom = 6.dp), Type.page)
            Words("届别指本科毕业、研究生入学的年份", style = Type.small, color = colors.soft)
            WhoChoice(choices) { change ->
                pocket.choices.change(change)
                step = 1
            }
        } else LazyVerticalGrid(GridCells.Adaptive(84.dp), Modifier.weight(1f), contentPadding = PaddingValues(horizontal = EDGE - 6.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(horizontal = 6.dp)) {
                    Words("选择方向和学校", style = Type.page)
                    Heading("方向")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (d in DIRECTIONS) Chip(d, d in choices.directions, { pocket.choices.change { copy(directions = if (d in directions) directions - d else directions + d) } })
                    }
                    Heading("学校（之后可随时更改）")
                }
            }
            items(places.filter { it.school != null }.sortedByDescending { it.threads }, key = { it.name }) { place ->
                val on = place.name in choices.picked
                Column(
                    Modifier.clickable(role = Role.Checkbox) { pocket.choices.change { copy(picked = if (on) picked - place.name else picked + place.name) } }.padding(6.dp),
                    Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
                ) {
                    Box {
                        SchoolLogo(place.name, place.school?.logo, 50.dp)
                        if (on) Box(Modifier.align(Alignment.BottomEnd).size(20.dp).background(colors.teal, CircleShape), Alignment.Center) { Mark(Icons.Check, 13.dp, colors.onTeal, "已选") }
                    }
                    Words(place.name, style = Type.tiny, lines = 2, align = TextAlign.Center, color = if (on) colors.teal else colors.ink, weight = if (on) FontWeight.SemiBold else null)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(EDGE), Arrangement.spacedBy(10.dp)) {
            if (step == 1) {
                Pill("上一步", { step = 0 }, Modifier.weight(1f), Look.QUIET, wide = true)
                Pill("完成", ::done, Modifier.weight(1.6f), wide = true)
            }
        }
    }
}
