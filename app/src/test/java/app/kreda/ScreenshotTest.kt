package app.kreda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.kreda.data.Account
import app.kreda.data.DemoData
import app.kreda.data.Parse
import app.kreda.data.Settings
import app.kreda.data.ThemeMode
import app.kreda.ui.KredaTheme
import app.kreda.ui.KredaTopBar
import app.kreda.ui.screens.AttendanceScreen
import app.kreda.ui.screens.ExamsScreen
import app.kreda.ui.screens.GradesScreen
import app.kreda.ui.screens.HomeData
import app.kreda.ui.screens.HomeScreen
import app.kreda.ui.screens.MessageScreen
import app.kreda.ui.screens.MessagesScreen
import app.kreda.ui.screens.MoreScreen
import app.kreda.ui.screens.Onboarding
import app.kreda.ui.screens.SettingsScreen
import app.kreda.ui.screens.SubjectScreen
import app.kreda.ui.screens.TimetableScreen
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotTest {
    private val out = "build/screenshots"
    private val today = LocalDate.now()
    private val monday = mondayOf(today)
    private val now = monday.atTime(LocalTime.of(10, 5))
    private val account = Account.parse(JSONObject(DemoData.account()), "demo")!!
    private val lessons = Parse.lessons(DemoData.timetable(monday))
    private val grades = Parse.grades(DemoData.grades())
    private val messages = Parse.messages(DemoData.messages())

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) =
        captureRoboImage("$out/$name.png") {
            KredaTheme(Settings(theme = if (dark) ThemeMode.Dark else ThemeMode.Light)) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }

    private fun homeData() = HomeData(
        account = account,
        lessons = lessons,
        lessonsLoading = false,
        grades = Section(grades),
        exams = Parse.exams(DemoData.exams()),
        homework = Parse.homework(DemoData.homework()),
        messages = messages,
        error = null,
    )

    @Test fun welcome() = shot("01_welcome") { Onboarding(Section(), {}, {}) }

    @Test fun home() = shot("02_home") { HomeScreen(homeData(), false, {}, {}, {}, now = now) }

    @Test fun homeDark() = shot("03_home_dark", dark = true) { HomeScreen(homeData(), false, {}, {}, {}, now = now) }

    @Test fun timetable() = shot("04_plan") {
        Column { KredaTopBar("Plan lekcji"); TimetableScreen(monday.plusDays(0), Section(lessons), {}, {}, now = now.plusDays(1)) }
    }

    @Test fun grades() = shot("05_grades") {
        Column { KredaTopBar("Oceny"); GradesScreen(account.yearPeriods(), account.currentPeriod(), Section(grades), {}, {}, {}) }
    }

    @Test fun subject() = shot("06_subject") { SubjectScreen(grades.subjects.first { it.name == "Matematyka" }, {}) }

    @Test fun messages() = shot("07_messages") {
        Column { KredaTopBar("Wiadomości"); MessagesScreen(Section(messages), {}, {}) }
    }

    @Test fun messagesPremium() = shot("13_messages_premium", dark = true) {
        Column { KredaTopBar("Wiadomości"); MessagesScreen(Section(error = NEEDS_PREMIUM), {}, {}) }
    }

    @Test fun message() = shot("08_message") { MessageScreen(messages.first(), {}, {}) }

    @Test fun attendance() = shot("09_attendance") {
        AttendanceScreen(Section(Parse.attendance(DemoData.attendance(monday.minusWeeks(10), today))), {}, {})
    }

    @Test fun exams() = shot("10_exams") { ExamsScreen(Section(Parse.exams(DemoData.exams())), {}, {}) }

    @Test fun more() = shot("11_more", dark = true) {
        Column { KredaTopBar("Więcej"); MoreScreen(account, 5, 4, 2, true) {} }
    }

    @Test fun settings() = shot("12_settings") {
        SettingsScreen(listOf(account), account, Settings(), true, {}, {}, {}, {}, {})
    }
}
