package app.kreda.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import app.kreda.background.SyncWorker
import app.kreda.data.Lesson
import app.kreda.data.LessonStatus
import app.kreda.data.Parse
import app.kreda.data.Repository
import app.kreda.mondayOf
import java.time.LocalDate
import java.time.LocalTime

/**
 * Read-only plan for other apps on this phone (Storm imports it into its weekly timetable).
 *
 * content://app.kreda.timetable/lessons returns the lessons Kreda already has cached for the selected pupil, from
 * [WEEKS_BACK] weeks ago to next week. Nothing is fetched here: the cache is what the Plan screen and the background
 * check saved. Reading needs app.kreda.permission.READ_TIMETABLE, a runtime permission the user grants per app.
 */
class TimetableProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sortOrder: String?): Cursor? {
        if (matcher.match(uri) != LESSONS) return null
        val ctx = context ?: return null
        val repo = Repository(ctx)
        val cursor = MatrixCursor(COLUMNS)
        if (repo.demo) return cursor
        val account = repo.accounts().let { all -> all.firstOrNull { it.key == repo.selectedKey } ?: all.firstOrNull() } ?: return cursor

        val thisWeek = mondayOf(LocalDate.now())
        val weeks = (-WEEKS_BACK..1L).map { thisWeek.plusWeeks(it) }
        val lessons = weeks.flatMap { monday ->
            val raw = repo.cached("${account.key}|week:$monday") ?: return@flatMap emptyList()
            runCatching { Parse.lessons(raw) }.getOrDefault(emptyList())
        }
        val fetched = weeks.maxOf { repo.cacheTime("${account.key}|week:$it") }
        rows(lessons).forEach { cursor.addRow(it + fetched) }

        // Old or missing: refresh in the background, so the next read has this week.
        if (System.currentTimeMillis() - repo.cacheTime("${account.key}|week:$thisWeek") > STALE_MS) {
            runCatching { SyncWorker.runOnce(ctx) }
        }
        return cursor
    }

    override fun getType(uri: Uri): String? =
        if (matcher.match(uri) == LESSONS) "vnd.android.cursor.dir/vnd.app.kreda.lesson" else null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("read-only")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException("read-only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("read-only")

    companion object {
        const val AUTHORITY = "app.kreda.timetable"
        private const val LESSONS = 1
        private const val WEEKS_BACK = 6L
        private const val STALE_MS = 6 * 60 * 60 * 1000L

        /** Last column, "fetched", is when Kreda last downloaded any of these weeks (epoch millis). */
        val COLUMNS = arrayOf("date", "position", "start", "end", "subject", "room", "teacher", "status", "note", "fetched")

        private val matcher = UriMatcher(UriMatcher.NO_MATCH).apply { addURI(AUTHORITY, "lessons", LESSONS) }

        private fun time(t: LocalTime?) = t?.let { "%02d:%02d".format(it.hour, it.minute) } ?: ""

        /** One row per lesson, all columns but "fetched". Lessons without times can't go into a weekly plan. */
        fun rows(lessons: List<Lesson>): List<Array<Any?>> = lessons
            .filter { it.start != null && it.end != null }
            .distinctBy { listOf(it.date, it.position, it.start, it.subject) }
            .map { l ->
                arrayOf(
                    l.date.toString(), l.position, time(l.start), time(l.end), l.subject, l.room ?: "", l.teacher ?: "",
                    when (l.status) {
                        LessonStatus.Normal -> "normal"
                        LessonStatus.Changed -> "changed"
                        LessonStatus.Cancelled -> "cancelled"
                    },
                    l.note ?: "",
                )
            }
    }
}
