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
import app.kreda.data.DemoData
import app.kreda.data.Lesson
import app.kreda.data.Parse
import app.kreda.data.Repository
import app.kreda.mondayOf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Home screen widget with the current or next lesson, drawn from the saved timetable (no network here). */
class LessonWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onEnabled(context: Context) = SyncWorker.schedule(context)

    override fun onDisabled(context: Context) = SyncWorker.schedule(context)

    companion object {
        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, LessonWidget::class.java)) ?: IntArray(0)

        fun exists(context: Context): Boolean = ids(context).isNotEmpty()

        fun refresh(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val now = LocalDateTime.now()
            val model = WidgetModel.of(savedLessons(context), now)
            val views = RemoteViews(context.packageName, R.layout.widget_lesson).apply {
                setTextViewText(R.id.widget_label, model.label)
                setTextViewText(R.id.widget_title, model.title)
                setTextViewText(R.id.widget_detail, model.detail)
                setTextViewText(R.id.widget_footer, model.footer)
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
                )
            }
            AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
            model.until?.let { wakeAt(context, it, ids) }
        }

        private fun savedLessons(context: Context): List<Lesson>? {
            val repo = Repository(context)
            val accounts = repo.accounts()
            val a = accounts.firstOrNull { it.key == repo.selectedKey } ?: accounts.firstOrNull() ?: return null
            val monday = mondayOf(LocalDate.now())
            val weeks = listOf(monday, monday.plusWeeks(1)).mapNotNull { m ->
                val raw = if (repo.demo) DemoData.timetable(m) else repo.cached("${a.key}|week:$m")
                raw?.let { runCatching { Parse.lessons(it) }.getOrNull() }
            }
            return if (weeks.isEmpty()) null else weeks.flatten()
        }

        /** Exact when allowed (an inexact alarm can be half an hour late); RTC, so it never wakes a sleeping phone. */
        private fun wakeAt(context: Context, at: LocalDateTime, ids: IntArray) {
            val intent = Intent(context, LessonWidget::class.java)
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
}
