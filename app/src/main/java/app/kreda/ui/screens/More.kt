@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.ui.platform.LocalContext
import app.kreda.background.Notifier
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kreda.BuildConfig
import app.kreda.Section
import app.kreda.UpdateState
import app.kreda.data.Account
import app.kreda.data.Attendance
import app.kreda.data.Exam
import app.kreda.data.Homework
import app.kreda.data.Note
import app.kreda.data.PresenceKind
import app.kreda.data.Settings
import app.kreda.data.ThemeMode
import app.kreda.ui.Dest
import app.kreda.ui.EmptyState
import app.kreda.ui.FitText
import app.kreda.ui.IconBadge
import app.kreda.ui.Initials
import app.kreda.ui.ItemGap
import app.kreda.ui.KredaCard
import app.kreda.ui.KredaTopBar
import app.kreda.ui.LocalSemantic
import app.kreda.ui.Pill
import app.kreda.ui.Poppins
import app.kreda.ui.SectionBox
import app.kreda.ui.SectionTitle
import app.kreda.ui.StaleBanner
import app.kreda.ui.daysUntil
import app.kreda.ui.dm
import app.kreda.ui.fullDay
import app.kreda.ui.nameColor
import app.kreda.ui.plural
import java.time.LocalDate

// ------------------------------------------------------------------------------------ menu

