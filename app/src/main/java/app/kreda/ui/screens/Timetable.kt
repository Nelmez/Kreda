@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kreda.Section
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.kreda.data.Attendance
import app.kreda.data.Exam
import app.kreda.data.Period
import app.kreda.data.SkipAdvice
import app.kreda.data.SkipPlan
import app.kreda.ui.plural
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import app.kreda.data.SubjectAttendance
import kotlin.math.floor
import app.kreda.data.Lesson
import app.kreda.data.LessonStatus
import app.kreda.mondayOf
import app.kreda.ui.EmptyState
import app.kreda.ui.ErrorStrip
import app.kreda.ui.KredaCard
import app.kreda.ui.LocalSemantic
import app.kreda.ui.Pill
import app.kreda.ui.dmShort
import app.kreda.ui.hm
import app.kreda.ui.long
import app.kreda.ui.nameColor
import app.kreda.ui.short
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

@Composable
fun TimetableScreen(
    weekStart: LocalDate,
    section: Section<List<Lesson>>?,
    onWeek: (LocalDate) -> Unit,
    onRefresh: () -> Unit,
    now: LocalDateTime = LocalDateTime.now(),
    attendance: Section<List<Attendance>> = Section(),
    periods: List<Period> = emptyList(),
    exams: List<Exam> = emptyList(),
) {
    var asked by remember { mutableStateOf<Lesson?>(null) }
    // Picking several lessons; the picks survive swiping between days and weeks.
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(listOf<Lesson>()) }
    var showPlan by remember { mutableStateOf(false) }
    fun stopSelecting() { selecting = false; picked = emptyList() }
    BackHandler(enabled = selecting) { stopSelecting() }
    val today = now.toLocalDate()
    val lessons = section?.data.orEmpty()
    val hasWeekend = lessons.any { it.date.dayOfWeek.value >= 6 }
    val days = (0 until if (hasWeekend) 7 else 5).map { weekStart.plusDays(it.toLong()) }
    val initial = days.indexOf(today).takeIf { it >= 0 } ?: 0
    val pager = rememberPagerState(initialPage = initial) { days.size }
    val scope = rememberCoroutineScope()

    LaunchedEffect(weekStart) {
        pager.scrollToPage(days.indexOf(today).takeIf { it >= 0 } ?: 0)
    }

    Column(Modifier.fillMaxSize()) {
        // Week switcher
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onWeek(weekStart.minusWeeks(1)) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Poprzedni tydzień") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${weekStart.dmShort()} – ${weekStart.plusDays(if (hasWeekend) 6 else 4).dmShort()}",
                    style = MaterialTheme.typography.titleMedium,
                )
                val label = when (weekStart) {
                    mondayOf(today) -> "ten tydzień"
                    mondayOf(today).plusWeeks(1) -> "następny tydzień"
                    mondayOf(today).minusWeeks(1) -> "poprzedni tydzień"
                    else -> null
                }
                if (label != null) Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (weekStart != mondayOf(today)) {
                TextButton(onClick = { onWeek(mondayOf(today)) }) { Text("Dziś") }
            }
            IconButton(onClick = { onWeek(weekStart.plusWeeks(1)) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Następny tydzień") }
        }

        // Day pills
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            days.forEachIndexed { i, d ->
                val selected = pager.currentPage == i
                val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest, label = "day")
                val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                val count = lessons.count { it.date == d && it.status != LessonStatus.Cancelled }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(bg)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.dayOfWeek.short(), style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.8f))
                    Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = fg)
                    Box(
                        Modifier.padding(top = 2.dp).size(5.dp).clip(CircleShape)
                            .background(
                                when {
                                    d == today -> if (selected) fg else MaterialTheme.colorScheme.primary
                                    count > 0 -> fg.copy(alpha = 0.25f)
                                    else -> Color.Transparent
                                },
                            ),
                    )
                }
            }
        }

        if (section?.loading == true && section.data == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
        }
        if (section?.error != null) {
            ErrorStrip(
                if (section.data != null) "Pokazuję zapisany plan. ${section.error}" else section.error,
                onRefresh, Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        asked?.let { SkipSheet(it, attendance, periods, exams, today) { asked = null } }

        if (showPlan) PlanSheet(picked, attendance, periods, exams, today) { showPlan = false }

        Box(Modifier.weight(1f)) {
        PullToRefreshBox(
            isRefreshing = section?.loading == true && section.data != null,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                val day = days[page]
                val list = lessons.filter { it.date == day }
                if (list.isEmpty()) {
                    if (section?.data != null) {
                        LazyColumn(Modifier.fillMaxSize()) {
                            item { EmptyState(Icons.Rounded.BeachAccess, "${day.dayOfWeek.long()} bez lekcji", "Odpocznij.") }
                        }
                    } else Box(Modifier.fillMaxSize())
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (selecting) 140.dp else 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!selecting && list.any { it.status != LessonStatus.Cancelled }) {
                            item(key = "pick") {
                                FilledTonalButton(onClick = { selecting = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Czy mogę opuścić kilka lekcji?")
                                }
                            }
                        }
                        items(list, key = { "${it.position}-${it.subject}-${it.group}-${it.start}" }) { l ->
                            val open = l.status != LessonStatus.Cancelled
                            LessonRow(
                                l, now.takeIf { day == today },
                                checked = if (selecting && open) l in picked else null,
                                onClick = when {
                                    !open -> null
                                    selecting -> ({ picked = if (l in picked) picked - l else picked + l })
                                    else -> ({ asked = l })
                                },
                            )
                        }
                    }
                }
            }
        }
        if (selecting) {
            val day = days[pager.currentPage.coerceIn(0, days.lastIndex)]
            val open = lessons.filter { it.date == day && it.status != LessonStatus.Cancelled }
            val wholeDay = open.isNotEmpty() && picked.containsAll(open)
            Surface(tonalElevation = 3.dp, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (picked.isEmpty()) "Zaznacz lekcje" else "Wybrane: ${picked.size}",
                            style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { picked = if (wholeDay) picked - open.toSet() else (picked + open).distinct() }, enabled = open.isNotEmpty()) {
                            Text(if (wholeDay) "Odznacz dzień" else "Cały dzień")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { stopSelecting() }) { Text("Anuluj") }
                        Button(onClick = { showPlan = true }, enabled = picked.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("Sprawdź") }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SkipSheet(
    lesson: Lesson,
    attendance: Section<List<Attendance>>,
    periods: List<Period>,
    exams: List<Exam>,
    today: LocalDate,
    onDismiss: () -> Unit,
) {
    val s = LocalSemantic.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Czy mogę to opuścić?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(lesson.subject, style = MaterialTheme.typography.titleLarge)
            if (exams.any { it.date == lesson.date && it.subject == lesson.subject }) {
                Pill("tego dnia jest z tego sprawdzian", s.bad)
            }
            val data = attendance.data
            val advice = data?.let { SkipAdvice.of(it, lesson.subject, periods, today) }
            when {
                advice != null -> {
                    val (headline, color) = when (advice.verdict) {
                        SkipAdvice.Verdict.Safe -> "Możesz" to s.excellent
                        SkipAdvice.Verdict.Careful -> "Możesz, ale uważaj" to s.fair
                        SkipAdvice.Verdict.No -> "Lepiej nie" to s.bad
                    }
                    Text(headline, style = MaterialTheme.typography.headlineMedium, color = color)
                    fun pct(a: SubjectAttendance) = "${floor(a.percent).toInt()}%"
                    Text(
                        "Frekwencja ${pct(advice.now)} → ${pct(advice.after)} po tej nieobecności",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        when {
                            advice.after.percent < 50 -> "Spadniesz poniżej 50% z tego przedmiotu."
                            advice.after.canMiss == 0 -> "Potem nie będzie już można nic opuścić."
                            else -> "Potem możesz opuścić jeszcze ${advice.after.canMiss}."
                        } + " Teraz: ${advice.now.present} z ${advice.now.total}.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "Próg 50% liczony od lekcji, które już się odbyły. Nieobecność i tak trzeba usprawiedliwić.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                data == null && attendance.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                data == null -> Text(attendance.error ?: "Nie udało się pobrać frekwencji.", style = MaterialTheme.typography.bodyMedium)
                else -> Text("Nie ma jeszcze wpisów frekwencji z tego przedmiotu w tym semestrze.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun PlanSheet(
    picked: List<Lesson>,
    attendance: Section<List<Attendance>>,
    periods: List<Period>,
    exams: List<Exam>,
    today: LocalDate,
    onDismiss: () -> Unit,
) {
    val s = LocalSemantic.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Czy mogę opuścić ${plural(picked.size, "lekcję", "lekcje", "lekcji")}?",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val tests = picked.filter { l -> exams.any { it.date == l.date && it.subject == l.subject } }.map { it.subject }.distinct()
            if (tests.isNotEmpty()) Text("Sprawdzian w tym czasie: ${tests.joinToString(", ")}", style = MaterialTheme.typography.titleSmall, color = s.bad)
            val data = attendance.data
            if (data == null) {
                if (attendance.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                else Text(attendance.error ?: "Nie udało się pobrać frekwencji.", style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            val plan = SkipPlan.of(data, picked, periods, today)
            fun pct(v: Double) = "${floor(v).toInt()}%"
            fun color(v: SkipAdvice.Verdict?) = when (v) {
                SkipAdvice.Verdict.Safe -> s.excellent
                SkipAdvice.Verdict.Careful -> s.fair
                SkipAdvice.Verdict.No -> s.bad
                null -> s.neutral
            }
            Text(
                when (plan.verdict) {
                    SkipAdvice.Verdict.Safe -> "Możesz"
                    SkipAdvice.Verdict.Careful -> "Możesz, ale uważaj"
                    SkipAdvice.Verdict.No -> "Lepiej nie"
                    null -> "Brak danych"
                },
                style = MaterialTheme.typography.headlineMedium, color = color(plan.verdict),
            )
            plan.overall?.let { (before, after) ->
                Text("Cała frekwencja ${pct(before)} → ${pct(after)}", style = MaterialTheme.typography.titleSmall)
            }
            plan.subjects.forEach { item ->
                val a = item.advice
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${item.subject} × ${item.count}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            when {
                                a == null -> "brak wpisów w tym semestrze"
                                a.after.percent < 50 -> "spadniesz poniżej 50%"
                                else -> "potem możesz opuścić jeszcze ${a.after.canMiss}"
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    if (a != null) Text("${pct(a.now.percent)} → ${pct(a.after.percent)}", style = MaterialTheme.typography.titleSmall, color = color(a.verdict))
                }
            }
            Text(
                "Próg 50% liczony od lekcji, które już się odbyły. Nieobecności i tak trzeba usprawiedliwić.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LessonRow(l: Lesson, now: LocalDateTime?, checked: Boolean?, onClick: (() -> Unit)?) {
    val s = LocalSemantic.current
    val t = now?.toLocalTime()
    val isNow = t != null && l.start != null && l.end != null && !t.isBefore(l.start) && t.isBefore(l.end)
    val past = t != null && l.end != null && t.isAfter(l.end)
    val accent = when (l.status) {
        LessonStatus.Cancelled -> s.bad
        LessonStatus.Changed -> s.changed
        LessonStatus.Normal -> nameColor(l.subject)
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(52.dp).padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                l.start.hm(), style = MaterialTheme.typography.labelLarge,
                color = if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Medium,
            )
            Text(l.end.hm(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        KredaCard(
            Modifier.weight(1f),
            onClick = onClick,
            color = if (isNow || checked == true) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
            padding = PaddingValues(0.dp),
        ) {
            Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
                Box(Modifier.width(5.dp).fillMaxHeight().background(accent.copy(alpha = if (past) 0.35f else 1f)))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            l.subject, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                            textDecoration = if (l.status == LessonStatus.Cancelled) TextDecoration.LineThrough else null,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (past) 0.55f else 1f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (checked != null) {
                            Checkbox(checked = checked, onCheckedChange = null)
                        } else if (l.position > 0) {
                            Text("${l.position}.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    val meta = listOfNotNull(l.room?.let { "sala $it" }, l.teacher, l.group).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (l.status != LessonStatus.Normal || isNow) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (isNow) Pill("trwa teraz", MaterialTheme.colorScheme.primary)
                            when (l.status) {
                                LessonStatus.Cancelled -> Pill("odwołana", s.bad)
                                LessonStatus.Changed -> Pill("zastępstwo", s.changed)
                                LessonStatus.Normal -> Unit
                            }
                            if (l.note != null && !l.note.equals("zastępstwo", ignoreCase = true)) {
                                Text(
                                    l.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
