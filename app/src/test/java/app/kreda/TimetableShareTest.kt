package app.kreda

import app.kreda.data.DemoData
import app.kreda.data.Parse
import app.kreda.share.TimetableProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class TimetableShareTest {
    @Test
    fun demoWeekBecomesRowsWithTimesAndStatus() {
        val monday = mondayOf(LocalDate.now())
        val lessons = Parse.lessons(DemoData.timetable(monday))
        val rows = TimetableProvider.rows(lessons)
        assertTrue(rows.isNotEmpty())
        rows.forEach { r ->
            assertEquals(TimetableProvider.COLUMNS.size - 1, r.size)
            assertTrue((r[2] as String).matches(Regex("\\d\\d:\\d\\d")))
            assertTrue(r[7] in setOf("normal", "changed", "cancelled"))
        }
    }
}
