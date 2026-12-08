package app.kreda.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import app.kreda.R
import java.time.LocalDateTime

/** The current or next lesson. */
class LessonWidget : KredaWidget() {
    override fun draw(context: Context, manager: AppWidgetManager, ids: IntArray, data: WidgetData) {
        val model = WidgetModel.of(data.lessons(), LocalDateTime.now())
        val views = RemoteViews(context.packageName, R.layout.widget_lesson).apply {
            setTextViewText(R.id.widget_label, model.label)
            setTextViewText(R.id.widget_title, model.title)
            setTextViewText(R.id.widget_detail, model.detail)
            setTextViewText(R.id.widget_footer, model.footer)
            setOnClickPendingIntent(R.id.widget_root, Widgets.openApp(context))
        }
        manager.updateAppWidget(ids, views)
        model.until?.let { Widgets.wakeAt(context, javaClass, it, ids) }
    }
}
