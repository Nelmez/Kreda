package app.kreda

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import app.kreda.background.SyncWorker
import app.kreda.data.Repository
import app.kreda.data.Settings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SyncWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val shadow = shadowOf(app.getSystemService(NotificationManager::class.java))

    private fun run() = runBlocking { TestListenableWorkerBuilder<SyncWorker>(app).build().doWork() }

    @Test
    fun firstRunIsSilentThenOnlyNewThingsNotify() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val repo = Repository(app)
        repo.startDemo()
        repo.settings = Settings(notifications = true)

        assertEquals(ListenableWorker.Result.success(), run())
        assertEquals(0, shadow.allNotifications.size)
        run()
        assertEquals(0, shadow.allNotifications.size)

        // Forget that grades and messages were seen: they now count as new.
        val a = repo.accounts().first()
        val prefs = app.getSharedPreferences("kreda", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("seen:grades:${a.key}", emptySet()).putStringSet("seen:messages:${a.key}", emptySet()).commit()
        run()
        // Five grades (the cap) and the two unread demo messages.
        assertEquals(7, shadow.allNotifications.size)
    }
}
