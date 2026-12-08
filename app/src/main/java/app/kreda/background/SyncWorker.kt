package app.kreda.background

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.kreda.data.Account
import app.kreda.data.Parse
import app.kreda.data.Repository
import app.kreda.mondayOf
import app.kreda.ui.dm
import app.kreda.widget.AttendanceWidget
import app.kreda.widget.GradesWidget
import app.kreda.widget.UpcomingWidget
import app.kreda.widget.Widgets
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Periodic background look at the diary: notifies about what's new and keeps the widget's timetable fresh. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = Repository(applicationContext)
        val accounts = repo.accounts()
        val notify = repo.settings.notifications
        for (a in accounts) {
            val who = if (accounts.size > 1) "${a.firstName}: " else ""
            attempt { plan(repo, a, who, notify) }
            if (notify || Widgets.has(applicationContext, GradesWidget::class.java)) attempt { grades(repo, a, who, notify) }
            if (notify) attempt { messages(repo, a, who) }
            if (Widgets.has(applicationContext, UpcomingWidget::class.java)) attempt { upcoming(repo, a) }
            if (Widgets.has(applicationContext, AttendanceWidget::class.java)) attempt { attendance(repo, a) }
        }
        Widgets.refresh(applicationContext)
        // A failed look is simply retried at the next period.
        return Result.success()
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun plan(repo: Repository, a: Account, who: String, notify: Boolean) {
        val today = LocalDate.now()
        val all = listOf(mondayOf(today), mondayOf(today).plusWeeks(1)).flatMap { monday ->
            val raw = repo.timetable(a, monday, monday.plusDays(6))
            repo.store("${a.key}|week:$monday", raw)
            Parse.lessons(raw)
        }
        if (!notify) return
        val changes = Changes.planChanges(all, today)
        val seen = repo.seen("plan", a)
        Changes.fresh(seen, changes) { repo.hash(Changes.key(it)) }.take(MAX).forEach { l ->
            val what = when {
                l.status == app.kreda.data.LessonStatus.Cancelled -> "odwołana"
                else -> l.note ?: "zmiana"
            }
            Notifier.show(
                applicationContext, Channel.Plan, Changes.key(l),
                "${who}Zmiana w planie, ${l.date.dm()}", "${l.position}. ${l.subject}: $what" + (l.room?.let { " · sala $it" } ?: ""),
            )
        }
        repo.markSeen("plan", a, changes.map(Changes::key))
    }

    private suspend fun upcoming(repo: Repository, a: Account) {
        repo.store("${a.key}|exams", repo.exams(a))
        repo.store("${a.key}|homework", repo.homework(a))
    }

    /** The whole year is many pages, so only every few hours. */
    private suspend fun attendance(repo: Repository, a: Account) {
        val today = LocalDate.now()
        val from = a.yearPeriods().firstOrNull()?.start ?: today.minusMonths(3)
        val key = "${a.key}|attendance:$from"
        if (repo.cachedWithin(key, 3 * 60 * 60 * 1000L)) return
        repo.store(key, repo.attendance(a, from, today))
    }

    private suspend fun grades(repo: Repository, a: Account, who: String, notify: Boolean) {
        val period = a.currentPeriod()
        val raw = repo.grades(a, period)
        val data = Parse.grades(raw)
        repo.store("${a.key}|grades:${period?.id}", raw)
        if (!notify) return
        // The content is part of the key, so a corrected grade is announced again.
        val key = { g: app.kreda.data.Grade -> "${g.id}:${g.content}" }
        Changes.fresh(repo.seen("grades", a), data.all) { repo.hash(key(it)) }.take(MAX).forEach { g ->
            Notifier.show(
                applicationContext, Channel.Grades, "grade:${g.id}",
                "${who}Nowa ocena: ${g.subject}",
                listOfNotNull(g.content, g.category ?: g.column).joinToString(" · "),
            )
        }
        repo.markSeen("grades", a, data.all.map(key))
    }

    private suspend fun messages(repo: Repository, a: Account, who: String) {
        val raw = repo.messages(a)
        val list = Parse.messages(raw)
        repo.store("${a.key}|messages", raw)
        Changes.fresh(repo.seen("messages", a), list) { repo.hash(it.globalKey) }.filter { !it.read }.take(MAX).forEach { m ->
            Notifier.show(applicationContext, Channel.Messages, "msg:${m.globalKey}", "$who${m.sender}", m.subject)
        }
        repo.markSeen("messages", a, list.map { it.globalKey })
    }

    companion object {
        private const val NAME = "sync"
        private const val MAX = 5

        /** A look right away, so a freshly placed widget has something to show. */
        fun runOnce(context: Context) {
            if (Repository(context).accounts().isEmpty()) return
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("$NAME-now", ExistingWorkPolicy.REPLACE, request)
        }

        /** Runs while there is someone signed in and either notifications or a widget need it. */
        fun schedule(context: Context) {
            val repo = Repository(context)
            val work = WorkManager.getInstance(context)
            if (repo.accounts().isEmpty() || !(repo.settings.notifications || Widgets.any(context))) {
                work.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
