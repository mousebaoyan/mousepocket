package cn.mousebaoyan.mousepocket.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.R
import cn.mousebaoyan.mousepocket.core.DEADLINE
import cn.mousebaoyan.mousepocket.core.KINDS
import cn.mousebaoyan.mousepocket.core.Moment
import cn.mousebaoyan.mousepocket.core.NoticeRef
import cn.mousebaoyan.mousepocket.core.Planned
import cn.mousebaoyan.mousepocket.core.Program
import cn.mousebaoyan.mousepocket.core.ProgramCollege
import cn.mousebaoyan.mousepocket.core.ProgramSchool
import cn.mousebaoyan.mousepocket.core.Stage
import cn.mousebaoyan.mousepocket.core.TimeValue
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.core.weekday
import cn.mousebaoyan.mousepocket.data.Keys
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.today.Due
import cn.mousebaoyan.mousepocket.today.agendaOf
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

/** What is ahead in the plan, on the home screen (docs/experience.md §11). */
sealed class PlanWidget : AppWidgetProvider() {
    /** [ahead] is everything to come, soonest first. */
    abstract fun draw(context: Context, ahead: List<Due>, today: LocalDate): RemoteViews

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        context.pocket.scope.launch {
            try {
                val now = now()
                val ahead = agendaOf(context.pocket.store.get(Keys.plan)?.value.orEmpty(), now)
                manager.updateAppWidget(ids, draw(context, ahead, now.beijingDay()))
            } finally {
                pending?.finish()
            }
        }
    }

    protected fun Context.program(due: Due) = pocket.notices.open("${BuildConfig.CLOCK}/programs/${due.planned.program.id}")
    protected fun Context.plan() = pocket.notices.open("${BuildConfig.CLOCK}/")

    companion object {
        private fun all() = listOf(CountdownWidget(), TodayWidget(), MonthWidget())

        /** The plan has changed. */
        suspend fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val now = now()
            val ahead = agendaOf(context.pocket.store.get(Keys.plan)?.value.orEmpty(), now)
            for (widget in all()) {
                val ids = manager.getAppWidgetIds(ComponentName(context, widget::class.java))
                if (ids.isNotEmpty()) manager.updateAppWidget(ids, widget.draw(context, ahead, now.beijingDay()))
            }
        }

        /** What the system shows when someone picks one, drawn like the real thing, with schools made up. */
        fun offer(context: Context) {
            val pocket = context.pocket
            // Once for each version of the app, as the widgets may look different in the next.
            if (Build.VERSION.SDK_INT < 35 || pocket.choices.now.previewed == BuildConfig.VERSION_CODE) return
            pocket.choices.change { copy(previewed = BuildConfig.VERSION_CODE) }
            val manager = AppWidgetManager.getInstance(context)
            val today = now().beijingDay()
            for (info in manager.getInstalledProvidersForPackage(context.packageName, null)) {
                val widget = all().first { it::class.java.name == info.provider.className }
                manager.setWidgetPreview(info.provider, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, widget.draw(context, madeUp(today), today))
            }
        }

        private fun madeUp(today: LocalDate): List<Due> = listOf(
            Triple("北辰大学", "计算机学院", Moment(DEADLINE, "报名截止", TimeValue("${today.plusDays(3)}", "17:00"), ends = true)),
            Triple("南屿大学", "软件学院", Moment("event:start", "活动开始", TimeValue("${today.plusDays(6)}"))),
            Triple("望川大学", "人工智能学院", Moment(DEADLINE, "报名截止", TimeValue("${today.plusDays(9)}"), ends = true)),
        ).map { (school, college, moment) ->
            Due(Planned(Program(0, ProgramSchool(school), ProgramCollege(0, college), "summer_camp", "", closes_at = 0, notice = NoticeRef("")), Stage.WANT.key), moment)
        }
    }
}

private fun away(day: LocalDate, today: LocalDate): String = when (val days = ChronoUnit.DAYS.between(today, day)) {
    0L -> "今天"
    1L -> "明天"
    else -> "$days 天"
}

