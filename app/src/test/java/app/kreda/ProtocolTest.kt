package app.kreda

import app.kreda.data.ApPayload
import app.kreda.data.DemoData
import app.kreda.data.HebeSigning
import app.kreda.data.Justification
import app.kreda.data.LessonStatus
import app.kreda.data.Parse
import app.kreda.data.PresenceKind
import app.kreda.data.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.time.LocalDate
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class ProtocolTest {

    @Test
    fun canonicalUrlMatchesReferenceImplementation() {
        // Expected value produced by Python's urllib quote(path, safe="").lower(), as used by the vulcan-api library.
        val query = HebeSigning.query(
            linkedMapOf(
                "unitId" to "1", "pupilId" to "2", "periodId" to "3",
                "lastId" to "-2147483648", "pageSize" to "500", "lastSyncDate" to "1970-01-01 01:00:00",
            ),
        )
        val url = "https://lekcjaplus.vulcan.net.pl/warszawa/000123/api/mobile/grade/byPupil?$query"
        assertEquals(
            "https://lekcjaplus.vulcan.net.pl/warszawa/000123/api/mobile/grade/byPupil?unitId=1&pupilId=2&periodId=3&lastId=-2147483648&pageSize=500&lastSyncDate=1970-01-01+01%3A00%3A00",
            url,
        )
        // Only the path is signed; the query string is left out (as in the iris/vultron clients).
        assertEquals("api%2fmobile%2fgrade%2fbypupil", HebeSigning.canonicalUrl(url))
        assertEquals(
            "api%2fmobile%2fregister%2fhebe",
            HebeSigning.canonicalUrl("https://lekcjaplus.vulcan.net.pl/warszawa/api/mobile/register/hebe?mode=2"),
        )
    }

    @Test
    fun endpointUrlHandlesRestUrlsThatAlreadyEndInApi() {
        // RestURL from register/hebe (shape confirmed in the vultron client's fixtures)
        assertEquals(
            "https://lekcjaplus.vulcan.net.pl/warszawa/000123/api/mobile/grade/byPupil",
            HebeSigning.endpointUrl("https://lekcjaplus.vulcan.net.pl/warszawa/000123/api", "grade/byPupil"),
        )
        assertEquals(
            "https://lekcjaplus.vulcan.net.pl/warszawa/000123/api/mobile/grade/byPupil",
            HebeSigning.endpointUrl("https://lekcjaplus.vulcan.net.pl/warszawa/000123/api/", "grade/byPupil"),
        )
        // Registration base: tenant only, no /api
        assertEquals(
            "https://lekcjaplus.vulcan.net.pl/warszawa/api/mobile/register/jwt",
            HebeSigning.endpointUrl("https://lekcjaplus.vulcan.net.pl/warszawa", "register/jwt"),
        )
    }

    @Test
    fun dateHeaderIsRfc1123Gmt() {
        assertEquals("Mon, 07 Dec 2026 09:05:00 GMT", HebeSigning.date(Instant.parse("2026-12-07T09:05:00Z")))
    }

    @Test
    fun signatureCoversCanonicalUrlDigestAndDateInOrder() {
        val body = """{"a":1}"""
        val digest = HebeSigning.digest(body)
        val parts = HebeSigning.parts("api%2fmobile%2fx", digest, "Mon, 07 Dec 2026 09:05:00 GMT")
        assertEquals("vCanonicalUrl Digest vDate", parts.headerNames)
        assertEquals("api%2fmobile%2fx${digest}Mon, 07 Dec 2026 09:05:00 GMT", parts.signedValue)
        assertEquals("vCanonicalUrl vDate", HebeSigning.parts("c", null, "d").headerNames)

        // Round-trip: a SHA256withRSA signature over the signed value verifies with the public key.
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val sig = Signature.getInstance("SHA256withRSA").run { initSign(kp.private); update(parts.signedValue.toByteArray()); sign() }
        val ok = Signature.getInstance("SHA256withRSA").run { initVerify(kp.public); update(parts.signedValue.toByteArray()); verify(sig) }
        assertTrue(ok)

        val header = HebeSigning.signatureHeader("abc123", parts.headerNames, Base64.getEncoder().encodeToString(sig))
        assertTrue(header.startsWith("keyId=\"abc123\",headers=\"vCanonicalUrl Digest vDate\",algorithm=\"sha256withrsa\",signature=Base64(SHA256withRSA("))
    }

    @Test
    fun fingerprintIsMd5OfPublicKeyPem() {
        // Reference: `openssl rsa -pubout` PEM of this key, hashed with `md5 -q pub.pem`.
        val der = Base64.getDecoder().decode("MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA3Nkx0dDK1Oljbn9Me9J1qhGx9rS8hrM/fMIIRXNdwuui0b3F7GHdA59/ek8lumBkON89GQ+ve2Yvkp43m5fNugzE1iqMBGPySPvODTIdCC0rt5ouOvzB5W/DUR3MczGzmihu8q20+c8AY/y+m0nbWxTDrH1XDCbFxS1UT+bXQ3mb+fExSne9iADEUnv7qlDkm7oUHbhmsWkMPKHfTgTBXIEjb3SoYAeYQsXqPsr90vCycXExHwnELgNwnOPfK7RcKcdCcG44ADnDJ05WzBXhZwpkozOyracCK+uRGTWDZhaZee4p9GVh9I1fUH74JYow1lFfK2GXNfcNiBx45bixCQIDAQAB")
        assertEquals("92025788540ed9175d91db3b982bf7f8", app.kreda.data.KeyFormat.fingerprint(der))
        assertTrue(app.kreda.data.KeyFormat.publicKeyPem(der).lines().drop(1).dropLast(2).all { it.length <= 64 })
    }

    @Test
    fun apPayloadIsReadFromHtmlAndTenantFromJwt() {
        val claims = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"tenant":"warszawa","uid":"x"}""".toByteArray())
        val jwt = "eyJhbGciOiJSUzI1NiJ9.$claims.c2ln"
        val html = """<html><body><input id="ap" type="hidden" value="{&quot;Tokens&quot;:[&quot;$jwt&quot;],&quot;Alias&quot;:&quot;ola&quot;}"></body></html>"""
        assertEquals(listOf(jwt), ApPayload.tokens(html))
        assertEquals(listOf(jwt), ApPayload.tokens("""{"Tokens":["$jwt"]}"""))
        assertEquals("warszawa", ApPayload.tenant(jwt))
        assertTrue(ApPayload.tokens("<html>Zaloguj się</html>").isEmpty())
    }

    @Test
    fun currentApiFieldNamesAreParsed() {
        // Record shapes of the current API ("…At" string dates, CategoryId, string message Id).
        val lessons = Parse.lessons("""[
          {"Id":1,"DateAt":"2026-12-08","TimeSlot":{"Position":1,"Start":"08:00","End":"08:45"},
           "Subject":{"Name":"Matematyka"},"Room":{"Code":"12"},"TeacherPrimary":{"DisplayName":"A. Nowak"}},
          {"Id":2,"DateAt":"2026-12-08","TimeSlot":{"Position":2,"Start":"08:55","End":"09:40"},
           "Subject":{"Name":"Fizyka"},"Substitution":{"ClassAbsence":false}},
          {"Id":3,"DateAt":"2026-12-08","TimeSlot":{"Position":3,"Start":"09:50","End":"10:35"},
           "Subject":{"Name":"Chemia"},"Substitution":{"ChangeDateAt":"2026-12-09","Subject":{"Name":"Chemia"},"TeacherPrimary":{"DisplayName":"B"}}}
        ]""")
        assertEquals(3, lessons.size)
        assertEquals(LessonStatus.Normal, lessons[0].status)
        assertEquals(LocalDate.of(2026, 12, 8), lessons[0].date)
        assertEquals(LessonStatus.Cancelled, lessons.first { it.subject == "Fizyka" }.status)
        val moved = lessons.first { it.subject == "Chemia" }
        assertEquals(LocalDate.of(2026, 12, 9), moved.date)
        assertEquals(LessonStatus.Changed, moved.status)

        val att = Parse.attendance("""[
          {"Id":1,"DayAt":"2026-12-01","TimeSlot":{"Position":1},"Subject":{"Name":"Matematyka"},"PresenceType":{"Name":"Obecność","CategoryId":1}},
          {"Id":2,"DayAt":"2026-12-01","TimeSlot":{"Position":2},"Subject":{"Name":"Fizyka"},"PresenceType":{"Name":"Nieobecność usprawiedliwiona","Symbol":"u","CategoryId":3}},
          {"Id":3,"DayAt":"2026-12-01","TimeSlot":{"Position":3},"Subject":{"Name":"WF"},"PresenceType":{"Name":"Spóźnienie","CategoryId":4}},
          {"Id":4,"DayAt":"2026-12-01","TimeSlot":{"Position":4},"Subject":{"Name":"X"},"PresenceType":{"Name":"Usunięty","CategoryId":2,"Removed":true}}
        ]""")
        assertEquals(listOf(PresenceKind.Present, PresenceKind.Excused, PresenceKind.Late), att.sortedBy { it.position }.map { it.kind })

        val exams = Parse.exams("""[{"Id":5,"DeadlineAt":"2026-12-15","DateAt":"2026-12-01","TypeId":2,"Subject":{"Name":"Biologia"},"Content":"Komórka"}]""")
        assertEquals(LocalDate.of(2026, 12, 15), exams.single().date)
        assertEquals("Kartkówka", exams.single().type)

        val hw = Parse.homework("""[{"Id":6,"DeadlineAt":"2026-12-10T00:00:00+01:00","DateAt":"2026-12-03","Subject":{"Name":"Polski"},"Content":"Wypracowanie"}]""")
        assertEquals(LocalDate.of(2026, 12, 10), hw.single().date)

        val msgs = Parse.messages("""[
          {"Id":"abc-1","Subject":"Zebranie","Content":"<p>Hej</p>","Sender":{"Name":"Sekretariat"},"SentAt":"2026-12-07T15:10:00+01:00","ReadAt":null},
          {"Id":"abc-2","Subject":"Stara","Content":"x","Sender":{"Name":"A"},"SentAt":"2026-12-01 09:00:00","ReadAt":"2026-12-01 10:00:00"}
        ]""")
        assertEquals("abc-1", msgs.first().globalKey)
        assertEquals(15, msgs.first().sentAt!!.hour)
        assertEquals(listOf(false, true), msgs.map { it.read })

        val grades = Parse.grades("""{"grades":[{"Id":9,"Content":"5","ModifiedAt":"2026-12-05T10:00:00+01:00",
            "Column":{"Weight":2,"Subject":{"Id":1,"Name":"Matematyka"},"Category":{"Name":"Sprawdzian"}}}],"averages":[],"summary":[]}""")
        assertEquals(LocalDate.of(2026, 12, 5), grades.all.single().date)

        val notes = Parse.notes("""[{"Id":3,"ValidAt":"2026-11-20","Positive":true,"Content":"Brawo"}]""")
        assertEquals(LocalDate.of(2026, 11, 20), notes.single().date)
    }

    @Test
    fun pointsDecideWhetherANoteIsPraise() {
        val notes = Parse.notes("""[{"Id":1,"Positive":false,"Points":100},{"Id":2,"Positive":true,"Points":-5},
            {"Id":3,"Positive":false,"Points":0},{"Id":4,"Positive":true},{"Id":5}]""").associate { it.id to it.positive }
        assertEquals(mapOf(1L to true, 2L to false, 3L to false, 4L to true, 5L to null), notes)
    }

    @Test
    fun gradeValuesAndWeightedAverage() {
        assertEquals(5.0, Parse.gradeValue("5")!!, 1e-9)
        assertEquals(4.5, Parse.gradeValue("4+")!!, 1e-9)
        assertEquals(2.75, Parse.gradeValue("3-")!!, 1e-9)
        assertNull(Parse.gradeValue("+"))
        assertNull(Parse.gradeValue("nb"))
    }

    @Test
    fun demoDataParsesThroughRealParsers() {
        val monday = mondayOf(LocalDate.now())
        val lessons = Parse.lessons(DemoData.timetable(monday))
        assertEquals(6 + 7 + 6 + 7 + 5, lessons.size)
        assertTrue(lessons.any { it.status == LessonStatus.Cancelled })
        assertTrue(lessons.any { it.status == LessonStatus.Changed })

        val grades = Parse.grades(DemoData.grades())
        assertEquals(10, grades.subjects.size)
        assertTrue(grades.subjects.all { it.average != null })
        assertEquals("5", grades.subjects.first { it.name == "Matematyka" }.proposed)

        val att = Parse.attendance(DemoData.attendance(monday.minusWeeks(4), LocalDate.now()))
        assertTrue(att.any { it.kind == PresenceKind.Present })

        val msgs = Parse.messages(DemoData.messages())
        assertEquals(5, msgs.size)
        assertEquals(2, msgs.count { !it.read })
        assertTrue(msgs.first().preview.startsWith("Dzień dobry"))

        assertEquals(6, Parse.exams(DemoData.exams()).size)
    }

    @Test
    fun attendanceJustificationFields() {
        fun rec(cat: Int, status: Int?, lessonClassId: Int? = 77) = org.json.JSONObject()
            .put("DayAt", "2026-12-01").put("TimeSlot", org.json.JSONObject().put("Position", 2))
            .put("Subject", org.json.JSONObject().put("Name", "Fizyka"))
            .put("PresenceType", org.json.JSONObject().put("CategoryId", cat).put("Name", "x"))
            .put("JustificationStatus", status ?: org.json.JSONObject.NULL)
            .apply { if (lessonClassId != null) put("LessonClassId", lessonClassId) }
        val raw = org.json.JSONArray()
            .put(rec(2, null)).put(rec(2, 0)).put(rec(2, 2)).put(rec(4, null)).put(rec(5, null))
            .put(rec(3, 1)).put(rec(1, null)).put(rec(2, null, lessonClassId = null))
        val a = Parse.attendance(raw.toString())
        assertEquals(77, a[0].lessonClassId)
        assertEquals(listOf(null, Justification.Requested, Justification.Rejected, null, null, Justification.Accepted, null, null), a.map { it.justification })
        // unexcused absence, rejected (re-send), unexcused late → yes; pending, excused late, excused, present, no id → no
        assertEquals(listOf(true, false, true, true, false, false, false, false), a.map { it.canJustify })
    }

    @Test
    fun updateVersionsAndReleaseParsing() {
        assertTrue(Updater.isNewer("1.0.10", "1.0.9"))
        assertTrue(Updater.isNewer("1.1", "1.0.7"))
        assertTrue(!Updater.isNewer("1.0.7", "1.0.7"))
        assertTrue(!Updater.isNewer("1.0.6", "1.0.7"))
        fun json(url: String) = """{"tag_name":"v1.2.0","body":"notes","assets":[{"name":"Kreda.apk","size":5,"browser_download_url":"$url"}]}"""
        val r = Updater.parse(json("https://github.com/Nelmez/Kreda/releases/download/v1.2.0/Kreda.apk"))!!
        assertEquals("1.2.0", r.version)
        assertEquals(5L, r.size)
        assertNull(Updater.parse(json("https://example.com/Kreda.apk")))
        assertNull(Updater.parse("""{"tag_name":"v2","assets":[]}"""))
    }

    @Test
    fun attendanceMarginAndPeriodDates() {
        fun a(subject: String, kind: PresenceKind) = app.kreda.data.Attendance(LocalDate.now(), 1, subject, "x", null, kind, null)
        val list = List(7) { a("A", PresenceKind.Present) } + List(3) { a("A", PresenceKind.Absent) } +
            List(1) { a("B", PresenceKind.Late) } + List(3) { a("B", PresenceKind.Excused) } + a("B", PresenceKind.Exempt)
        val (b, aa) = app.kreda.data.SubjectAttendance.of(list)
        assertEquals("B", b.subject); assertEquals(4, b.total); assertEquals(2, b.mustAttend); assertEquals(0, b.canMiss)
        // 7 of 10: four more misses leave 7 of 14 = 50%
        assertEquals(4, aa.canMiss)

        val acc = app.kreda.data.Account.parse(
            org.json.JSONObject("""{"Pupil":{"Id":5,"LoginId":9},"Login":{"Id":1},"Unit":{"RestURL":"https://x/api"},
                "Periods":[{"Id":1,"StartAt":"2026-09-01","EndAt":"2027-01-17"}]}"""), "t",
        )!!
        assertEquals(9, acc.loginId)
        assertEquals(LocalDate.of(2026, 9, 1), acc.periods[0].start)
    }

    @Test
    fun gradeCalculator() {
        val e = listOf(app.kreda.data.GradeCalc.Entry(3.0, 2.0), app.kreda.data.GradeCalc.Entry(4.0, 1.0))
        assertEquals(10.0 / 3, app.kreda.data.GradeCalc.average(e)!!, 1e-9)
        // (10 + 3v) / 6 >= 3.75  ->  v >= 4.1667  ->  4+
        assertEquals("4+", app.kreda.data.GradeCalc.needed(e, 3.75, 3.0))
        assertNull(app.kreda.data.GradeCalc.needed(e, 5.5, 1.0))
    }

    @Test
    fun outgoingMessageAndChanges() {
        val acc = app.kreda.data.Account.parse(
            org.json.JSONObject("""{"Pupil":{"Id":5},"Unit":{"RestURL":"https://x/api"},"Partition":"p1","MessageBox":{"GlobalKey":"box","Name":"Me"}}"""), "t",
        )!!
        val m = app.kreda.data.OutgoingMessage.build(acc, app.kreda.data.Contact("rcpt", "Teacher", "G"), " Temat ", "a < b\n\nc")
        assertEquals("Temat", m.getString("Subject"))
        assertEquals("<p>a &lt; b</p><br><p>c</p>", m.getString("Content"))
        assertEquals(m.getString("GlobalKey"), m.getString("ThreadKey"))
        assertEquals("box", m.getJSONObject("Sender").getString("GlobalKey"))
        assertEquals("rcpt", m.getJSONArray("Receiver").getJSONObject(0).getString("GlobalKey"))
        assertEquals("p1", m.getString("Partition"))

        assertTrue(app.kreda.background.Changes.fresh(null, listOf("a")) { it }.isEmpty())
        assertEquals(listOf("b"), app.kreda.background.Changes.fresh(setOf("a"), listOf("a", "b")) { it })
    }

    @Test
    fun widgetShowsCurrentThenNext() {
        val day = LocalDate.of(2026, 12, 8)
        fun l(n: Int, h: Int, name: String, status: LessonStatus = LessonStatus.Normal) = app.kreda.data.Lesson(
            day, n, java.time.LocalTime.of(h, 0), java.time.LocalTime.of(h, 45), name, "12", null, null, status, null,
        )
        val lessons = listOf(l(1, 8, "A"), l(2, 9, "B", LessonStatus.Cancelled), l(3, 10, "C"))
        fun at(h: Int, m: Int) = app.kreda.widget.WidgetModel.of(lessons, day.atTime(h, m))
        assertEquals("TERAZ" to "A", at(8, 10).let { it.label to it.title })
        assertEquals("potem: C (12)", at(8, 10).footer)
        assertEquals("NASTĘPNA" to "C", at(9, 10).let { it.label to it.title })
        assertEquals("Brak kolejnych lekcji", at(11, 0).title)
        assertEquals("JUTRO", app.kreda.widget.WidgetModel.of(lessons, day.minusDays(1).atTime(20, 0)).label)
    }

    @Test
    fun otherGroupsSubjectsAreHidden() {
        val att = Parse.attendance(
            """[{"DayAt":"2026-12-01","Subject":{"Name":"Informatyka"},"PresenceType":{"CategoryId":1,"Name":"obecność"}},
                {"DayAt":"2026-12-01","Subject":{"Name":"Turystyka"},"PresenceType":null},
                {"DayAt":"2026-12-02","Subject":{"Name":"Turystyka"}}]""",
        )
        assertEquals(listOf("Informatyka"), att.map { it.subject })

        val grades = Parse.grades(
            """{"grades":[],"averages":[],"summary":[
                {"Subject":{"Id":1,"Name":"Turystyka"},"Entry_1":null,"Entry_2":""},
                {"Subject":{"Id":2,"Name":"Religia"},"Entry_1":"5"}]}""",
        )
        assertEquals(listOf("Religia"), grades.subjects.map { it.name })
    }

    @Test
    fun skipAdvice() {
        val today = LocalDate.of(2026, 12, 8)
        fun list(present: Int, absent: Int) = List(present + absent) {
            app.kreda.data.Attendance(today, 1, "Fizyka", "x", null, if (it < present) PresenceKind.Present else PresenceKind.Absent, null)
        }
        fun of(p: Int, a: Int) = app.kreda.data.SkipAdvice.of(list(p, a), "Fizyka", emptyList(), today)!!
        assertEquals(app.kreda.data.SkipAdvice.Verdict.Safe, of(20, 1).verdict)
        assertEquals(app.kreda.data.SkipAdvice.Verdict.Careful, of(7, 3).verdict)
        // 5 of 10: one more miss is 5 of 11, under half
        assertEquals(app.kreda.data.SkipAdvice.Verdict.No, of(5, 5).verdict)
        assertNull(app.kreda.data.SkipAdvice.of(list(1, 0), "Chemia", emptyList(), today))
    }

    @Test
    fun listWidgets() {
        val day = LocalDate.of(2026, 12, 8)
        val lessons = (0 until 6).map {
            app.kreda.data.Lesson(day, it + 1, java.time.LocalTime.of(8 + it, 0), java.time.LocalTime.of(8 + it, 45), "L$it", "1", null, null, LessonStatus.Normal, null)
        }
        val now = app.kreda.widget.ListContent.day(lessons, day.atTime(11, 10), 3)
        assertEquals("DZISIAJ", now.title)
        assertEquals(listOf("11:00  L3", "12:00  L4", "13:00  L5"), now.rows.map { it.left })
        assertEquals(app.kreda.widget.ListContent.Style.Highlight, now.rows[0].style)
        assertEquals(day.atTime(11, 45), now.until)
        assertEquals("JUTRO", app.kreda.widget.ListContent.day(lessons, day.minusDays(1).atTime(18, 0), 3).title)

        val up = app.kreda.widget.ListContent.upcoming(
            listOf(app.kreda.data.Exam(1, day.plusDays(1), "Fizyka", "Kartkówka", null, null), app.kreda.data.Exam(2, day.minusDays(1), "Stare", "Sprawdzian", null, null)),
            emptyList(), day, 5,
        )
        assertEquals(listOf("Fizyka · kartkówka" to "jutro"), up.rows.map { it.left to it.right })
    }

    @Test
    fun skippingSeveralLessons() {
        val today = LocalDate.of(2026, 12, 8)
        fun att(subject: String, present: Int, absent: Int) = List(present + absent) {
            app.kreda.data.Attendance(today, 1, subject, "x", null, if (it < present) PresenceKind.Present else PresenceKind.Absent, null)
        }
        fun lesson(n: Int, subject: String) = app.kreda.data.Lesson(today, n, null, null, subject, null, null, null, LessonStatus.Normal, null)
        val plan = app.kreda.data.SkipPlan.of(
            att("Fizyka", 6, 4) + att("Chemia", 30, 0),
            listOf(lesson(1, "Chemia"), lesson(2, "Fizyka"), lesson(3, "Fizyka"), lesson(4, "Fizyka"), lesson(5, "Nowy")),
            emptyList(), today,
        )
        // Fizyka: 6 of 13 after three more misses
        assertEquals(listOf("Fizyka" to 3, "Chemia" to 1, "Nowy" to 1), plan.subjects.map { it.subject to it.count })
        assertEquals(app.kreda.data.SkipAdvice.Verdict.No, plan.verdict)
        assertNull(plan.subjects.last().advice)
        assertEquals(90.0, plan.overall!!.first, 1e-9)
        assertEquals(80.0, plan.overall!!.second, 1e-9)
    }
}
