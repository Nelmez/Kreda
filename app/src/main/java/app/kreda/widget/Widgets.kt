package app.kreda.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import app.kreda.MainActivity
import app.kreda.R
import app.kreda.background.SyncWorker
import java.time.LocalDateTime
import java.time.ZoneId

/** Shared plumbing of the home screen widgets. */
abstract class KredaWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) =
        Widgets.refresh(context)

    override fun onEnabled(context: Context) {
        SyncWorker.schedule(context)
        SyncWorker.runOnce(context)
    }

    override fun onDisabled(context: Context) = SyncWorker.schedule(context)

    abstract fun draw(context: Context, manager: AppWidgetManager, ids: IntArray, data: WidgetData)
}

object Widgets {
    private val all: List<KredaWidget> by lazy { listOf(LessonWidget(), DayWidget(), GradesWidget(), UpcomingWidget(), AttendanceWidget()) }

    private fun ids(context: Context, type: Class<out KredaWidget>): IntArray =
        AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, type)) ?: IntArray(0)

    fun has(context: Context, type: Class<out KredaWidget>): Boolean = ids(context, type).isNotEmpty()

    fun any(context: Context): Boolean = all.any { has(context, it.javaClass) }

    fun refresh(context: Context) {
        val placed = all.map { it to ids(context, it.javaClass) }.filter { it.second.isNotEmpty() }
        if (placed.isEmpty()) return
        val data = WidgetData(context)
        val manager = AppWidgetManager.getInstance(context)
        placed.forEach { (widget, ids) -> widget.draw(context, manager, ids, data) }
    }

    fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    /** Exact when allowed (an inexact alarm can be half an hour late); RTC, so it never wakes a sleeping phone. */
    fun wakeAt(context: Context, type: Class<out KredaWidget>, at: LocalDateTime, ids: IntArray) {
        val intent = Intent(context, type)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        val pending = PendingIntent.getBroadcast(context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val time = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1_000
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, time, pending)
        } else {
            alarms.set(AlarmManager.RTC, time, pending)
        }
    }
}

/** A widget made of a header and rows; subclasses only say what goes in it. */
abstract class ListWidget : KredaWidget() {
    abstract fun content(data: WidgetData, fit: Int): ListContent

    override fun draw(context: Context, manager: AppWidgetManager, ids: IntArray, data: WidgetData) {
        var until: LocalDateTime? = null
        for (id in ids) {
            val content = content(data, rowsThatFit(context, manager, id))
            until = content.until
            val views = RemoteViews(context.packageName, R.layout.widget_list)
            views.setTextViewText(R.id.list_title, content.title)
            views.setTextViewText(R.id.list_badge, content.badge)
            views.removeAllViews(R.id.list_rows)
            content.rows.forEach { row ->
                val line = RemoteViews(context.packageName, R.layout.widget_row)
                line.setTextViewText(R.id.row_left, row.left)
                line.setTextViewText(R.id.row_right, row.right)
                val color = when (row.style) {
                    ListContent.Style.Normal -> 0xFFFFFFFF
                    ListContent.Style.Highlight -> 0xFFF4B940
                    ListContent.Style.Dim -> 0x80FFFFFF
                }.toInt()
                line.setTextColor(R.id.row_left, color)
                line.setTextColor(R.id.row_right, color)
                views.addView(R.id.list_rows, line)
            }
            if (content.rows.isEmpty()) {
                val line = RemoteViews(context.packageName, R.layout.widget_row)
                line.setTextViewText(R.id.row_left, content.empty)
                line.setTextViewText(R.id.row_right, "")
                views.addView(R.id.list_rows, line)
            }
            views.setOnClickPendingIntent(R.id.list_root, Widgets.openApp(context))
            manager.updateAppWidget(id, views)
        }
        until?.let { Widgets.wakeAt(context, javaClass, it, ids) }
    }

    private fun rowsThatFit(context: Context, manager: AppWidgetManager, id: Int): Int {
        // In portrait the widget's real height is the "max" one.
        val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
        val scale = context.resources.configuration.fontScale
        return ((height - 22 - 20 * scale) / (20 * scale)).toInt().coerceIn(1, 12)
    }
}

class DayWidget : ListWidget() {
    override fun content(data: WidgetData, fit: Int) = ListContent.day(data.lessons(), LocalDateTime.now(), fit)
}

class GradesWidget : ListWidget() {
    override fun content(data: WidgetData, fit: Int) = ListContent.grades(data.grades(), fit)
}

class UpcomingWidget : ListWidget() {
    override fun content(data: WidgetData, fit: Int) =
        ListContent.upcoming(data.exams(), data.homework(), LocalDateTime.now().toLocalDate(), fit)
}

class AttendanceWidget : ListWidget() {
    override fun content(data: WidgetData, fit: Int) = ListContent.attendance(
        data.attendance(), data.account?.yearPeriods().orEmpty(), LocalDateTime.now().toLocalDate(), fit,
    )
}
