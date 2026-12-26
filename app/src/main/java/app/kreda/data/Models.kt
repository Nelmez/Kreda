package app.kreda.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class Period(
    val id: Int,
    val number: Int,
    val level: Int,
    val current: Boolean,
    val start: LocalDate?,
    val end: LocalDate?,
)

/** One pupil the paired device can read. Kept as the raw server JSON so new fields survive app updates. */
data class Account(
    val tenant: String,
    val restUrl: String,
    val pupilId: Int,
    val unitId: Int,
    val constituentId: Int,
    val firstName: String,
    val lastName: String,
    val className: String?,
    val schoolName: String?,
    val periods: List<Period>,
    val messageBoxKey: String?,
    val raw: JSONObject,
) {
    val key: String get() = "$tenant:$unitId:$pupilId"
    val fullName: String get() = "$firstName $lastName".trim()
    val loginId: Int? get() = raw.obj("Pupil")?.int("LoginId") ?: raw.obj("Login")?.int("Id")
    val initials: String get() = (firstName.take(1) + lastName.take(1)).uppercase()

    fun currentPeriod(today: LocalDate = LocalDate.now()): Period? =
        periods.firstOrNull { it.current }
            ?: periods.firstOrNull { p -> p.start != null && p.end != null && !today.isBefore(p.start) && !today.isAfter(p.end) }
            ?: periods.maxByOrNull { it.id }

    /** Periods of the current school year (same level as the current one). */
    fun yearPeriods(): List<Period> {
        val cur = currentPeriod() ?: return periods
        return periods.filter { it.level == cur.level }.sortedBy { it.number }.ifEmpty { listOf(cur) }
    }

    companion object {
        fun parse(o: JSONObject, tenant: String): Account? {
            val pupil = o.obj("Pupil") ?: return null
            val unit = o.obj("Unit") ?: return null
            val rest = unit.str("RestURL") ?: return null
            val periods = o.arr("Periods").objects().map { p ->
                Period(
                    id = p.int("Id") ?: 0,
                    number = p.int("Number") ?: 1,
                    level = p.int("Level") ?: 0,
                    current = p.bool("Current"),
                    start = p.anyDate("StartAt", "Start"),
                    end = p.anyDate("EndAt", "End"),
                )
            }
            val constituent = o.obj("ConstituentUnit")
            return Account(
                tenant = tenant,
                restUrl = rest.trimEnd('/'),
                pupilId = pupil.int("Id") ?: return null,
                unitId = unit.int("Id") ?: 0,
                constituentId = constituent?.int("Id") ?: 0,
                firstName = pupil.str("FirstName") ?: "",
                lastName = pupil.str("Surname") ?: "",
                className = o.str("ClassDisplay"),
                schoolName = constituent?.str("Name") ?: unit.str("DisplayName") ?: unit.str("Name"),
                periods = periods,
                messageBoxKey = o.obj("MessageBox")?.str("GlobalKey"),
                raw = o,
            )
        }
    }
}

data class Grade(
    val id: Long,
    val subject: String,
    val subjectId: Int,
    val content: String,
    val value: Double?,
    val weight: Double,
    val category: String?,
    val column: String?,
    val comment: String?,
    val date: LocalDate?,
    val createdAt: LocalDateTime?,
    val teacher: String?,
)

data class SubjectGrades(
    val subjectId: Int,
    val name: String,
    val grades: List<Grade>,
    val average: Double?,
    val proposed: String?,
    val final: String?,
)

data class GradesData(val subjects: List<SubjectGrades>, val all: List<Grade>) {
    val overallAverage: Double?
        get() = subjects.mapNotNull { it.average }.takeIf { it.isNotEmpty() }?.average()
}

enum class LessonStatus { Normal, Changed, Cancelled }

data class Lesson(
    val date: LocalDate,
    val position: Int,
    val start: LocalTime?,
    val end: LocalTime?,
    val subject: String,
    val room: String?,
    val teacher: String?,
    val group: String?,
    val status: LessonStatus,
    val note: String?,
)

enum class PresenceKind { Present, Absent, Excused, Late, Exempt, Other }

