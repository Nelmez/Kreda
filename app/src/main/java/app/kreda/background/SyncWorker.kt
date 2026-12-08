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
import app.kreda.widget.LessonWidget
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
            if (notify) {
                attempt { grades(repo, a, who) }
                attempt { messages(repo, a, who) }
            }
        }
        LessonWidget.refresh(applicationContext)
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

    private suspend fun grades(repo: Repository, a: Account, who: String) {
        val period = a.currentPeriod()
        val raw = repo.grades(a, period)
        val data = Parse.grades(raw)
        repo.store("${a.key}|grades:${period?.id}", raw)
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

        /** Runs while there is someone signed in and either notifications or a widget need it. */
        fun schedule(context: Context) {
            val repo = Repository(context)
            val work = WorkManager.getInstance(context)
            if (repo.accounts().isEmpty() || !(repo.settings.notifications || LessonWidget.exists(context))) {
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
