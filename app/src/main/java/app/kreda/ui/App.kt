@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui

import app.kreda.NEEDS_PREMIUM
import app.kreda.ui.screens.ComposeScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.Edit
import android.widget.Toast
import android.webkit.CookieManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.kreda.AppViewModel
import app.kreda.Phase
import app.kreda.mondayOf
import app.kreda.ui.screens.AttendanceScreen
import app.kreda.ui.screens.ExamsScreen
import app.kreda.ui.screens.GradesScreen
import app.kreda.ui.screens.HomeData
import app.kreda.ui.screens.HomeScreen
import app.kreda.ui.screens.HomeworkScreen
import app.kreda.ui.screens.MessageScreen
import app.kreda.ui.screens.MessagesScreen
import app.kreda.ui.screens.MoreScreen
import app.kreda.ui.screens.NotesScreen
import app.kreda.ui.screens.Onboarding
import app.kreda.ui.screens.SettingsScreen
import app.kreda.ui.screens.SubjectScreen
import app.kreda.ui.screens.TimetableScreen
import java.time.DayOfWeek
import java.time.LocalDate

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Start", Icons.Rounded.Home),
    Plan("Plan", Icons.Rounded.CalendarMonth),
    Grades("Oceny", Icons.Rounded.School),
    Attendance("Frekwencja", Icons.Rounded.EventAvailable),
    More("Więcej", Icons.Rounded.GridView),
}

sealed interface Dest {
    data object Attendance : Dest
    data object Exams : Dest
    data object Homework : Dest
    data object Notes : Dest
    data object Settings : Dest
    data object Messages : Dest
    data class Subject(val id: Int) : Dest
    data class Compose(val replyTo: String?) : Dest
    data class MessageDetail(val key: String) : Dest
}

@Composable
fun KredaApp(vm: AppViewModel) {
    val phase by vm.phase.collectAsState()
    val settings by vm.settings.collectAsState()
    KredaTheme(settings) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            when (phase) {
                Phase.Starting -> Unit
                Phase.Onboarding -> {
                    val connecting by vm.connecting.collectAsState()
                    Onboarding(connecting, onPayload = vm::connect, onDemo = vm::startDemo)
                }
                Phase.Ready -> MainShell(vm)
            }
            val update by vm.update.collectAsState()
            UpdateDialog(update, vm::downloadUpdate, vm::installUpdate, vm::dismissUpdate)
        }
    }
}

