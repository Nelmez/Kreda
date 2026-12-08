package app.kreda.widget

import android.content.Context
import app.kreda.data.Account
import app.kreda.data.DemoData
import app.kreda.data.Repository
import app.kreda.mondayOf
import java.time.LocalDate

/** Widgets never touch the network: they read what the app or the background refresh saved last. */
class WidgetData(context: Context) {
    private val repo = Repository(context)
    val account: Account? = repo.accounts().let { all -> all.firstOrNull { it.key == repo.selectedKey } ?: all.firstOrNull() }
    private val today = LocalDate.now()

    private fun <T> read(key: String, demo: () -> String, parse: (String) -> T): T? {
        val a = account ?: return null
        val raw = (if (repo.demo) demo() else repo.cached("${a.key}|$key")) ?: return null
        return runCatching { parse(raw) }.getOrNull()
    }

    fun lessons() = listOf(mondayOf(today), mondayOf(today).plusWeeks(1))
        .mapNotNull { m -> read("week:$m", { DemoData.timetable(m) }, app.kreda.data.Parse::lessons) }
        .takeIf { it.isNotEmpty() }?.flatten()

    fun grades() = read("grades:${account?.currentPeriod()?.id}", DemoData::grades, app.kreda.data.Parse::grades)

    fun exams() = read("exams", DemoData::exams, app.kreda.data.Parse::exams)

    fun homework() = read("homework", DemoData::homework, app.kreda.data.Parse::homework)

    fun attendance() = account?.let { a ->
        val from = a.yearPeriods().firstOrNull()?.start ?: today.minusMonths(3)
        read("attendance:$from", { DemoData.attendance(from, today) }, app.kreda.data.Parse::attendance)
    }
}