data class Attendance(
    val date: LocalDate,
    val position: Int,
    val subject: String,
    val typeName: String,
    val symbol: String?,
    val kind: PresenceKind,
    val topic: String?,
    /** Lesson.LessonClassId: what the justification endpoint expects. */
    val lessonClassId: Int? = null,
    val justification: Justification? = null,
    /** e.g. "spóźnienie usprawiedliwione": counted as late, but nothing to excuse. */
    val alreadyExcused: Boolean = false,
) {
    val key: String get() = "$date#$position#${lessonClassId ?: subject}"

    /** Unexcused absence or late arrival with no pending/accepted request (a rejected one may be re-sent). */
    val canJustify: Boolean
        get() = lessonClassId != null && !alreadyExcused && (kind == PresenceKind.Absent || kind == PresenceKind.Late) &&
            (justification == null || justification == Justification.Rejected)
}

/** Lesson.JustificationStatus: 0 requested, 1 accepted, 2 rejected. */
enum class Justification { Requested, Accepted, Rejected;
    companion object { fun of(v: Int?): Justification? = v?.let { entries.getOrNull(it) } }
}

data class Exam(
    val id: Long,
    val date: LocalDate,
    val subject: String,
    val type: String,
    val content: String?,
    val teacher: String?,
)

data class Homework(
    val id: Long,
    val date: LocalDate,
    val subject: String,
    val content: String,
    val teacher: String?,
    val createdAt: LocalDate?,
)

data class Note(
    val id: Long,
    val date: LocalDate?,
    val positive: Boolean?,
    val content: String,
    val category: String?,
    val teacher: String?,
    val points: Int?,
)

data class Attachment(val name: String, val url: String?)

data class Message(
    val id: Long,
    val globalKey: String,
    val subject: String,
    val contentHtml: String,
    val sender: String,
    val receivers: List<String>,
    val sentAt: LocalDateTime?,
    val read: Boolean,
    val attachments: List<Attachment>,
    val important: Boolean,
    val senderKey: String? = null,
    val threadKey: String? = null,
) {
    val preview: String by lazy { htmlToPlain(contentHtml).replace('\n', ' ').take(160) }
}

// ---------------------------------------------------------------------------------------------
// Parsers. Every parser takes the raw "Envelope" JSON string, which is also what gets cached.
// ---------------------------------------------------------------------------------------------

object Parse {

    /** "5" -> 5.0, "4+" -> 4.5, "3-" -> 2.75; "+", "-", "nb" have no numeric value. */
    fun gradeValue(content: String): Double? {
        val c = content.trim()
        val base = c.trimEnd('+', '-').toDoubleOrNull() ?: return null
        if (base < 0 || base > 6) return null
        return when {
            c.endsWith("+") -> base + 0.5
            c.endsWith("-") -> base - 0.25
            else -> base
        }
    }

    fun grades(raw: String): GradesData {
        val root = JSONObject(raw)
        val grades = root.arr("grades").objects().mapNotNull { g ->
            val col = g.obj("Column") ?: return@mapNotNull null
            val subj = col.obj("Subject")
            val content = g.str("Content") ?: g.str("ContentRaw") ?: return@mapNotNull null
            Grade(
                id = g.long("Id") ?: 0,
                subject = subj?.str("Name") ?: "Przedmiot",
                subjectId = subj?.int("Id") ?: 0,
                content = content,
                value = g.dbl("Value") ?: gradeValue(content),
                weight = col.dbl("Weight") ?: 0.0,
                category = col.obj("Category")?.str("Name"),
                column = col.str("Name")?.takeUnless { it == col.obj("Category")?.str("Name") } ?: col.str("Code"),
                comment = g.str("Comment"),
                date = g.anyDate("ModifiedAt", "CreatedAt", "DateModify", "DateCreated"),
                createdAt = g.anyDateTime("CreatedAt", "ModifiedAt", "DateCreated", "DateModify"),
                teacher = g.obj("Creator").personName(),
            )
        }
        val averages = root.arr("averages").objects().mapNotNull { a ->
            val id = a.obj("Subject")?.int("Id") ?: return@mapNotNull null
            id to a.dbl("Average")
        }.toMap()
        val summary = root.arr("summary").objects().mapNotNull { s ->
            val subj = s.obj("Subject") ?: return@mapNotNull null
            (subj.int("Id") ?: 0) to Triple(subj.str("Name"), s.str("Entry_1"), s.str("Entry_2"))
        }.toMap()

        val bySubject = grades.groupBy { it.subjectId }
        // The summary lists every subject of the class, including the other group's. One with no grade and no
        // proposed or final mark has nothing to show anyway.
        val marked = summary.filterValues { it.second != null || it.third != null }.keys
        val ids = (bySubject.keys + marked).distinct()
        val subjects = ids.map { id ->
            val list = bySubject[id].orEmpty().sortedByDescending { it.createdAt ?: it.date?.atStartOfDay() }
            val s = summary[id]
            SubjectGrades(
                subjectId = id,
                name = list.firstOrNull()?.subject ?: s?.first ?: "Przedmiot",
                grades = list,
                average = averages[id] ?: weightedAverage(list),
                proposed = s?.second,
                final = s?.third,
            )
        }.sortedBy { it.name.lowercase() }
        return GradesData(subjects, grades.sortedByDescending { it.createdAt ?: it.date?.atStartOfDay() })
    }