@Composable
private fun MainShell(vm: AppViewModel) {
    val account by vm.account.collectAsState()
    val acc = account ?: return
    val accounts by vm.accounts.collectAsState()
    val demo by vm.demo.collectAsState()
    val settings by vm.settings.collectAsState()
    val grades by vm.grades.collectAsState()
    val gradesPeriod by vm.gradesPeriod.collectAsState()
    val weeks by vm.weeks.collectAsState()
    val exams by vm.exams.collectAsState()
    val homework by vm.homework.collectAsState()
    val messages by vm.messages.collectAsState()
    val attendance by vm.attendance.collectAsState()
    val justifyState by vm.justifyState.collectAsState()
    val notes by vm.notes.collectAsState()
    val contacts by vm.contacts.collectAsState()
    val sendState by vm.sendState.collectAsState()
    val context = LocalContext.current
    val updateState by vm.update.collectAsState()

    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var planWeek by rememberSaveable { mutableStateOf(mondayOf(LocalDate.now()).toString()) }
    val stack = remember { mutableStateListOf<Dest>() }
    val open: (Dest) -> Unit = { stack.add(it) }
    val back: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }

    BackHandler(stack.isNotEmpty()) { back() }
    BackHandler(stack.isEmpty() && tab != Tab.Home) { tab = Tab.Home }

    val top = stack.lastOrNull()
    LaunchedEffect(top) {
        when (top) {
            Dest.Attendance -> if (attendance.data == null) vm.loadAttendance()
            Dest.Notes -> if (notes.data == null) vm.loadNotes()
            else -> Unit
        }
    }
    LaunchedEffect(tab) {
        if ((tab == Tab.Attendance || tab == Tab.Plan) && attendance.data == null && !attendance.loading) vm.loadAttendance()
    }
    LaunchedEffect(tab, planWeek) {
        if (tab == Tab.Plan) {
            val w = LocalDate.parse(planWeek)
            if (weeks[w] == null) vm.loadWeek(w)
        }
    }

    AnimatedContent(
        targetState = top,
        transitionSpec = {
            if (targetState != null && (initialState == null || stack.size > 1)) {
                (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(260))) togetherWith fadeOut(tween(160))
            } else {
                fadeIn(tween(200)) togetherWith (slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(200)))
            }
        },
        label = "nav",
    ) { dest ->
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (dest != null) {
                Box(Modifier.statusBarsPadding().navigationBarsPadding()) {
                    when (dest) {
                        Dest.Attendance -> AttendanceScreen(attendance, vm::loadAttendance, back, justifyState, vm::justify, vm::clearJustifyState, acc.yearPeriods())
                        Dest.Exams -> ExamsScreen(exams, vm::loadExams, back)
                        Dest.Homework -> HomeworkScreen(homework, vm::loadHomework, back)
                        Dest.Notes -> NotesScreen(notes, vm::loadNotes, back)
                        Dest.Messages -> Column {
                            KredaTopBar("Wiadomości", onBack = back, actions = {
                                if (acc.messageBoxKey != null && messages.error != NEEDS_PREMIUM) IconButton(onClick = { open(Dest.Compose(null)) }) { Icon(Icons.Rounded.Edit, "Nowa wiadomość") }
                            })
                            MessagesScreen(messages, vm::loadMessages) { open(Dest.MessageDetail(it.globalKey)) }
                        }
                        Dest.Settings -> SettingsScreen(
                            accounts = accounts, current = acc, settings = settings, demo = demo,
                            onSelect = { vm.selectAccount(it); stack.clear(); tab = Tab.Home },
                            onSettings = vm::updateSettings,
                            onRefresh = { vm.refreshAll(); back() },
                            onSignOut = {
                                if (!demo) CookieManager.getInstance().removeAllCookies(null)
                                stack.clear(); tab = Tab.Home; vm.signOut()
                            },
                            onBack = back,
                            updateState = updateState, onCheckUpdate = { vm.checkForUpdate() },
                            onTestNotification = vm::testNotification,
                        )
                        is Dest.Subject -> SubjectScreen(grades.data?.subjects?.firstOrNull { it.subjectId == dest.id }, back)
                        is Dest.MessageDetail -> MessageScreen(
                            messages.data?.firstOrNull { it.globalKey == dest.key }, back, vm::markRead,
                            onReply = if (acc.messageBoxKey != null) ({ open(Dest.Compose(it.globalKey)) }) else null,
                        )
                        is Dest.Compose -> ComposeScreen(
                            replyTo = messages.data?.firstOrNull { it.globalKey == dest.replyTo },
                            contacts = contacts, onLoadContacts = vm::loadContacts, state = sendState,
                            onSend = vm::sendMessage,
                            onSent = {
                                vm.clearSendState()
                                Toast.makeText(context, "Wysłano wiadomość", Toast.LENGTH_SHORT).show()
                                back()
                            },
                            onBack = { vm.clearSendState(); back() },
                        )
                    }
                }
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        // Very large system text would not fit five tabs, so cap its effect on this bar only.
                        val density = LocalDensity.current
                        val barDensity = Density(density.density, density.fontScale.coerceAtMost(1.3f))
                        CompositionLocalProvider(LocalDensity provides barDensity) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            val unread = messages.data?.count { !it.read } ?: 0
                            Tab.entries.forEach { t ->
                                NavigationBarItem(
                                    selected = tab == t,
                                    onClick = { tab = t },
                                    icon = {
                                        if (t == Tab.More && unread > 0) {
                                            BadgedBox(badge = { Badge { Text(unread.toString()) } }) { Icon(t.icon, t.label) }
                                        } else Icon(t.icon, t.label)
                                    },
                                    label = { FitText(t.label) },
                                    colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                                )
                            }
                        }
                        }
                    },
                ) { pad ->
                    Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
                        AnimatedContent(tab, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "tabs") { t ->
                            Column(Modifier.fillMaxSize()) {
                                when (t) {
                                    Tab.Home -> {
                                        val today = LocalDate.now()
                                        val thisWeek = weeks[mondayOf(today)]
                                        val nextWeek = if (today.dayOfWeek >= DayOfWeek.FRIDAY) weeks[mondayOf(today).plusWeeks(1)] else null
                                        LaunchedEffect(today.dayOfWeek) {
                                            if (today.dayOfWeek >= DayOfWeek.FRIDAY && nextWeek == null) vm.loadWeek(mondayOf(today).plusWeeks(1))
                                        }
                                        Box(Modifier.statusBarsPadding()) { HomeScreen(
                                            data = HomeData(
                                                account = acc,
                                                lessons = thisWeek?.data?.let { it + nextWeek?.data.orEmpty() },
                                                lessonsLoading = thisWeek?.loading == true,
                                                grades = grades,
                                                exams = exams.data.orEmpty(), homework = homework.data.orEmpty(),
                                                messages = messages.data.orEmpty(),
                                                error = listOfNotNull(thisWeek?.error, grades.error).firstOrNull()
                                                    ?.let { if (thisWeek?.data != null || grades.data != null) "Pokazuję zapisane dane. $it" else it },
                                            ),
                                            refreshing = (thisWeek?.loading == true && thisWeek.data != null) || (grades.loading && grades.data != null),
                                            onRefresh = vm::refreshAll,
                                            onTab = { tab = it },
                                            onOpen = open,
                                        ) }
                                    }
                                    Tab.Plan -> {
                                        val w = LocalDate.parse(planWeek)
                                        Column(Modifier.statusBarsPadding()) {
                                            KredaTopBar("Plan lekcji")
                                            TimetableScreen(
                                                w, weeks[w], onWeek = { planWeek = it.toString() }, onRefresh = { vm.loadWeek(w) },
                                                attendance = attendance, periods = acc.yearPeriods(), exams = exams.data.orEmpty(),
                                            )
                                        }
                                    }
                                    Tab.Grades -> Column(Modifier.statusBarsPadding()) {
                                        KredaTopBar("Oceny")
                                        GradesScreen(acc.yearPeriods(), gradesPeriod, grades, vm::loadGrades, { vm.loadGrades() }) { open(Dest.Subject(it)) }
                                    }
                                    Tab.Attendance -> Box(Modifier.statusBarsPadding()) {
                                        AttendanceScreen(attendance, vm::loadAttendance, onBack = null, justifyState, vm::justify, vm::clearJustifyState, acc.yearPeriods())
                                    }
                                    Tab.More -> Column(Modifier.statusBarsPadding()) {
                                        KredaTopBar("Więcej")
                                        val today = LocalDate.now()
                                        MoreScreen(
                                            acc,
                                            upcomingExams = exams.data.orEmpty().count { !it.date.isBefore(today) },
                                            upcomingHomework = homework.data.orEmpty().count { !it.date.isBefore(today) },
                                            unreadMessages = messages.data?.count { !it.read } ?: 0,
                                            demo = demo,
                                            onOpen = open,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
