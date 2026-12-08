package app.kreda.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

/**
 * Made-up sample data in the same JSON shape the mobile API returns, so demo mode runs through the
 * real parsers. All people here are fictional.
 */
object DemoData {
    private val today get() = LocalDate.now()

    private val subjects = listOf(
        1 to "Matematyka", 2 to "Język polski", 3 to "Język angielski", 4 to "Fizyka",
        5 to "Chemia", 6 to "Biologia", 7 to "Historia", 8 to "Geografia",
        9 to "Informatyka", 10 to "Wychowanie fizyczne",
    )
    private val teachers = mapOf(
        1 to "Anna Kowalczyk", 2 to "Marek Wiśniewski", 3 to "Joanna Lis", 4 to "Piotr Zając",
        5 to "Ewa Dąbrowska", 6 to "Tomasz Król", 7 to "Katarzyna Mazur", 8 to "Adam Pawlak",
        9 to "Michał Nowicki", 10 to "Robert Wójcik",
    )
    private val slots = listOf(
        "08:00" to "08:45", "08:55" to "09:40", "09:50" to "10:35", "10:50" to "11:35",
        "11:45" to "12:30", "12:50" to "13:35", "13:45" to "14:30", "14:40" to "15:25",
    )
    private val week = mapOf(
        DayOfWeek.MONDAY to listOf(1, 2, 3, 7, 10, 6),
        DayOfWeek.TUESDAY to listOf(4, 1, 1, 2, 8, 3, 9),
        DayOfWeek.WEDNESDAY to listOf(5, 6, 2, 3, 1, 10),
        DayOfWeek.THURSDAY to listOf(2, 7, 4, 9, 9, 1, 8),
        DayOfWeek.FRIDAY to listOf(3, 1, 5, 2, 10),
    )

    private fun d(date: LocalDate, time: String = "00:00") = JSONObject()
        .put("Date", date.toString())
        .put("Time", "$time:00")
        .put("Timestamp", date.atTime(LocalTime.parse(time)).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli())

    private fun subj(id: Int) = JSONObject().put("Id", id).put("Name", subjects.first { it.first == id }.second)
    private fun teacher(id: Int) = JSONObject().put("DisplayName", teachers[id])

    private fun schoolYearStart(): LocalDate {
        val y = if (today.monthValue >= 9) today.year else today.year - 1
        return LocalDate.of(y, 9, 1)
    }

    fun account(): String {
        val start = schoolYearStart()
        val mid = LocalDate.of(start.year + 1, 1, 18)
        val first = today.isBefore(mid)
        return JSONObject()
            .put("Pupil", JSONObject().put("Id", 1).put("FirstName", "Ola").put("Surname", "Nowak"))
            .put("Unit", JSONObject().put("Id", 1).put("RestURL", "https://demo.invalid/demo").put("DisplayName", "Liceum Ogólnokształcące nr 1"))
            .put("ConstituentUnit", JSONObject().put("Id", 1).put("Name", "I Liceum Ogólnokształcące im. M. Kopernika"))
            .put("ClassDisplay", "2B")
            .put("MessageBox", JSONObject().put("GlobalKey", "demo-box"))
            .put(
                "Periods", JSONArray()
                    .put(JSONObject().put("Id", 101).put("Number", 1).put("Level", 2).put("Current", first).put("Start", d(start)).put("End", d(mid.minusDays(1))))
                    .put(JSONObject().put("Id", 102).put("Number", 2).put("Level", 2).put("Current", !first).put("Start", d(mid)).put("End", d(LocalDate.of(start.year + 1, 6, 26)))),
            ).toString()
    }

    fun timetable(from: LocalDate): String {
        val arr = JSONArray()
        for (offset in 0 until 7) {
            val date = from.plusDays(offset.toLong())
            val lessons = week[date.dayOfWeek] ?: continue
            lessons.forEachIndexed { i, s ->
                val (st, en) = slots[i]
                val o = JSONObject()
                    .put("Id", date.toEpochDay() * 10 + i)
                    .put("Date", d(date))
                    .put("TimeSlot", JSONObject().put("Position", i + 1).put("Start", st).put("End", en))
                    .put("Subject", subj(s))
                    .put("TeacherPrimary", teacher(s))
                    .put("Room", JSONObject().put("Code", listOf("12", "21", "104", "s.gim", "7", "33", "lab 2")[(s + i) % 7]))
                if (s == 3 || s == 9) o.put("Distribution", JSONObject().put("Name", "gr. ${1 + (i % 2)}"))
                // One substitution and one cancellation each week, so both states show up.
                if (date.dayOfWeek == DayOfWeek.TUESDAY && i == 4) {
                    o.put("Substitution", JSONObject().put("TeacherPrimary", teacher(7)).put("Subject", subj(7)).put("Reason", "Zastępstwo"))
                }
                if (date.dayOfWeek == DayOfWeek.THURSDAY && i == 6) {
                    o.put("Substitution", JSONObject().put("ClassAbsence", true).put("TeacherAbsenceEffectName", "Lekcja odwołana"))
                }
                arr.put(o)
            }
        }
        return arr.toString()
    }

