package app.kreda.widget

import app.kreda.data.Attendance
import app.kreda.data.Exam
import app.kreda.data.GradesData
import app.kreda.data.Homework
import app.kreda.data.Lesson
import app.kreda.data.LessonStatus
import app.kreda.data.Period
import app.kreda.data.PresenceKind
import app.kreda.data.SubjectAttendance
import app.kreda.data.inSemester
import app.kreda.ui.avg
import app.kreda.ui.dmShort
import app.kreda.ui.short
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.floor

/** What a list widget shows: a header and as many rows as fit. */
data class ListContent(
    val title: String,
    val badge: String,
    val rows: List<Row>,
    val empty: String,
    /** When the content next changes by itself. */
    val until: LocalDateTime? = null,
) {
    enum class Style { Normal, Highlight, Dim }

    data class Row(val left: String, val right: String, val style: Style = Style.Normal)

    companion object {
        private val hm = DateTimeFormatter.ofPattern("H:mm")
        private const val OPEN_APP = "Otwórz Kredę, żeby pobrać dane"

        /** Today's lessons, or the next school day's once today is over. [fit] rows, starting where the day is now. */
        fun day(lessons: List<Lesson>?, now: LocalDateTime, fit: Int): ListContent {
            if (lessons == null) return ListContent("PLAN", "", emptyList(), OPEN_APP)
            val today = now.toLocalDate()
            val time = now.toLocalTime()
            val overToday = lessons.none { it.date == today && it.status != LessonStatus.Cancelled && it.end != null && it.end > time }
            val date = lessons.map { it.date }.filter { it > today || (it == today && !overToday) }.minOrNull()
                ?: return ListContent("PLAN", "", emptyList(), "Brak kolejnych lekcji", today.plusDays(1).atStartOfDay())
            val list = lessons.filter { it.date == date }.sortedWith(compareBy({ it.start }, { it.position }))
            val rows = list.map { l ->
                val isNow = date == today && l.start != null && l.end != null && time >= l.start && time < l.end
                val past = date == today && l.end != null && time >= l.end
                val cancelled = l.status == LessonStatus.Cancelled
                Row(
                    "${l.start?.format(hm).orEmpty()}  ${l.subject}",
                    if (cancelled) "odwołana" else l.room.orEmpty(),
                    if (past || cancelled) Style.Dim else if (isNow) Style.Highlight else Style.Normal,
                )
            }
            // Keep the current lesson in view when the day doesn't fit.
            val firstOpen = if (date == today) list.indexOfFirst { it.end != null && it.end > time }.coerceAtLeast(0) else 0
            val from = firstOpen.coerceAtMost((rows.size - fit).coerceAtLeast(0))
            val boundaries = if (date == today) list.flatMap { listOfNotNull(it.start, it.end) }.filter { it > time } else emptyList()
            return ListContent(
                title = when (date) {
                    today -> "DZISIAJ"
                    today.plusDays(1) -> "JUTRO"
                    else -> "${date.dayOfWeek.short()} ${date.dmShort()}".uppercase()
                },
                badge = "",
                rows = rows.drop(from).take(fit),
                empty = "",
                until = boundaries.minOrNull()?.let { date.atTime(it) } ?: today.plusDays(1).atStartOfDay(),
            )
        }

        fun grades(data: GradesData?, fit: Int): ListContent {
            if (data == null) return ListContent("OCENY", "", emptyList(), OPEN_APP)
            return ListContent(
                title = "OCENY",
                badge = data.overallAverage?.avg().orEmpty(),
                rows = data.all.take(fit).map { Row(it.subject, it.content) },
                empty = "Nie ma jeszcze ocen",
            )
        }

        fun upcoming(exams: List<Exam>?, homework: List<Homework>?, today: LocalDate, fit: Int): ListContent {
            if (exams == null && homework == null) return ListContent("NADCHODZĄCE", "", emptyList(), OPEN_APP)
            fun whenText(d: LocalDate) = when (d) {
                today -> "dziś"
                today.plusDays(1) -> "jutro"
                else -> "%s %d.%02d".format(d.dayOfWeek.short().lowercase(), d.dayOfMonth, d.monthValue)
            }
            val items = exams.orEmpty().map { it.date to "${it.subject} · ${it.type.lowercase()}" } +
                homework.orEmpty().map { it.date to "${it.subject} · zadanie" }
            return ListContent(
                title = "NADCHODZĄCE",
                badge = "",
                rows = items.filter { it.first >= today }.sortedBy { it.first }.take(fit).map { (d, what) ->
                    Row(what, whenText(d), if (d <= today.plusDays(1)) Style.Highlight else Style.Normal)
                },
                empty = "Nic w planach",
                until = today.plusDays(1).atStartOfDay(),
            )
        }

        /** This semester's attendance, weakest subjects first. */
        fun attendance(list: List<Attendance>?, periods: List<Period>, today: LocalDate, fit: Int): ListContent {
            if (list == null) return ListContent("FREKWENCJA", "", emptyList(), OPEN_APP)
            val semester = list.inSemester(periods, today)
            val subjects = SubjectAttendance.of(semester)
            val counted = subjects.sumOf { it.total }
            val toExcuse = semester.count { it.canJustify && it.kind == PresenceKind.Absent }
            return ListContent(
                title = "FREKWENCJA",
                badge = if (counted > 0) "${floor(subjects.sumOf { it.present } * 100.0 / counted).toInt()}%" else "",
                rows = (
                    listOfNotNull(Row("Do usprawiedliwienia", "$toExcuse", Style.Highlight).takeIf { toExcuse > 0 }) +
                        subjects.map { Row(it.subject, "${floor(it.percent).toInt()}%", if (it.percent < 60) Style.Highlight else Style.Normal) }
                    ).take(fit),
                empty = "Nie ma jeszcze wpisów",
            )
        }
    }
}
