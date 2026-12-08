package app.kreda.widget

import app.kreda.data.Lesson
import app.kreda.data.LessonStatus
import app.kreda.ui.fullDay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** What the widget shows at [now], and when that next changes. */
data class WidgetModel(val label: String, val title: String, val detail: String, val footer: String, val until: LocalDateTime?) {
    companion object {
        private val hm = DateTimeFormatter.ofPattern("H:mm")

        fun of(lessons: List<Lesson>?, now: LocalDateTime): WidgetModel {
            if (lessons == null) return WidgetModel("KREDA", "Brak planu", "Otwórz aplikację, żeby go pobrać", "", null)
            val held = lessons.filter { it.status != LessonStatus.Cancelled && it.start != null && it.end != null }
                .sortedWith(compareBy({ it.date }, { it.start }))
            val today = now.toLocalDate()
            val time = now.toLocalTime()
            val current = held.firstOrNull { it.date == today && !time.isBefore(it.start) && time.isBefore(it.end) }
            val next = held.firstOrNull { it !== current && (it.date > today || (it.date == today && it.start!! > time)) }
            fun place(l: Lesson) = listOfNotNull("${l.start!!.format(hm)}–${l.end!!.format(hm)}", l.room?.let { "sala $it" }).joinToString(" · ")
            fun then(l: Lesson?) = if (l != null && l.date == today) "potem: ${l.subject}" + (l.room?.let { " ($it)" } ?: "") else ""

            if (current != null) return WidgetModel("TERAZ", current.subject, place(current), then(next), current.date.atTime(current.end))
            if (next == null) return WidgetModel("PLAN", "Brak kolejnych lekcji", "", "", today.plusDays(1).atStartOfDay())
            val label = when (next.date) {
                today -> "NASTĘPNA"
                today.plusDays(1) -> "JUTRO"
                else -> next.date.fullDay().uppercase()
            }
            val until = if (next.date == today) next.date.atTime(next.start) else today.plusDays(1).atStartOfDay()
            return WidgetModel(label, next.subject, place(next), "", until)
        }
    }
}
