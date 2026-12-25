package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.Period
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.data.now
import java.time.LocalDate

/** What a list is narrowed by, in a line over it that goes on to the right where there is no room. */
@Composable
fun Filters(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = SIDE + 4.dp).padding(bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content,
)

/** The period a list shows, and a choice of others. */
@Composable
fun PeriodChip(period: Period, onPick: (Period) -> Unit) = Periods(period, onPick) { label, onOpen -> Chip(label, !period.isAll, onOpen, icon = Icons.Calendar) }

/** The same beside [Tabs]. */
@Composable
fun PeriodAction(period: Period, onPick: (Period) -> Unit) = Periods(period, onPick) { label, onOpen -> Narrower(if (period.isAll) "时间" else label, Icons.Calendar, !period.isAll, onOpen) }

/** What narrows the list under [Tabs], at their end; [on] says that it does. */
@Composable
fun Narrower(text: String, icon: ImageVector, on: Boolean, onOpen: () -> Unit) =
    Press(onOpen, CircleShape, inside = Modifier.background(if (on) colors.tealWash else Color.Transparent).padding(horizontal = 11.dp, vertical = 6.dp)) {
        Mark(icon, 19.dp, if (on) colors.teal else colors.soft)
        Words(text, style = Type.small, color = if (on) colors.teal else colors.soft, lines = 1, weight = FontWeight.Medium)
    }

@Composable
private fun Periods(period: Period, onPick: (Period) -> Unit, opener: @Composable (label: String, onOpen: () -> Unit) -> Unit) {
    val year = remember { now().beijingDay().year }
    var choosing by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    opener(period.label(year)) { choosing = true }
    if (choosing) Sheet({ choosing = false }, "时间") {
        for (one in Period.USUAL) SheetPick(one.label(year), one == period, { choosing = false; onPick(one) })
        SheetPick("自定义时间段", period.from != null, { choosing = false; picking = true }, period.label(year).takeIf { period.from != null })
    }
    if (picking) DaysPicker(period, { picking = false }) { picking = false; onPick(it) }
}

/** The same choices side by side, where there is room for them. */
@Composable
fun PeriodChips(period: Period, onPick: (Period) -> Unit) {
    val year = remember { now().beijingDay().year }
    var picking by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (one in Period.USUAL) Chip(one.label(year), one == period, { onPick(one) })
        Chip(if (period.from == null) "自定义时间段" else period.label(year), period.from != null, { picking = true })
    }
    if (picking) DaysPicker(period, { picking = false }) { picking = false; onPick(it) }
}

private const val DAY = 86_400_000L

/** From one day to another, none of them still to come; one alone is both. */
@Composable
fun DaysPicker(before: Period, onClose: () -> Unit, onPick: (Period) -> Unit) {
    val today = remember { now().beijingDay() }
    fun at(day: String?) = day?.let { LocalDate.parse(it).toEpochDay() * DAY }
    val state = rememberDateRangePickerState(
        at(before.from), at(before.to), today.toEpochDay() * DAY, yearRange = 2024..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY <= today.toEpochDay()
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    fun day(millis: Long?) = millis?.let { "${LocalDate.ofEpochDay(it / DAY)}" }
    val from = day(state.selectedStartDateMillis)
    val picked = from?.let { Period(from = it, to = day(state.selectedEndDateMillis) ?: it) }
    DatePickerDialog(
        onClose, { Say("确定", { picked?.let(onPick) }, enabled = picked != null) }, dismissButton = { Say("取消", onClose, colors.soft) },
        colors = DatePickerDefaults.colors(containerColor = colors.paper),
    ) {
        DateRangePicker(
            state, Modifier.weight(1f), title = null, showModeToggle = false, colors = DatePickerDefaults.colors(containerColor = colors.paper),
            headline = { Words(picked?.label(today.year) ?: "请选择开始和结束日期", Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp), Type.title) },
        )
    }
}
