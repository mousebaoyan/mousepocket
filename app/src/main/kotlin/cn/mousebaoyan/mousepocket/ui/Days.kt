package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.unix
import cn.mousebaoyan.mousepocket.core.weekday
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.remind.whenText
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.launch

/** The first threads on the forum are from that year. */
private val OLDEST = LocalDate.of(2024, 1, 1)
private val DAY = 42.dp
private val ROW = 40.dp

/** From one day to another, none of them still to come; one alone is both. */
@Composable
fun DaysPicker(before: Period, onClose: () -> Unit, onPick: (Period) -> Unit) {
    val today = rememberToday()
    var from by remember { mutableStateOf(before.from?.let(LocalDate::parse)) }
    var to by remember { mutableStateOf(before.to?.let(LocalDate::parse)) }
    val picked = from?.let { it..(to ?: it) }
    val period = picked?.let { Period(from = "${it.start}", to = "${it.endInclusive}") }
    Picking(period?.label(today.year) ?: "选择开始和结束日期", onClose, { period?.let(onPick) }, enabled = period != null) {
        Month(picked, OLDEST..today, to ?: from ?: today) { day ->
            val start = from
            if (start == null || to != null || day < start) {
                from = day
                to = null
            } else to = day
        }
    }
}

/** A day and a time of it, in Beijing's; to tell of something, one [before] it is over. */
@Composable
fun WhenPicker(onClose: () -> Unit, start: Long = now() + 86_400, hour: Int = 9, before: Moment? = null, onPick: (Long) -> Unit) {
    val today = rememberToday()
    var day by remember { mutableStateOf(start.beijingDay()) }
    var time by remember { mutableStateOf(LocalTime.of(hour, 0)) }
    val at = day.atTime(time).unix()
    val wrong = if (at <= now()) "该时间已过" else if (before != null && at >= before.over) "请选择 ${before.text(today.year)} 之前的时间" else null
    Picking(whenText(at), onClose, { onPick(at) }, enabled = wrong == null) {
        Month(day..day, today..(before?.day ?: today.plusYears(1)), day) { day = it }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Wheel("小时", (0..23).toList(), hour) { time = time.withHour(it) }
            Words(":", Modifier.padding(horizontal = 8.dp), Type.title)
            Wheel("分钟", (0..55 step 5).toList(), 0) { time = time.withMinute(it) }
        }
        Words(wrong.orEmpty(), Modifier.fillMaxWidth(), Type.small, colors.clay, align = TextAlign.Center)
    }
}

@Composable
private fun Picking(title: String, onClose: () -> Unit, onDone: () -> Unit, enabled: Boolean, content: @Composable ColumnScope.() -> Unit) = Sheet(onClose, title, full = true) {
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
    Pill("确定", onDone, Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 10.dp), wide = true, enabled = enabled)
}

/** The days of a month, with others to either side. What is [picked] is one stretch, and only days that are [open] can be. */
@Composable
private fun Month(picked: ClosedRange<LocalDate>?, open: ClosedRange<LocalDate>, start: LocalDate, onPick: (LocalDate) -> Unit) {
    var first by remember { mutableStateOf(start.withDayOfMonth(1)) }
    val today = rememberToday()
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Tap(Icons.Back, "上个月", { first = first.minusMonths(1) }, enabled = first > open.start)
        Words("${first.year}年${first.monthValue}月", Modifier.weight(1f), Type.item, align = TextAlign.Center)
        Tap(Icons.Next, "下个月", { first = first.plusMonths(1) }, enabled = first.plusMonths(1) <= open.endInclusive)
    }
    val monday = first.minusDays(first.dayOfWeek.value - 1L)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row { for (i in 0L..6) Words(monday.plusDays(i).weekday.removePrefix("周"), Modifier.weight(1f), Type.tiny, colors.soft, align = TextAlign.Center) }
        // Six weeks whatever the month, so that what is under them stays where it is.
        for (week in 0L..5) Row {
            for (i in 0L..6) {
                val day = monday.plusDays(week * 7 + i)
                if (day.month == first.month) Day(day, day in open, day == today, picked) { onPick(day) } else Box(Modifier.weight(1f).height(DAY))
            }
        }
    }
}

@Composable
private fun RowScope.Day(day: LocalDate, open: Boolean, today: Boolean, picked: ClosedRange<LocalDate>?, onPick: () -> Unit) {
    val within = picked != null && day in picked
    val end = within && (day == picked.start || day == picked.endInclusive)
    val wash = colors.tealWash
    Box(
        Modifier.weight(1f).height(DAY).drawBehind {
            if (!within) return@drawBehind
            // From the middle of the first to the middle of the last.
            val left = if (day == picked.start) size.width / 2 else 0f
            val right = if (day == picked.endInclusive) size.width / 2 else size.width
            drawRect(wash, Offset(left, 3.dp.toPx()), Size(right - left, size.height - 6.dp.toPx()))
        },
        Alignment.Center,
    ) {
        Box(
            Modifier.size(DAY - 6.dp).clip(CircleShape).background(if (end) colors.teal else if (today && !within) colors.bubble else Color.Transparent)
                .clickable(enabled = open, role = Role.Button, onClick = onPick)
                .semantics {
                    contentDescription = "${day.text(day.year)} ${day.weekday}"
                    selected = within
                },
            Alignment.Center,
        ) { Words("${day.dayOfMonth}", color = if (end) colors.onTeal else if (open) colors.ink else colors.soft.copy(alpha = 0.45f)) }
    }
}

/** Numbers to turn, of which the one in the middle holds. */
@Composable
private fun Wheel(label: String, numbers: List<Int>, start: Int, onTurn: (Int) -> Unit) {
    val list = rememberLazyListState(numbers.indexOf(start))
    val scope = rememberCoroutineScope()
    val at by remember { derivedStateOf { list.firstVisibleItemIndex } }
    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress to at }.filterNot { (turning, _) -> turning }.collect { (_, at) -> onTurn(numbers[at]) } }
    Box(
        Modifier.width(76.dp).height(ROW * 3).nestedScroll(Kept).clearAndSetSemantics {
            contentDescription = label
            stateDescription = "${numbers[at]}"
            progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat(), 0f..numbers.lastIndex.toFloat(), numbers.size - 2)
            setProgress { to -> scope.launch { list.scrollToItem(to.roundToInt().coerceIn(numbers.indices)) }; true }
        },
        Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(ROW).background(colors.bubble, RoundedCornerShape(12.dp)))
        LazyColumn(state = list, contentPadding = PaddingValues(vertical = ROW), verticalArrangement = Arrangement.Top, flingBehavior = rememberSnapFlingBehavior(list)) {
            items(numbers) { number ->
                Box(Modifier.fillMaxWidth().height(ROW), Alignment.Center) { Words("$number".padStart(2, '0'), style = Type.title.copy(fontFeatureSettings = "tnum"), color = if (number == numbers[at]) colors.ink else colors.soft) }
            }
        }
    }
}

/** What a wheel leaves of a pull at its end isn't one at the sheet it is on. */
private object Kept : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}