    fun grades(): String {
        val rnd = Random(7)
        val pool = listOf("6", "5", "5+", "5", "4+", "4", "4", "4-", "3+", "3", "2", "+", "5-", "1")
        val cats = listOf("Sprawdzian" to 3.0, "Kartkówka" to 2.0, "Odpowiedź ustna" to 2.0, "Aktywność" to 1.0, "Praca domowa" to 1.0, "Projekt" to 2.0)
        val arr = JSONArray()
        var id = 1
        for ((sid, _) in subjects) {
            val n = 4 + rnd.nextInt(5)
            repeat(n) { k ->
                val (cat, w) = cats[rnd.nextInt(cats.size)]
                val content = pool[rnd.nextInt(pool.size)]
                val date = today.minusDays((k * 9 + rnd.nextInt(6)).toLong())
                arr.put(
                    JSONObject()
                        .put("Id", id++)
                        .put("Content", content)
                        .put("Comment", if (rnd.nextInt(4) == 0) "Bardzo dobra praca, staranne rozwiązania." else JSONObject.NULL)
                        .put("DateCreated", d(date, "12:00"))
                        .put("Creator", teacher(sid))
                        .put(
                            "Column", JSONObject()
                                .put("Name", "$cat ${k + 1}")
                                .put("Weight", if (content == "+") 0.0 else w)
                                .put("Subject", subj(sid))
                                .put("Category", JSONObject().put("Name", cat)),
                        ),
                )
            }
        }
        val summary = JSONArray()
            .put(JSONObject().put("Subject", subj(1)).put("Entry_1", "5"))
            .put(JSONObject().put("Subject", subj(3)).put("Entry_1", "4"))
        return JSONObject().put("grades", arr).put("averages", JSONArray()).put("summary", summary).toString()
    }

    fun exams(): String {
        val e = listOf(
            Triple(2, 1, "Sprawdzian") to "Funkcja kwadratowa — postać kanoniczna i iloczynowa",
            Triple(4, 3, "Kartkówka") to "Present Perfect vs Past Simple",
            Triple(6, 4, "Sprawdzian") to "Dynamika — zasady Newtona",
            Triple(9, 7, "Kartkówka") to "Rewolucja francuska",
            Triple(13, 5, "Sprawdzian") to "Węglowodory nienasycone",
            Triple(-5, 2, "Sprawdzian") to "Romantyzm — Dziady cz. III",
        )
        val arr = JSONArray()
        e.forEachIndexed { i, (t, content) ->
            arr.put(
                JSONObject().put("Id", i + 1).put("Deadline", d(today.plusDays(t.first.toLong())))
                    .put("Subject", subj(t.second)).put("Type", t.third).put("Content", content).put("Creator", teacher(t.second)),
            )
        }
        return arr.toString()
    }

    fun homework(): String {
        val h = listOf(
            Triple(1, 2, "Przeczytać „Lalkę” rozdz. 1–5 i przygotować notatkę o Wokulskim."),
            Triple(3, 1, "Zbiór zadań: str. 112, zad. 4.12–4.18."),
            Triple(5, 6, "Przygotować prezentację o fotosyntezie (5–7 slajdów)."),
            Triple(8, 9, "Napisać program w Pythonie liczący średnią ważoną ocen."),
        )
        val arr = JSONArray()
        h.forEachIndexed { i, (days, s, content) ->
            arr.put(
                JSONObject().put("Id", i + 1).put("Deadline", d(today.plusDays(days.toLong())))
                    .put("DateCreated", d(today.minusDays(2))).put("Subject", subj(s)).put("Content", content).put("Creator", teacher(s)),
            )
        }
        return arr.toString()
    }

    fun notes(): String = JSONArray()
        .put(
            JSONObject().put("Id", 1).put("Positive", true).put("DateValid", d(today.minusDays(6)))
                .put("Content", "Udział w szkolnym konkursie matematycznym — II miejsce.").put("Category", JSONObject().put("Name", "Pochwała"))
                .put("Creator", teacher(1)).put("Points", 10),
        )
        .put(
            JSONObject().put("Id", 2).put("Positive", false).put("DateValid", d(today.minusDays(20)))
                .put("Content", "Rozmowy podczas lekcji mimo upomnień.").put("Category", JSONObject().put("Name", "Zachowanie na lekcji"))
                .put("Creator", teacher(7)).put("Points", -5),
        )
        .toString()