    fun weightedAverage(list: List<Grade>): Double? {
        var sum = 0.0
        var w = 0.0
        for (g in list) {
            val v = g.value ?: continue
            if (g.weight <= 0) continue
            sum += v * g.weight
            w += g.weight
        }
        return if (w > 0) sum / w else null
    }

    fun lessons(raw: String): List<Lesson> = JSONArray(raw).objects().mapNotNull { l ->
        if (l.has("Visible") && !l.bool("Visible")) return@mapNotNull null
        val sub = l.obj("Substitution")
        val planned = l.anyDate("DateAt", "Date", "DateFrom") ?: return@mapNotNull null
        // A substitution can move the lesson to another day.
        val date = sub?.anyDate("ChangeDateAt", "DateAt") ?: planned
        val slot = sub?.obj("TimeSlot") ?: l.obj("TimeSlot")
        val reason = listOfNotNull(sub?.str("TeacherAbsenceEffectName"), sub?.str("Reason"))
            .distinct().joinToString(" · ").ifBlank { null }
        // Best effort: the API's change codes aren't documented. Treat class absence, the "cancelled"
        // change types and cancellation wording in the reason as "no lesson"; any other substitution is a change.
        val changeType = l.obj("Change")?.int("Type") ?: sub?.obj("Change")?.int("Type")
        val cancelled = sub != null && (
            sub.bool("ClassAbsence") ||
                // a substitution with neither subject nor teacher means "no lesson" (same rule as the vultron client)
                (sub.obj("Subject") == null && sub.obj("TeacherPrimary") == null && sub.obj("Room") == null) ||
                changeType == 1 || changeType == 4 ||
                reason?.contains("odwoł", ignoreCase = true) == true ||
                reason?.contains("zwolnien", ignoreCase = true) == true
            )
        Lesson(
            date = date,
            position = slot?.int("Position") ?: 0,
            start = parseTime(slot?.str("Start")),
            end = parseTime(slot?.str("End")),
            subject = sub?.obj("Subject")?.str("Name") ?: l.obj("Subject")?.str("Name")
                ?: l.str("Event") ?: "Wydarzenie",
            room = sub?.obj("Room")?.str("Code") ?: l.obj("Room")?.str("Code"),
            teacher = sub?.obj("TeacherPrimary").personName() ?: l.obj("TeacherPrimary").personName(),
            group = l.obj("Distribution")?.str("Name"),
            status = when {
                cancelled -> LessonStatus.Cancelled
                sub != null -> LessonStatus.Changed
                else -> LessonStatus.Normal
            },
            note = reason ?: if (sub != null && date != planned) "przeniesiona z ${planned.dayOfMonth}.${"%02d".format(planned.monthValue)}" else null,
        )
    }.sortedWith(compareBy({ it.date }, { it.start ?: LocalTime.MIN }, { it.position }))

