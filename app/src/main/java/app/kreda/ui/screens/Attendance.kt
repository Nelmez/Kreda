@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.kreda.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kreda.JustifyState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.mutableIntStateOf
import app.kreda.data.Period
import app.kreda.data.SubjectAttendance
import app.kreda.ui.FitText
import java.time.LocalDate
import kotlin.math.floor
import app.kreda.Section
import app.kreda.data.Attendance
import app.kreda.data.Justification
import app.kreda.data.PresenceKind
import app.kreda.ui.EmptyState
import app.kreda.ui.IconBadge
import app.kreda.ui.ItemGap
import app.kreda.ui.KredaCard
import app.kreda.ui.KredaTopBar
import app.kreda.ui.LocalSemantic
import app.kreda.ui.Pill
import app.kreda.ui.Poppins
import app.kreda.ui.SectionBox
import app.kreda.ui.SectionTitle
import app.kreda.ui.StaleBanner
import app.kreda.ui.dm
import app.kreda.ui.fullDay
import app.kreda.ui.plural

private val ReasonSuggestions = listOf("Choroba", "Lekarz", "Sprawy rodzinne", "Zawody")

@Composable
fun AttendanceScreen(
    section: Section<List<Attendance>>,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)?,
    justifyState: JustifyState? = null,
    onJustify: (List<Attendance>, String) -> Unit = { _, _ -> },
    onJustifyHandled: () -> Unit = {},
    periods: List<Period> = emptyList(),
    startOnSubjects: Boolean = false,
) {
    var selecting by rememberSaveable { mutableStateOf(false) }
    var view by rememberSaveable { mutableIntStateOf(if (startOnSubjects) 1 else 0) }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }
    var dialog by rememberSaveable { mutableStateOf(false) }
    var doneCount by rememberSaveable { mutableStateOf<Int?>(null) }

    // A finished send closes the dialog and selection; a failure keeps the dialog open with the error.
    LaunchedEffect(justifyState) {
        if (justifyState is JustifyState.Done) {
            doneCount = justifyState.count
            dialog = false; selecting = false; selected = emptySet()
            onJustifyHandled()
        }
    }

    BackHandler(enabled = selecting) { selecting = false; selected = emptySet() }

    val list = section.data.orEmpty()
    val chosen = list.filter { it.key in selected && it.canJustify }

    Column(Modifier.fillMaxSize()) {
        if (selecting) {
            KredaTopBar(
                if (chosen.isEmpty()) "Wybierz lekcje" else "Wybrano ${plural(chosen.size, "lekcję", "lekcje", "lekcji")}",
                actions = { IconButton(onClick = { selecting = false; selected = emptySet() }) { Icon(Icons.Rounded.Close, "Anuluj") } },
            )
        } else {
            KredaTopBar("Frekwencja", onBack = onBack)
            Segments(listOf("Wpisy", "Przedmioty"), view, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { view = it }
        }
        Box(Modifier.weight(1f)) {
            SectionBox(section, onRefresh) { data ->
                if (view == 1 && !selecting) SubjectList(section, data, onRefresh, periods)
                else AttendanceList(
                    section = section, list = data, onRefresh = onRefresh,
                    selecting = selecting, selected = selected, doneCount = doneCount,
                    onDismissDone = { doneCount = null },
                    onStartSelecting = { preselect ->
                        doneCount = null
                        selecting = true
                        selected = preselect
                    },
                    onToggle = { keys, on -> selected = if (on) selected + keys else selected - keys },
                )
            }
            SelectionBar(
                visible = selecting,
                count = chosen.size,
                onNext = { dialog = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (dialog && chosen.isNotEmpty()) {
        JustifyDialog(
            lessons = chosen,
            state = justifyState,
            onSend = { reason -> onJustify(chosen, reason) },
            onDismiss = {
                if (justifyState !is JustifyState.Sending) {
                    dialog = false
                    onJustifyHandled()
                }
            },
        )
    }
}

@Composable
private fun Segments(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(selected = selected == i, onClick = { onSelect(i) }, shape = SegmentedButtonDefaults.itemShape(i, labels.size), icon = {}) {
                FitText(label)
            }
        }
    }
}

@Composable
private fun SubjectList(section: Section<List<Attendance>>, list: List<Attendance>, onRefresh: () -> Unit, periods: List<Period>) {
    val s = LocalSemantic.current
    val today = LocalDate.now()
    // Classification is per semester, so offer the current one next to the whole year.
    val semester = periods.firstOrNull { p -> p.start != null && p.end != null && !today.isBefore(p.start) && !today.isAfter(p.end) }
    var wholeYear by rememberSaveable { mutableStateOf(false) }
    val shown = if (semester == null || wholeYear) list else list.filter { !it.date.isBefore(semester.start) && !it.date.isAfter(semester.end) }
    val subjects = SubjectAttendance.of(shown)

    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = ItemGap) {
        item { StaleBanner(section, onRefresh) }
        if (semester != null && periods.size > 1) item {
            Segments(listOf("Ten semestr", "Cały rok"), if (wholeYear) 1 else 0) { wholeYear = it == 1 }
        }
        if (subjects.isEmpty()) item { EmptyState(Icons.Rounded.EventAvailable, "Brak lekcji", "Nie ma jeszcze wpisów w tym okresie.") }
        items(subjects, key = { it.subject }) { a ->
            val color = if (a.percent < 50) s.bad else if (a.percent < 75) s.fair else s.excellent
            KredaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.subject, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Text(String.format(app.kreda.ui.PL, "%.0f%%", floor(a.percent)), style = MaterialTheme.typography.titleMedium, color = color)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (a.percent / 100).toFloat() }, color = color,
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), drawStopIndicator = {},
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "${a.present} z ${a.total} · " + when {
                        a.percent < 50 -> "poniżej 50%, brakuje ${plural(a.mustAttend, "obecności", "obecności", "obecności")} z rzędu"
                        a.canMiss == 0 -> "nie możesz już nic opuścić"
                        else -> "możesz opuścić jeszcze ${a.canMiss}"
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (subjects.isNotEmpty()) item {
            Text(
                "Próg 50% liczony od lekcji, które już się odbyły. Spóźnienia liczą się jako obecność.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SelectionBar(visible: Boolean, count: Int, onNext: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = visible, modifier = modifier, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
        Surface(tonalElevation = 3.dp, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (count == 0) "Zaznacz nieobecności do usprawiedliwienia" else "Prośba trafi do wychowawcy",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Button(onClick = onNext, enabled = count > 0) { Text(if (count == 0) "Dalej" else "Dalej ($count)") }
            }
        }
    }
}

@Composable
private fun AttendanceList(
    section: Section<List<Attendance>>,
    list: List<Attendance>,
    onRefresh: () -> Unit,
    selecting: Boolean,
    selected: Set<String>,
    doneCount: Int?,
    onDismissDone: () -> Unit,
    onStartSelecting: (Set<String>) -> Unit,
    onToggle: (Set<String>, Boolean) -> Unit,
) {
    val s = LocalSemantic.current
    val counts = PresenceKind.entries.associateWith { k -> list.count { it.kind == k } }
    val counted = list.count { it.kind != PresenceKind.Exempt && it.kind != PresenceKind.Other }
    val present = (counts[PresenceKind.Present] ?: 0) + (counts[PresenceKind.Late] ?: 0)
    val pct = if (counted > 0) present * 100.0 / counted else null
    val misses = list.filter { it.kind != PresenceKind.Present }
    val justifiable = list.filter { it.canJustify }
    val pending = list.count { it.justification == Justification.Requested }

    val listState = rememberLazyListState()
    LaunchedEffect(selecting) { listState.scrollToItem(0) }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (selecting) 96.dp else 24.dp),
        verticalArrangement = ItemGap,
    ) {
        item { StaleBanner(section, onRefresh) }
        if (doneCount != null) item(key = "done") {
            KredaCard(Modifier.fillMaxWidth(), color = s.good.copy(alpha = 0.12f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.MarkEmailRead, s.good)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Wysłano prośbę", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${plural(doneCount, "lekcja czeka", "lekcje czekają", "lekcji czeka")} na decyzję wychowawcy.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismissDone) { Icon(Icons.Rounded.Close, "Zamknij") }
                }
            }
        }
        if (!selecting) item(key = "summary") {
            KredaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(pct?.div(100)?.toFloat() ?: 0f, if ((pct ?: 0.0) >= 90) s.excellent else if ((pct ?: 0.0) >= 75) s.fair else s.bad) {
                        Text(
                            pct?.let { String.format(app.kreda.ui.PL, "%.1f%%", it) } ?: "–",
                            fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Legend(s.excellent, "Obecności", counts[PresenceKind.Present] ?: 0)
                        Legend(s.fair, "Spóźnienia", counts[PresenceKind.Late] ?: 0)
                        Legend(s.good, "Usprawiedliwione", counts[PresenceKind.Excused] ?: 0)
                        Legend(s.bad, "Nieusprawiedliwione", counts[PresenceKind.Absent] ?: 0)
                        Legend(s.neutral, "Zwolnienia i inne", (counts[PresenceKind.Exempt] ?: 0) + (counts[PresenceKind.Other] ?: 0))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Od początku roku szkolnego · ${plural(list.size, "lekcja", "lekcje", "lekcji")}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!selecting && (justifiable.isNotEmpty() || pending > 0)) item(key = "justify") {
            KredaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.TaskAlt, if (justifiable.isNotEmpty()) s.bad else s.changed)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (justifiable.isNotEmpty()) "Do usprawiedliwienia: ${justifiable.size}" else "Wszystko wysłane",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            if (pending > 0) "${plural(pending, "prośba czeka", "prośby czekają", "próśb czeka")} na wychowawcę"
                            else "Nieobecności i spóźnienia bez usprawiedliwienia",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (justifiable.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = { onStartSelecting(emptySet()) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Usprawiedliw")
                    }
                }
            }
        }
        val shown = if (selecting) misses.filter { m -> misses.any { it.date == m.date && it.canJustify } } else misses
        if (shown.isEmpty()) {
            item { EmptyState(Icons.Rounded.EventAvailable, "Pełna obecność", "Żadnych nieobecności ani spóźnień.") }
        } else {
            shown.groupBy { it.date }.forEach { (date, entries) ->
                val dayKeys = entries.filter { it.canJustify }.map { it.key }.toSet()
                val allOn = dayKeys.isNotEmpty() && selected.containsAll(dayKeys)
                item(key = date.toString()) {
                    SectionTitle(
                        date.fullDay(),
                        action = if (selecting && dayKeys.size > 1) (if (allOn) "Odznacz dzień" else "Cały dzień") else null,
                        onAction = { onToggle(dayKeys, !allOn) },
                    )
                }
                item(key = "$date-list") {
                    KredaCard(padding = PaddingValues(vertical = 4.dp)) {
                        entries.forEach { a ->
                            AttendanceRow(
                                a = a,
                                selecting = selecting,
                                checked = a.key in selected,
                                onClick = when {
                                    !a.canJustify -> null
                                    selecting -> ({ onToggle(setOf(a.key), a.key !in selected) })
                                    else -> ({ onStartSelecting(setOf(a.key)) })
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceRow(a: Attendance, selecting: Boolean, checked: Boolean, onClick: (() -> Unit)?) {
    val s = LocalSemantic.current
    val c = kindColor(a.kind)
    val dim = selecting && !a.canJustify
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (dim) 0.45f else 1f)
            .padding(start = if (selecting) 4.dp else 16.dp, end = 16.dp, top = if (selecting) 2.dp else 10.dp, bottom = if (selecting) 2.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (a.canJustify) Checkbox(checked = checked, onCheckedChange = { onClick?.invoke() })
            }
        }
        Text("${a.position}.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline, modifier = Modifier.width(28.dp))
        Column(Modifier.weight(1f)) {
            Text(a.subject, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(a.typeName, style = MaterialTheme.typography.bodySmall, color = c)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            a.symbol?.let { Pill(it, c) }
            when {
                a.justification == Justification.Requested && !a.alreadyExcused && a.kind != PresenceKind.Excused -> Pill("Oczekuje", s.changed)
                a.justification == Justification.Rejected -> Pill("Odrzucone", s.bad)
            }
        }
    }
}

@Composable
private fun JustifyDialog(
    lessons: List<Attendance>,
    state: JustifyState?,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var reason by rememberSaveable { mutableStateOf("") }
    val sending = state as? JustifyState.Sending
    val failed = state as? JustifyState.Failed
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.TaskAlt, null) },
        title = { Text("Usprawiedliwienie") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val days = lessons.groupBy { it.date }.toSortedMap()
                Text(
                    "${plural(lessons.size, "lekcja", "lekcje", "lekcji")} · " +
                        days.entries.joinToString(", ") { (d, l) -> "${d.dm()} (${l.joinToString(",") { it.position.toString() }})" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 300) reason = it },
                    label = { Text("Powód") },
                    placeholder = { Text("np. choroba, wizyta u lekarza") },
                    enabled = sending == null,
                    minLines = 2, maxLines = 5,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReasonSuggestions.forEach { r ->
                        SuggestionChip(onClick = { reason = r }, label = { Text(r) }, enabled = sending == null)
                    }
                }
                when {
                    sending != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { if (sending.total == 0) 0f else sending.done / sending.total.toFloat() },
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        )
                        Text("Wysyłanie ${sending.done}/${sending.total}…", style = MaterialTheme.typography.bodySmall)
                    }
                    failed != null -> Text(
                        (if (failed.done > 0) "Wysłano ${failed.done} z ${failed.total}. " else "Nie udało się wysłać. ") + failed.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Text(
                        "Prośbę rozpatrzy wychowawca.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSend(reason.trim()) }, enabled = reason.isNotBlank() && sending == null) {
                Text(if (failed != null) "Spróbuj ponownie" else "Wyślij")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = sending == null) { Text("Anuluj") } },
    )
}

@Composable
private fun kindColor(k: PresenceKind): Color {
    val s = LocalSemantic.current
    return when (k) {
        PresenceKind.Present -> s.excellent
        PresenceKind.Late -> s.fair
        PresenceKind.Excused -> s.good
        PresenceKind.Absent -> s.bad
        PresenceKind.Exempt, PresenceKind.Other -> s.neutral
    }
}

@Composable
private fun Ring(fraction: Float, color: Color, center: @Composable () -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val d = size.minDimension - stroke
            val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(stroke))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, tl, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        center()
    }
}

@Composable
private fun Legend(color: Color, label: String, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Text(count.toString(), style = MaterialTheme.typography.labelLarge)
    }
}