    fun attendance(from: LocalDate, to: LocalDate): String {
        val arr = JSONArray()
        val rnd = Random(3)
        var date = from
        var id = 1
        // A recent sick day: every lesson missed and not yet excused.
        var sickDay = today.minusDays(6)
        while (week[sickDay.dayOfWeek] == null) sickDay = sickDay.minusDays(1)
        while (!date.isAfter(to) && !date.isAfter(today)) {
            val lessons = week[date.dayOfWeek]
            lessons?.forEachIndexed { i, s ->
                val r = rnd.nextInt(100)
                val type = when {
                    date == sickDay -> JSONObject().put("Name", "Nieobecność").put("Symbol", "nb").put("Absence", true)
                    r < 90 -> JSONObject().put("Name", "Obecność").put("Symbol", "•").put("Presence", true)
                    r < 94 -> JSONObject().put("Name", "Nieobecność usprawiedliwiona").put("Symbol", "u").put("Absence", true).put("Justified", true)
                    r < 97 -> JSONObject().put("Name", "Spóźnienie").put("Symbol", "s").put("Late", true).put("Presence", true)
                    r < 99 -> JSONObject().put("Name", "Nieobecność").put("Symbol", "nb").put("Absence", true)
                    else -> JSONObject().put("Name", "Zwolnienie").put("Symbol", "zw").put("Exemption", true)
                }
                val lesson = JSONObject().put("Id", id).put("LessonClassId", 5000 + id).put("Day", d(date)).put("Subject", subj(s))
                    .put("TimeSlot", JSONObject().put("Position", i + 1)).put("PresenceType", type)
                // One unexcused absence already waiting for the teacher, to show the pending state.
                if (r == 98 && id % 2 == 0) lesson.put("JustificationStatus", 0)
                id++
                arr.put(lesson)
            }
            date = date.plusDays(1)
        }
        return arr.toString()
    }

    fun contacts(): String = JSONArray().apply {
        listOf("Anna Kowalczyk", "Marek Wiśniewski", "Michał Nowicki", "Piotr Zając", "Sekretariat").forEachIndexed { i, n ->
            put(JSONObject().put("GlobalKey", "demo-contact-$i").put("Name", n).put("Group", "Pracownicy"))
        }
    }.toString()

    fun messages(): String {
        val m = listOf(
            listOf("Wycieczka do Krakowa — zgody", "Anna Kowalczyk", "<p>Dzień dobry,</p><p>przypominam o dostarczeniu podpisanych zgód na wycieczkę do Krakowa do <b>piątku</b>. Koszt wycieczki to 180 zł.</p><p>Pozdrawiam,<br>Anna Kowalczyk</p>", "0", "1"),
            listOf("Zmiana terminu sprawdzianu", "Piotr Zając", "<p>Sprawdzian z dynamiki odbędzie się tydzień później, niż planowaliśmy. Proszę powtórzyć zasady Newtona.</p>", "1", "0"),
            listOf("Zebranie z rodzicami", "Sekretariat", "<p>Zapraszamy na zebranie z rodzicami w czwartek o 17:30 w sali 21.</p>", "2", "0"),
            listOf("Konkurs informatyczny", "Michał Nowicki", "<p>Zapisy na szkolny etap konkursu informatycznego trwają do końca miesiąca. Chętnych proszę o kontakt.</p>", "4", "0"),
            listOf("Lektury na drugi okres", "Marek Wiśniewski", "<p>W załączniku lista lektur na drugi okres.</p>", "8", "0"),
        )
        val arr = JSONArray()
        m.forEachIndexed { i, (subject, sender, content, daysAgo, unread) ->
            val sent = today.minusDays(daysAgo.toLong())
            val o = JSONObject().put("Id", i + 1).put("GlobalKey", "demo-$i").put("Subject", subject).put("Content", content)
                .put("Sender", JSONObject().put("Name", sender))
                .put("Receiver", JSONArray().put(JSONObject().put("Name", "Ola Nowak")))
                .put("DateSent", d(sent, listOf("07:42", "15:10", "11:05", "19:30", "09:15")[i]))
                .put("DateRead", if (unread == "1" || i == 1) JSONObject.NULL else d(sent))
            if (i == 4) o.put("Attachments", JSONArray().put(JSONObject().put("Name", "lektury_okres_2.pdf")))
            arr.put(o)
        }
        return arr.toString()
    }
}
