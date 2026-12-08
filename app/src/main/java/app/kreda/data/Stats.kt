package app.kreda.data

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
