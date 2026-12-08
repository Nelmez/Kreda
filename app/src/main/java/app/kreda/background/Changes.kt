package app.kreda.background

import app.kreda.data.Lesson
import app.kreda.data.LessonStatus
import java.time.LocalDate

object Changes {
    /** Items whose key wasn't there last time. The very first look (seen == null) only sets the baseline. */
    fun <T> fresh(seen: Set<String>?, items: List<T>, key: (T) -> String): List<T> =
        if (seen == null) emptyList() else items.filter { key(it) !in seen }

    /** Upcoming substitutions and cancellations. */
    fun planChanges(lessons: List<Lesson>, today: LocalDate): List<Lesson> =
        lessons.filter { it.status != LessonStatus.Normal && !it.date.isBefore(today) }

    fun key(l: Lesson): String = "${l.date}|${l.position}|${l.subject}|${l.status}|${l.note}|${l.room}|${l.teacher}"
}