class CountdownWidget : PlanWidget() {
    override fun draw(context: Context, ahead: List<Due>, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
        val due = ahead.firstOrNull { it.moment.isDeadline } ?: ahead.firstOrNull()
        if (due == null) {
            setTextViewText(R.id.number, "鼠兜")
            setTextViewText(R.id.title, "暂无临近的截止")
            setTextViewText(R.id.note, "点击「想报」后显示倒计时")
            setOnClickPendingIntent(android.R.id.background, context.plan())
        } else {
            // When comes before where: a college's name is often longer than the line.
            val hour = due.moment.value.time?.takeIf { due.moment.day == today }
            setTextViewText(R.id.number, hour ?: away(due.moment.day, today))
            setTextViewText(R.id.title, due.planned.program.school.name)
            setTextViewText(R.id.note, "${if (hour != null) "今天" else due.moment.value.text(today.year) + " "}${due.moment.label.removePrefix("报名")}\n${due.planned.program.college.name}")
            setOnClickPendingIntent(android.R.id.background, context.program(due))
        }
    }
}

class TodayWidget : PlanWidget() {
    override fun draw(context: Context, ahead: List<Due>, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_today).apply {
        setTextViewText(R.id.title, "${today.text(today.year)} ${today.weekday}")
        removeAllViews(R.id.rows)
        for (due in ahead.take(3)) addView(R.id.rows, RemoteViews(context.packageName, R.layout.widget_today_row).apply {
            val applying = due.moment.isDeadline
            setTextViewText(R.id.`when`, if (due.moment.day == today) due.moment.value.time ?: "今天" else away(due.moment.day, today))
            setTextColor(R.id.`when`, ContextCompat.getColor(context, if (applying) R.color.widget_clay else R.color.widget_teal))
            setTextViewText(R.id.what, "${due.planned.program.school.name} ${if (applying) KINDS[due.planned.program.kind] + "截止" else due.moment.label}")
            setOnClickPendingIntent(R.id.row, context.program(due))
        })
        if (ahead.isEmpty()) addView(R.id.rows, RemoteViews(context.packageName, R.layout.widget_today_row).apply {
            setTextViewText(R.id.`when`, "空闲")
            setTextColor(R.id.`when`, ContextCompat.getColor(context, R.color.widget_teal))
            setTextViewText(R.id.what, "计划中暂无安排")
        })
        setOnClickPendingIntent(android.R.id.background, context.plan())
    }
}

class MonthWidget : PlanWidget() {
    override fun draw(context: Context, ahead: List<Due>, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_month).apply {
        val clay = ContextCompat.getColor(context, R.color.widget_clay)
        val teal = ContextCompat.getColor(context, R.color.widget_teal)
        val byDay = ahead.groupBy { it.moment.day }
        setTextViewText(R.id.title, "${today.monthValue}月")
        removeAllViews(R.id.weeks)
        val first = today.withDayOfMonth(1)
        val start = first.minusDays(first.dayOfWeek.value - 1L)
        val weeks = (first.lengthOfMonth() + first.dayOfWeek.value - 1 + 6) / 7
        for (w in 0 until weeks) {
            val week = RemoteViews(context.packageName, R.layout.widget_week)
            for (d in 0 until 7) {
                val date = start.plusDays(w * 7L + d)
                week.addView(R.id.week, RemoteViews(context.packageName, R.layout.widget_day).apply {
                    if (date.month != today.month) return@apply setTextViewText(R.id.day, "")
                    setTextViewText(R.id.day, "${date.dayOfMonth}")
                    setTextColor(R.id.day, if (date == today) clay else ContextCompat.getColor(context, if (date < today) R.color.widget_soft else R.color.widget_ink))
                    if (date == today) setInt(R.id.day, "setBackgroundResource", R.drawable.widget_today_mark)
                    val due = byDay[date].orEmpty()
                    setTextViewText(R.id.dots, SpannableStringBuilder().apply {
                        if (due.any { it.moment.isDeadline }) append("●", ForegroundColorSpan(clay), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        if (due.any { !it.moment.isDeadline }) append("●", ForegroundColorSpan(teal), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    })
                })
            }
            addView(R.id.weeks, week)
        }
        setOnClickPendingIntent(android.R.id.background, context.plan())
    }
}