@Composable
fun MoreScreen(account: Account, upcomingExams: Int, upcomingHomework: Int, unreadMessages: Int, demo: Boolean, onOpen: (Dest) -> Unit) {
    val s = LocalSemantic.current
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = ItemGap) {
        item {
            KredaCard(onClick = { onOpen(Dest.Settings) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Initials(account.initials, size = 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(account.fullName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOfNotNull(account.className?.let { "klasa $it" }, account.schoolName).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (demo) Pill("tryb demo", MaterialTheme.colorScheme.tertiary, Modifier.padding(top = 4.dp))
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
                }
            }
        }
        item {
            KredaCard(padding = PaddingValues(vertical = 6.dp)) {
                MenuRow(
                    Icons.Rounded.Mail, MaterialTheme.colorScheme.primary, "Wiadomości",
                    if (unreadMessages > 0) plural(unreadMessages, "nieprzeczytana", "nieprzeczytane", "nieprzeczytanych") else "Skrzynka odbiorcza",
                ) { onOpen(Dest.Messages) }
                MenuRow(Icons.Rounded.Quiz, s.changed, "Sprawdziany", if (upcomingExams > 0) plural(upcomingExams, "nadchodzący", "nadchodzące", "nadchodzących") else "Kartkówki i sprawdziany") { onOpen(Dest.Exams) }
                MenuRow(Icons.AutoMirrored.Rounded.Assignment, s.good, "Zadania domowe", if (upcomingHomework > 0) plural(upcomingHomework, "do zrobienia", "do zrobienia", "do zrobienia") else "Lista zadań") { onOpen(Dest.Homework) }
                MenuRow(Icons.Rounded.Flag, s.weak, "Uwagi i pochwały", "Wpisy od nauczycieli") { onOpen(Dest.Notes) }
            }
        }
        item {
            KredaCard(padding = PaddingValues(vertical = 6.dp)) {
                MenuRow(Icons.Rounded.Settings, MaterialTheme.colorScheme.onSurfaceVariant, "Ustawienia", "Wygląd, uczniowie, wylogowanie") { onOpen(Dest.Settings) }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, tint: Color, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}

// ------------------------------------------------------------------------------------ exams / homework

@Composable
private fun UpcomingPastTabs(selected: Int, onSelect: (Int) -> Unit, upcoming: Int, past: Int) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        SegmentedButton(selected = selected == 0, onClick = { onSelect(0) }, shape = SegmentedButtonDefaults.itemShape(0, 2), icon = {}) { FitText("Nadchodzące ($upcoming)") }
        SegmentedButton(selected = selected == 1, onClick = { onSelect(1) }, shape = SegmentedButtonDefaults.itemShape(1, 2), icon = {}) { FitText("Minione ($past)") }
    }
}

@Composable
fun ExamsScreen(section: Section<List<Exam>>, onRefresh: () -> Unit, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize()) {
        KredaTopBar("Sprawdziany", onBack = onBack)
        val all = section.data.orEmpty()
        val upcoming = all.filter { !it.date.isBefore(today) }
        val past = all.filter { it.date.isBefore(today) }.reversed()
        UpcomingPastTabs(tab, { tab = it }, upcoming.size, past.size)
        SectionBox(section, onRefresh) { _ ->
            val list = if (tab == 0) upcoming else past
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = ItemGap) {
                item { StaleBanner(section, onRefresh) }
                if (list.isEmpty()) item { EmptyState(Icons.Rounded.Quiz, if (tab == 0) "Nic nie jest zapowiedziane" else "Brak minionych sprawdzianów") }
                items(list, key = { it.id }) { e ->
                    val s = LocalSemantic.current
                    val isTest = e.type.contains("sprawdzian", true) || e.type.contains("test", true)
                    DatedCard(e.date, today, if (isTest) s.changed else s.good) {
                        Pill(e.type, if (isTest) s.changed else s.good)
                        Spacer(Modifier.height(6.dp))
                        Text(e.subject, style = MaterialTheme.typography.titleSmall)
                        if (!e.content.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(e.content, style = MaterialTheme.typography.bodyMedium)
                        }
                        e.teacher?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
fun HomeworkScreen(section: Section<List<Homework>>, onRefresh: () -> Unit, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalDate.now()
    Column(Modifier.fillMaxSize()) {
        KredaTopBar("Zadania domowe", onBack = onBack)
        val all = section.data.orEmpty()
        val upcoming = all.filter { !it.date.isBefore(today) }
        val past = all.filter { it.date.isBefore(today) }.reversed()
        UpcomingPastTabs(tab, { tab = it }, upcoming.size, past.size)
        SectionBox(section, onRefresh) { _ ->
            val list = if (tab == 0) upcoming else past
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = ItemGap) {
                item { StaleBanner(section, onRefresh) }
                if (list.isEmpty()) item { EmptyState(Icons.AutoMirrored.Rounded.Assignment, if (tab == 0) "Brak zadań" else "Brak minionych zadań") }
                items(list, key = { it.id }) { h ->
                    DatedCard(h.date, today, nameColor(h.subject)) {
                        Text(h.subject, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(h.content, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            listOfNotNull(h.teacher, h.createdAt?.let { "zadane ${it.dm()}" }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DatedCard(date: LocalDate, today: LocalDate, accent: Color, content: @Composable () -> Unit) {
    KredaCard {
        Row {
            Column(Modifier.width(52.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.dayOfMonth.toString(), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = accent, lineHeight = 26.sp)
                Text(
                    date.month.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, app.kreda.ui.PL).trimEnd('.'),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(daysUntil(date, today), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { content() }
        }
    }
}

// ------------------------------------------------------------------------------------ notes

@Composable
fun NotesScreen(section: Section<List<Note>>, onRefresh: () -> Unit, onBack: () -> Unit) {
    val s = LocalSemantic.current
    Column(Modifier.fillMaxSize()) {
        KredaTopBar("Uwagi i pochwały", onBack = onBack)
        SectionBox(section, onRefresh) { list ->
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp), verticalArrangement = ItemGap) {
                item { StaleBanner(section, onRefresh) }
                if (list.isEmpty()) item { EmptyState(Icons.Rounded.Flag, "Brak wpisów", "Nie ma tu żadnych uwag ani pochwał.") }
                items(list, key = { it.id }) { n ->
                    val c = when (n.positive) { true -> s.excellent; false -> s.bad; null -> s.neutral }
                    KredaCard {
                        Row(verticalAlignment = Alignment.Top) {
                            IconBadge(if (n.positive == false) Icons.Rounded.ThumbDown else Icons.Rounded.ThumbUp, c)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(n.category ?: if (n.positive == false) "Uwaga" else "Pochwała", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    n.points?.let { Pill(if (it > 0) "+$it" else "$it", c) }
                                }
                                Text(n.content, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                                Text(
                                    listOfNotNull(n.date?.dm(), n.teacher).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------ settings

@Composable
fun SettingsScreen(
    accounts: List<Account>,
    current: Account,
    settings: Settings,
    demo: Boolean,
    onSelect: (Account) -> Unit,
    onSettings: (Settings) -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    updateState: UpdateState = UpdateState.Idle,
    onCheckUpdate: () -> Unit = {},
    onTestNotification: () -> Unit = {},
) {
    val context = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) onSettings(settings.copy(notifications = true))
    }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        KredaTopBar("Ustawienia", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = ItemGap) {
            item { SectionTitle(if (accounts.size > 1) "Uczniowie" else "Uczeń") }
            item {
                KredaCard(padding = PaddingValues(vertical = 6.dp)) {
                    accounts.forEachIndexed { i, a ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            Modifier.fillMaxWidth().clickable { onSelect(a) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Initials(a.initials, size = 42.dp, color = nameColor(a.fullName))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    listOfNotNull(a.className, a.schoolName).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (a.key == current.key) Icon(Icons.Rounded.Check, "Wybrany", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item { SectionTitle("Wygląd") }
            item {
                KredaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Palette, MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Text("Motyw", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    val modes = listOf(ThemeMode.System to "Systemowy", ThemeMode.Light to "Jasny", ThemeMode.Dark to "Ciemny")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, (m, label) ->
                            SegmentedButton(
                                selected = settings.theme == m, onClick = { onSettings(settings.copy(theme = m)) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                                icon = {},
                            ) { FitText(label) }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Kolory z tapety", style = MaterialTheme.typography.titleSmall)
                                Text("Material You", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = settings.dynamicColor, onCheckedChange = { onSettings(settings.copy(dynamicColor = it)) })
                        }
                    }
                }
            }

            item { SectionTitle("Powiadomienia") }
            item {
                KredaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Notifications, MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Powiadomienia", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (denied) "Zezwól na powiadomienia Kredy w ustawieniach telefonu" else "Oceny, wiadomości i zmiany w planie, co ok. 30 min",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = settings.notifications,
                            onCheckedChange = { on ->
                                when {
                                    !on -> onSettings(settings.copy(notifications = false))
                                    Notifier.allowed(context) -> onSettings(settings.copy(notifications = true))
                                    Build.VERSION.SDK_INT >= 33 -> askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    else -> denied = true
                                }
                            },
                        )
                    }
                    if (settings.notifications) {
                        TextButton(onClick = onTestNotification, modifier = Modifier.fillMaxWidth()) { Text("Wyślij testowe powiadomienie") }
                    }
                }
            }

            item { SectionTitle("Dane") }
            item {
                KredaCard(padding = PaddingValues(vertical = 6.dp)) {
                    MenuRow(Icons.Rounded.Refresh, MaterialTheme.colorScheme.primary, "Odśwież wszystko", "Pobierz najnowsze dane z dziennika", onRefresh)
                    MenuRow(
                        Icons.AutoMirrored.Rounded.Logout, LocalSemantic.current.bad,
                        if (demo) "Zakończ demo" else "Wyloguj",
                        if (demo) "Wróć do ekranu logowania" else "Usuwa klucz urządzenia i zapisane dane z tego telefonu",
                    ) { confirm = true }
                }
            }
            item { SectionTitle("Aplikacja") }
            item {
                KredaCard(padding = PaddingValues(vertical = 6.dp)) {
                    MenuRow(
                        Icons.Rounded.SystemUpdate, MaterialTheme.colorScheme.primary, "Sprawdź aktualizacje",
                        when (updateState) {
                            UpdateState.Checking -> "Sprawdzanie…"
                            UpdateState.UpToDate -> "Masz najnowszą wersję (${BuildConfig.VERSION_NAME})"
                            is UpdateState.Failed -> updateState.message
                            else -> "Zainstalowana wersja ${BuildConfig.VERSION_NAME}"
                        },
                        onCheckUpdate,
                    )
                }
            }
            item {
                Text(
                    "Kreda ${BuildConfig.VERSION_NAME} · niezależna aplikacja, niepowiązana z VULCAN sp. z o.o. Dane pobierane są bezpośrednio z serwerów dziennika Twojej szkoły i przechowywane w zaszyfrowanej postaci tylko na tym urządzeniu.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (demo) "Zakończyć demo?" else "Wylogować?") },
            text = {
                Text(
                    if (demo) "Wrócisz do ekranu powitalnego."
                    else "Z telefonu zostanie usunięty klucz urządzenia, zapisane dane i ustawienia. Żeby wrócić, zaloguj się ponownie przez eduVULCAN.",
                )
            },
            confirmButton = { TextButton(onClick = { confirm = false; onSignOut() }) { Text(if (demo) "Zakończ" else "Wyloguj", color = LocalSemantic.current.bad) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Anuluj") } },
        )
    }
}
