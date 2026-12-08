package app.kreda.data

import java.time.LocalDate

/** Attendance in one subject. Lateness counts as present; exemptions are not counted at all. */
data class SubjectAttendance(val subject: String, val present: Int, val total: Int) {
    val percent: Double get() = if (total > 0) present * 100.0 / total else 0.0

    /** How many more lessons in a row can be missed without dropping below 50%. */
    val canMiss: Int get() = (2 * present - total).coerceAtLeast(0)

    /** How many lessons in a row must be attended to get back to 50%. */
    val mustAttend: Int get() = (total - 2 * present).coerceAtLeast(0)

    companion object {
        fun of(list: List<Attendance>): List<SubjectAttendance> = list
            .filter { it.kind != PresenceKind.Exempt && it.kind != PresenceKind.Other }
            .groupBy { it.subject }
            .map { (subject, l) ->
                SubjectAttendance(subject, l.count { it.kind == PresenceKind.Present || it.kind == PresenceKind.Late }, l.size)
            }
            .sortedWith(compareBy({ it.percent }, { it.subject.lowercase() }))
    }
}

/** "What happens to my average" arithmetic on (value, weight) pairs. */
object GradeCalc {
    data class Entry(val value: Double, val weight: Double)

    val grades = listOf("1", "1+", "2-", "2", "2+", "3-", "3", "3+", "4-", "4", "4+", "5-", "5", "5+", "6-", "6")

    fun entries(list: List<Grade>): List<Entry> =
        list.mapNotNull { g -> g.value?.takeIf { g.weight > 0 }?.let { Entry(it, g.weight) } }

    fun average(entries: List<Entry>): Double? {
        val w = entries.sumOf { it.weight }
        return if (w > 0) entries.sumOf { it.value * it.weight } / w else null
    }

    /** The lowest single grade of [weight] that lifts the average to [target], or null if even a 6 won't. */
    fun needed(entries: List<Entry>, target: Double, weight: Double): String? =
        grades.firstOrNull { g ->
            val avg = average(entries + Entry(Parse.gradeValue(g)!!, weight)) ?: return@firstOrNull false
            avg >= target - 1e-9
        }
}

/** The semester [today] falls in, if the diary says when semesters start and end. */
fun semesterOf(periods: List<Period>, today: LocalDate): Period? =
    periods.firstOrNull { p -> p.start != null && p.end != null && !today.isBefore(p.start) && !today.isAfter(p.end) }

fun List<Attendance>.inSemester(periods: List<Period>, today: LocalDate): List<Attendance> {
    val s = semesterOf(periods, today) ?: return this
    return filter { !it.date.isBefore(s.start) && !it.date.isAfter(s.end) }
}

/** What missing several lessons at once would do, subject by subject and overall. */
data class SkipPlan(
    val subjects: List<Item>,
    /** All subjects together, before and after; null when nothing is recorded yet. */
    val overall: Pair<Double, Double>?,
    val verdict: SkipAdvice.Verdict?,
) {
    /** [advice] is null for a subject with no recorded lessons. */
    data class Item(val subject: String, val count: Int, val advice: SkipAdvice?)

    companion object {
        fun of(attendance: List<Attendance>, skipped: List<Lesson>, periods: List<Period>, today: LocalDate): SkipPlan {
            val items = skipped.groupingBy { it.subject }.eachCount()
                .map { (subject, n) -> Item(subject, n, SkipAdvice.of(attendance, subject, periods, today, n)) }
                // Worst first.
                .sortedWith(compareByDescending<Item> { it.advice?.verdict?.ordinal ?: -1 }.thenBy { it.advice?.after?.percent ?: 101.0 })
            val all = SubjectAttendance.of(attendance.inSemester(periods, today))
            val present = all.sumOf { it.present }
            val total = all.sumOf { it.total }
            val overall = if (total > 0) present * 100.0 / total to present * 100.0 / (total + skipped.size) else null
            var verdict = items.mapNotNull { it.advice?.verdict }.maxByOrNull { it.ordinal }
            if (overall != null && overall.second < 50) verdict = SkipAdvice.Verdict.No
            return SkipPlan(items, overall, verdict)
        }
    }
}

/** What missing [count] more lessons of a subject would do. */
data class SkipAdvice(val now: SubjectAttendance, val after: SubjectAttendance, val verdict: Verdict) {
    enum class Verdict { Safe, Careful, No }

    companion object {
        fun of(attendance: List<Attendance>, subject: String, periods: List<Period>, today: LocalDate, count: Int = 1): SkipAdvice? {
            val now = SubjectAttendance.of(attendance.inSemester(periods, today)).firstOrNull { it.subject == subject } ?: return null
            val after = now.copy(total = now.total + count)
            val verdict = when {
                after.percent < 50 -> Verdict.No
                after.percent < 75 || after.canMiss < 2 -> Verdict.Careful
                else -> Verdict.Safe
            }
            return SkipAdvice(now, after, verdict)
        }
    }
}