    fun attendance(raw: String): List<Attendance> = JSONArray(raw).objects().mapNotNull { a ->
        val date = a.anyDate("DayAt", "Day", "DateAt", "Date") ?: return@mapNotNull null
        // No entry means the pupil wasn't on that lesson's register (e.g. the class's other group), or it
        // hasn't been filled in yet. Either way it is not part of their attendance.
        val t = a.obj("PresenceType") ?: return@mapNotNull null
        if (t.bool("Removed")) return@mapNotNull null
        val kind = when (t.int("CategoryId")) {
            1, 6 -> PresenceKind.Present
            2 -> PresenceKind.Absent
            3 -> PresenceKind.Excused
            4, 5 -> PresenceKind.Late
            7 -> PresenceKind.Exempt
            else -> null
        } ?: when {
            t.bool("Exemption") -> PresenceKind.Exempt
            t.bool("Late") -> PresenceKind.Late
            t.bool("Absence") && t.bool("Justified") -> PresenceKind.Excused
            t.bool("Absence") -> PresenceKind.Absent
            t.bool("Presence") -> PresenceKind.Present
            else -> PresenceKind.Other
        }
        Attendance(
            date = date,
            position = a.obj("TimeSlot")?.int("Position") ?: a.int("LessonNumber") ?: 0,
            subject = a.obj("Subject")?.str("Name") ?: "Lekcja",
            typeName = t.str("Name") ?: "Wpis",
            symbol = t.str("Symbol"),
            kind = kind,
            topic = a.str("Topic"),
            lessonClassId = a.int("LessonClassId"),
            justification = Justification.of(a.int("JustificationStatus")),
            alreadyExcused = t.int("CategoryId") == 5 || t.bool("AbsenceJustified") == true || t.bool("Justified") == true,
        )
    }.sortedWith(compareByDescending<Attendance> { it.date }.thenBy { it.position })

    fun exams(raw: String): List<Exam> = JSONArray(raw).objects().mapNotNull { e ->
        Exam(
            id = e.long("Id") ?: 0,
            date = e.anyDate("DeadlineAt", "Deadline", "DateAt", "Date") ?: return@mapNotNull null,
            subject = e.obj("Subject")?.str("Name") ?: "Przedmiot",
            type = e.str("Type") ?: when (e.int("TypeId")) {
                2 -> "Kartkówka"
                3 -> "Praca klasowa"
                else -> "Sprawdzian"
            },
            content = e.str("Content"),
            teacher = e.obj("Creator").personName(),
        )
    }.sortedBy { it.date }

    fun homework(raw: String): List<Homework> = JSONArray(raw).objects().mapNotNull { h ->
        Homework(
            id = h.long("Id") ?: 0,
            date = h.anyDate("DeadlineAt", "Deadline", "DateAt", "Date") ?: return@mapNotNull null,
            subject = h.obj("Subject")?.str("Name") ?: "Przedmiot",
            content = h.str("Content") ?: "",
            teacher = h.obj("Creator").personName(),
            createdAt = h.anyDate("CreatedAt", "DateAt", "DateCreated"),
        )
    }.sortedBy { it.date }

    fun notes(raw: String): List<Note> = JSONArray(raw).objects().map { n ->
        val points = n.int("Points")
        val flag = if (n.has("Positive") && !n.isNull("Positive")) n.bool("Positive") else null
        Note(
            id = n.long("Id") ?: 0,
            date = n.anyDate("ValidAt", "DateValid", "ModifiedAt", "DateModify", "CreatedAt"),
            // Schools with points send Positive=false for praise too, so the sign of the points wins over the flag.
            positive = if (points != null && points != 0) points > 0 else flag,
            content = n.str("Content") ?: "",
            category = n.obj("Category")?.str("Name"),
            teacher = n.obj("Creator").personName(),
            points = points,
        )
    }.sortedByDescending { it.date }

    fun messages(raw: String): List<Message> = JSONArray(raw).objects().mapNotNull { m ->
        if (m.bool("Withdrawn")) return@mapNotNull null
        Message(
            id = m.long("Id") ?: (m.str("Id")?.hashCode()?.toLong() ?: 0),
            globalKey = m.str("GlobalKey") ?: m.str("Id") ?: return@mapNotNull null,
            subject = m.str("Subject") ?: "(bez tematu)",
            contentHtml = m.str("Content") ?: "",
            sender = m.obj("Sender")?.str("Name") ?: "Nadawca",
            receivers = m.arr("Receiver").objects().mapNotNull { it.str("Name") },
            sentAt = m.anyDateTime("SentAt", "DateSent"),
            read = m.str("ReadAt") != null || m.obj("ReadAt") != null || m.obj("DateRead") != null || m.str("DateRead") != null,
            attachments = m.arr("Attachments").objects().map { Attachment(it.str("Name") ?: "Załącznik", it.str("Link")) },
            important = (m.int("Importance") ?: 0) > 0,
            senderKey = m.obj("Sender")?.str("GlobalKey"),
            threadKey = m.str("ThreadKey"),
        )
    }.sortedByDescending { it.sentAt }
}

fun htmlToPlain(html: String): String =
    html.replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'")
        .replace(Regex("[ \\t]+"), " ")
        .replace(Regex("\\n\\s*\\n+"), "\n")
        .trim()
