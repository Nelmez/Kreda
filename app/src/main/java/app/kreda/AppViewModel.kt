package app.kreda

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kreda.background.Channel
import app.kreda.background.Notifier
import app.kreda.background.SyncWorker
import app.kreda.widget.Widgets
import app.kreda.data.Account
import app.kreda.data.Contact
import app.kreda.data.Attendance
import app.kreda.data.Justification
import app.kreda.data.Exam
import app.kreda.data.GradesData
import app.kreda.data.HebeException
import app.kreda.data.Homework
import app.kreda.data.Lesson
import app.kreda.data.Message
import app.kreda.data.Note
import app.kreda.data.Parse
import app.kreda.data.Period
import app.kreda.data.Release
import app.kreda.data.Repository
import app.kreda.data.Settings
import app.kreda.data.Updater
import kotlinx.coroutines.Job
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.UnknownHostException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

sealed interface JustifyState {
    data class Sending(val done: Int, val total: Int) : JustifyState
    data class Done(val count: Int) : JustifyState
    data class Failed(val done: Int, val total: Int, val message: String) : JustifyState
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    /** release == null: the check itself failed. */
    data class Failed(val release: Release?, val message: String) : UpdateState
}

sealed interface SendState {
    data object Sending : SendState
    data object Sent : SendState
    data class Failed(val message: String) : SendState
}

/** Shown when the server answers EDUVULCAN_PREMIUM: that part of the service is paid, and Kreda respects that. */
const val NEEDS_PREMIUM = "Serwer udostępnia to tylko z płatnym eduVULCAN Premium."

data class Section<T>(val data: T? = null, val loading: Boolean = false, val error: String? = null)

enum class Phase { Starting, Onboarding, Ready }

fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    val phase = MutableStateFlow(Phase.Starting)
    val accounts = MutableStateFlow<List<Account>>(emptyList())
    val account = MutableStateFlow<Account?>(null)
    val demo = MutableStateFlow(false)
    val settings = MutableStateFlow(Settings())
    val connecting = MutableStateFlow(Section<Unit>())

    val grades = MutableStateFlow(Section<GradesData>())
    val gradesPeriod = MutableStateFlow<Period?>(null)
    val weeks = MutableStateFlow<Map<LocalDate, Section<List<Lesson>>>>(emptyMap())
    val exams = MutableStateFlow(Section<List<Exam>>())
    val homework = MutableStateFlow(Section<List<Homework>>())
    val attendance = MutableStateFlow(Section<List<Attendance>>())
    val notes = MutableStateFlow(Section<List<Note>>())
    val messages = MutableStateFlow(Section<List<Message>>())

    // Declared above init: it starts the update check, which uses these.
    private val updater = Updater(app)
    val update = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private var updateJob: Job? = null

    init {
        settings.value = repo.settings
        restore()
        checkForUpdate(manual = false)
    }

    /** The check on launch stays silent unless there is something newer. */
    fun checkForUpdate(manual: Boolean = true) {
        if (updateJob?.isActive == true) return
        if (manual) update.value = UpdateState.Checking
        updateJob = viewModelScope.launch {
            try {
                val release = updater.check()
                update.value = when {
                    release != null -> UpdateState.Available(release)
                    manual -> UpdateState.UpToDate
                    else -> UpdateState.Idle
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (manual) update.value = UpdateState.Failed(null, friendly(e))
            }
        }
    }

    fun downloadUpdate() {
        val release = when (val s = update.value) {
            is UpdateState.Available -> s.release
            is UpdateState.Failed -> s.release
            else -> null
        } ?: return
        update.value = UpdateState.Downloading(release, 0f)
        updateJob = viewModelScope.launch {
            try {
                val file = updater.download(release) { p ->
                    update.update { if (it is UpdateState.Downloading) it.copy(progress = p) else it }
                }
                update.value = UpdateState.Ready(release, file)
                installUpdate()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                update.value = UpdateState.Failed(release, friendly(e))
            }
        }
    }

    fun installUpdate() {
        val ready = update.value as? UpdateState.Ready ?: return
        runCatching { updater.install(ready.file) }
            .onFailure { update.value = UpdateState.Failed(ready.release, "Nie udało się otworzyć instalatora") }
    }

    fun dismissUpdate() {
        updateJob?.cancel()
        update.value = UpdateState.Idle
    }

    private fun restore() {
        val list = repo.accounts()
        demo.value = repo.demo
        accounts.value = list
        if (list.isEmpty()) {
            phase.value = Phase.Onboarding
            return
        }
        account.value = list.firstOrNull { it.key == repo.selectedKey } ?: list.first()
        phase.value = Phase.Ready
        refreshAll()
        backgroundChanged()
    }

    // ------------------------------------------------------------------ session

    fun connect(apPayload: String) {
        if (connecting.value.loading) return
        connecting.value = Section(loading = true)
        viewModelScope.launch {
            try {
                repo.connect(apPayload)
                connecting.value = Section()
                clearData()
                restore()
            } catch (e: Exception) {
                connecting.value = Section(error = friendly(e))
            }
        }
    }

    fun startDemo() {
        repo.startDemo()
        clearData()
        restore()
    }

    fun signOut() {
        repo.signOut()
        clearData()
        accounts.value = emptyList()
        account.value = null
        demo.value = false
        settings.value = Settings()
        phase.value = Phase.Onboarding
        backgroundChanged()
    }

    fun selectAccount(a: Account) {
        repo.selectedKey = a.key
        account.value = a
        clearData()
        refreshAll()
    }

    fun updateSettings(s: Settings) {
        val toggled = s.notifications != repo.settings.notifications
        repo.settings = s
        settings.value = s
        if (toggled) {
            // Switching on starts from a clean baseline instead of announcing everything missed meanwhile.
            repo.forgetSeen()
            SyncWorker.schedule(getApplication())
        }
    }

    fun testNotification() = Notifier.show(getApplication(), Channel.Grades, "test", "Powiadomienia działają", "Tak będzie wyglądać nowa ocena.")

    private fun backgroundChanged() {
        SyncWorker.schedule(getApplication())
        Widgets.refresh(getApplication())
    }

    private fun clearData() {
        grades.value = Section(); weeks.value = emptyMap(); exams.value = Section()
        homework.value = Section(); attendance.value = Section(); notes.value = Section(); messages.value = Section(); contacts.value = Section()
        gradesPeriod.value = null
    }

    // ------------------------------------------------------------------ loading

    fun refreshAll() {
        val today = LocalDate.now()
        loadWeek(mondayOf(today))
        if (today.dayOfWeek >= DayOfWeek.SATURDAY) loadWeek(mondayOf(today).plusWeeks(1))
        loadGrades()
        loadExams()
        loadHomework()
        loadMessages()
    }

    /** Shows the cached copy straight away, then replaces it with fresh data (or keeps it and shows the error). */
    private fun <T> load(
        flow: MutableStateFlow<Section<T>>,
        cacheKey: String,
        parse: (String) -> T,
        fetch: suspend (Account) -> String,
    ) {
        val acc = account.value ?: return
        if (flow.value.loading) return
        val key = "${acc.key}|$cacheKey"
        if (flow.value.data == null) {
            repo.cached(key)?.let { raw -> runCatching { parse(raw) }.onSuccess { flow.value = Section(it) } }
        }
        flow.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val raw = fetch(acc)
                val parsed = parse(raw)
                if (account.value?.key != acc.key) return@launch
                repo.store(key, raw)
                flow.value = Section(parsed)
                Widgets.refresh(getApplication())
            } catch (e: Exception) {
                flow.update { it.copy(loading = false, error = friendly(e)) }
            }
        }
    }

    fun loadGrades(period: Period? = gradesPeriod.value) {
        val acc = account.value ?: return
        val p = period ?: acc.currentPeriod()
        if (p?.id != gradesPeriod.value?.id) grades.value = Section()
        gradesPeriod.value = p
        load(grades, "grades:${p?.id}", Parse::grades) { repo.grades(it, p) }
    }

    fun loadWeek(monday: LocalDate) {
        val acc = account.value ?: return
        val current = weeks.value[monday]
        if (current?.loading == true) return
        val key = "${acc.key}|week:$monday"
        var start = current ?: Section()
        if (start.data == null) repo.cached(key)?.let { raw -> runCatching { Parse.lessons(raw) }.onSuccess { start = Section(it) } }
        weeks.update { it + (monday to start.copy(loading = true, error = null)) }
        viewModelScope.launch {
            val next = try {
                val raw = repo.timetable(acc, monday, monday.plusDays(6))
                val parsed = Parse.lessons(raw)
                repo.store(key, raw)
                Widgets.refresh(getApplication())
                Section(parsed)
            } catch (e: Exception) {
                start.copy(loading = false, error = friendly(e))
            }
            if (account.value?.key == acc.key) weeks.update { it + (monday to next) }
        }
    }

    fun loadExams() = load(exams, "exams", Parse::exams) { repo.exams(it) }
    fun loadHomework() = load(homework, "homework", Parse::homework) { repo.homework(it) }
    fun loadNotes() = load(notes, "notes", Parse::notes) { repo.notes(it) }
    fun loadMessages() = load(messages, "messages", Parse::messages) { repo.messages(it) }

    fun loadAttendance() {
        val acc = account.value ?: return
        val today = LocalDate.now()
        val from = acc.yearPeriods().firstOrNull()?.start ?: today.minusMonths(3)
        load(attendance, "attendance:$from", Parse::attendance) { repo.attendance(it, from, today) }
    }

    val contacts = MutableStateFlow(Section<List<Contact>>())
    val sendState = MutableStateFlow<SendState?>(null)

    fun loadContacts() = load(contacts, "contacts", Contact::parse) { repo.addressBook(it) }

    fun sendMessage(to: Contact, subject: String, text: String, threadKey: String?) {
        val acc = account.value ?: return
        if (sendState.value == SendState.Sending) return
        sendState.value = SendState.Sending
        viewModelScope.launch {
            sendState.value = try {
                repo.sendMessage(acc, to, subject, text, threadKey)
                SendState.Sent
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                SendState.Failed(friendly(e))
            }
        }
    }

    fun clearSendState() { sendState.value = null }

    fun markRead(m: Message) {
        if (m.read) return
        messages.update { s -> s.copy(data = s.data?.map { if (it.globalKey == m.globalKey) it.copy(read = true) else it }) }
        val acc = account.value ?: return
        viewModelScope.launch { runCatching { repo.markRead(acc, m) } }
    }

    /** null = idle. */
    val justifyState = MutableStateFlow<JustifyState?>(null)

    fun justify(items: List<Attendance>, reason: String) {
        val acc = account.value ?: return
        val todo = items.filter { it.canJustify }
        if (todo.isEmpty() || reason.isBlank()) return
        justifyState.value = JustifyState.Sending(0, todo.size)
        viewModelScope.launch {
            val sent = mutableSetOf<String>()
            var error: String? = null
            for (a in todo) {
                try {
                    repo.justify(acc, a.lessonClassId!!, reason.trim())
                    sent += a.key
                    justifyState.value = JustifyState.Sending(sent.size, todo.size)
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    error = friendly(e); break
                }
            }
            if (sent.isNotEmpty()) attendance.update { s ->
                s.copy(data = s.data?.map { if (it.key in sent) it.copy(justification = Justification.Requested) else it })
            }
            justifyState.value = if (error == null) JustifyState.Done(sent.size) else JustifyState.Failed(sent.size, todo.size, error)
        }
    }

    fun clearJustifyState() { justifyState.value = null }

    private fun friendly(e: Exception): String = when (e) {
        is UnknownHostException -> "Brak połączenia z internetem"
        is HebeException -> if ("EDUVULCAN_PREMIUM" in e.message.orEmpty()) NEEDS_PREMIUM else "${e.message} (kod ${e.code})"
        is IllegalArgumentException, is IllegalStateException -> e.message ?: "Coś poszło nie tak"
        is IOException -> e.message ?: "Błąd połączenia"
        else -> e.message ?: "Coś poszło nie tak"
    }
}
