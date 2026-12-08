@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui.screens

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kreda.Section
import app.kreda.data.Account
import app.kreda.data.Exam
import app.kreda.data.GradesData
import app.kreda.data.Homework
import app.kreda.data.Lesson
import app.kreda.data.LessonStatus
import app.kreda.data.Message
import app.kreda.ui.Dest
import app.kreda.ui.GradeChip
import app.kreda.ui.IconBadge
import app.kreda.ui.Initials
import app.kreda.ui.KredaCard
import app.kreda.ui.LocalSemantic
import app.kreda.ui.Pill
import app.kreda.ui.Poppins
import app.kreda.ui.SectionTitle
import app.kreda.ui.Tab
import app.kreda.ui.avg
import app.kreda.ui.averageColor
import app.kreda.ui.daysUntil
import app.kreda.ui.fullDay
import app.kreda.ui.greeting
import app.kreda.ui.hm
import app.kreda.ui.plural
import app.kreda.ui.relative
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

class HomeData(
    val account: Account,
    val lessons: List<Lesson>?,
    val lessonsLoading: Boolean,
    val grades: Section<GradesData>,
    val exams: List<Exam>,
    val homework: List<Homework>,
    val messages: List<Message>,
    val error: String?,
)

@Composable
fun HomeScreen(
    data: HomeData,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onTab: (Tab) -> Unit,
    onOpen: (Dest) -> Unit,
    now: LocalDateTime? = null,
) {
    val clock by produceState(now ?: LocalDateTime.now(), now) {
        if (now != null) return@produceState
        while (true) {
            value = LocalDateTime.now()
            delay(20_000)
        }
    }
    val today = clock.toLocalDate()
    val lessons = data.lessons.orEmpty()

    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Header(data.account, clock, onAccount = { onOpen(Dest.Settings) })
            }
            if (data.error != null) {
                item { app.kreda.ui.ErrorStrip(data.error, onRefresh) }
            }
            item {
                NowCard(lessons, clock, data.lessonsLoading && data.lessons == null) { onTab(Tab.Plan) }
            }
            item {
                AverageTile(data.grades, Modifier.fillMaxWidth()) { onTab(Tab.Grades) }
            }

            val unread = data.messages.count { !it.read }
            if (unread > 0) {
                item {
                    KredaCard(onClick = { onOpen(Dest.Messages) }, color = MaterialTheme.colorScheme.primaryContainer) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Rounded.MarkEmailUnread, MaterialTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    plural(unread, "nowa wiadomość", "nowe wiadomości", "nowych wiadomości"),
                                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    data.messages.first { !it.read }.let { "${it.sender}: ${it.subject}" },
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }

            // Today's (or the next school day's) plan
            val dayLessons = lessons.filter { it.date == today }
            val showDay = if (dayLessons.isEmpty() || dayLessons.last().end?.let { clock.toLocalTime().isAfter(it) } == true) {
                lessons.map { it.date }.firstOrNull { it.isAfter(today) }
            } else today
            if (showDay != null) {
                item {
                    SectionTitle(
                        if (showDay == today) "Dzisiaj" else showDay.relative(today),
                        action = "Plan", onAction = { onTab(Tab.Plan) },
                    )
                }
                item { DayPlanCard(lessons.filter { it.date == showDay }, if (showDay == today) clock else null) }
            }

            val recent = data.grades.data?.all.orEmpty().filter { g ->
                val d = g.date ?: return@filter false
                ChronoUnit.DAYS.between(d, today) in 0..14
            }.take(12)
            if (recent.isNotEmpty()) {
                item { SectionTitle("Nowe oceny", action = "Wszystkie", onAction = { onTab(Tab.Grades) }) }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                        items(recent, key = { it.id }) { g ->
                            KredaCard(
                                modifier = Modifier.width(132.dp),
                                onClick = { onOpen(Dest.Subject(g.subjectId)) },
                                padding = PaddingValues(14.dp),
                            ) {
                                GradeChip(g.content, size = 44.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(g.subject, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    g.category ?: g.column ?: "", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    g.date?.relative(today) ?: "", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    }
                }
            }

            val upcoming = buildList {
                data.exams.filter { !it.date.isBefore(today) && ChronoUnit.DAYS.between(today, it.date) <= 14 }
                    .forEach { add(Upcoming(it.date, it.subject, it.type, it.content, true)) }
                data.homework.filter { !it.date.isBefore(today) && ChronoUnit.DAYS.between(today, it.date) <= 14 }
                    .forEach { add(Upcoming(it.date, it.subject, "Zadanie domowe", it.content, false)) }
            }.sortedBy { it.date }
            item {
                SectionTitle("Nadchodzące", action = "Sprawdziany", onAction = { onOpen(Dest.Exams) })
            }
            if (upcoming.isEmpty()) {
                item {
                    KredaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Rounded.Celebration, LocalSemantic.current.excellent)
                            Spacer(Modifier.width(12.dp))
                            Text("Nic w kalendarzu na najbliższe dwa tygodnie.", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else {
                item {
                    KredaCard(padding = PaddingValues(vertical = 6.dp)) {
                        upcoming.forEach { u ->
                            UpcomingRow(u, today) { onOpen(if (u.exam) Dest.Exams else Dest.Homework) }
                        }
                    }
                }
            }
        }
    }
}

private class Upcoming(val date: LocalDate, val subject: String, val kind: String, val content: String?, val exam: Boolean)

@Composable
private fun UpcomingRow(u: Upcoming, today: LocalDate, onClick: () -> Unit) {
    val s = LocalSemantic.current
    val days = ChronoUnit.DAYS.between(today, u.date)
    val urgency = when {
        days <= 1 -> s.bad
        days <= 3 -> s.weak
        else -> s.good
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(if (u.exam) Icons.Rounded.Quiz else Icons.AutoMirrored.Rounded.Assignment, if (u.exam) s.changed else s.good)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${u.kind} · ${u.subject}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!u.content.isNullOrBlank()) {
                Text(u.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Pill(daysUntil(u.date, today), urgency)
    }
}

@Composable
private fun Header(account: Account, now: LocalDateTime, onAccount: () -> Unit) {
    val today = now.toLocalDate()
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(today.fullDay(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text("${greeting(now.toLocalTime())}, ${account.firstName}", style = MaterialTheme.typography.headlineSmall)
            }
            Spacer(Modifier.width(8.dp))
            Initials(account.initials, Modifier.clip(CircleShape).clickable(onClick = onAccount), size = 46.dp)
        }
        // School names are long: give them the full width and let them wrap.
        Text(
            listOfNotNull(account.className?.let { "klasa $it" }, account.schoolName).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NowCard(lessons: List<Lesson>, now: LocalDateTime, loading: Boolean, onClick: () -> Unit) {
    val today = now.toLocalDate()
    val time = now.toLocalTime()
    val todays = lessons.filter { it.date == today && it.status != LessonStatus.Cancelled && it.start != null && it.end != null }
    val current = todays.firstOrNull { !time.isBefore(it.start) && time.isBefore(it.end) }
    val next = todays.firstOrNull { it.start!!.isAfter(time) }
    val nextDay = lessons.filter { it.date.isAfter(today) && it.status != LessonStatus.Cancelled }.minByOrNull { it.date.toEpochDay() * 10_000 + (it.start?.toSecondOfDay() ?: 0) / 60 }

    val gradient = Brush.linearGradient(listOf(Color(0xFF1B6B57), Color(0xFF12493C)))
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(gradient).clickable(onClick = onClick)
            .padding(20.dp),
    ) {
        val white = Color.White
        val dim = Color.White.copy(alpha = 0.75f)
        Column {
            when {
                loading -> {
                    Text("Wczytuję plan…", style = MaterialTheme.typography.titleMedium, color = white)
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = white, trackColor = white.copy(alpha = 0.2f))
                }
                current != null -> {
                    Label("TERAZ", LocalSemantic.current.accent)
                    Spacer(Modifier.height(8.dp))
                    Text(current.subject, style = MaterialTheme.typography.headlineSmall, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(lessonMeta(current), style = MaterialTheme.typography.bodyMedium, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(14.dp))
                    val total = Duration.between(current.start, current.end).seconds.toFloat()
                    val done = Duration.between(current.start, time).seconds.toFloat()
                    LinearProgressIndicator(
                        progress = { (done / total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = LocalSemantic.current.accent, trackColor = white.copy(alpha = 0.18f), strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(8.dp))
                    Row {
                        val left = Duration.between(time, current.end).toMinutes() + 1
                        Text("jeszcze $left min", style = MaterialTheme.typography.labelLarge, color = white, maxLines = 1)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            next?.let { "potem: ${it.subject}" }.orEmpty(),
                            style = MaterialTheme.typography.labelLarge, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End, modifier = Modifier.weight(1f),
                        )
                    }
                }
                next != null -> {
                    val mins = Duration.between(time, next.start).toMinutes() + 1
                    Label(if (todays.first() == next) "PIERWSZA LEKCJA" else "PRZERWA", Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text(next.subject, style = MaterialTheme.typography.headlineSmall, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(lessonMeta(next), style = MaterialTheme.typography.bodyMedium, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (mins <= 90) "zaczyna się za $mins min · ${next.start.hm()}" else "o ${next.start.hm()}",
                        style = MaterialTheme.typography.labelLarge, color = white,
                    )
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Label(if (todays.isEmpty()) "WOLNE" else "PO LEKCJACH", Color.White)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (todays.isEmpty()) "Dziś bez lekcji" else "Koniec lekcji na dziś",
                                style = MaterialTheme.typography.headlineSmall, color = white,
                            )
                            if (nextDay != null) {
                                Text(
                                    "${nextDay.date.relative(today)} od ${nextDay.start.hm()} · ${nextDay.subject}",
                                    style = MaterialTheme.typography.bodyMedium, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Icon(Icons.Rounded.WbSunny, null, tint = LocalSemantic.current.accent, modifier = Modifier.size(44.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String, color: Color) {
    Text(
        text,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 3.dp),
        color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
    )
}

private fun lessonMeta(l: Lesson): String =
    listOfNotNull(
        "${l.start.hm()}–${l.end.hm()}",
        l.room?.let { "sala $it" },
        l.teacher,
    ).joinToString(" · ")

@Composable
private fun AverageTile(grades: Section<GradesData>, modifier: Modifier, onClick: () -> Unit) {
    val avg = grades.data?.overallAverage
    val count = grades.data?.all?.size ?: 0
    KredaCard(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Średnia ocen", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (count > 0) plural(count, "ocena", "oceny", "ocen") + " w okresie" else "brak ocen",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                avg?.avg() ?: if (grades.loading) "…" else "–",
                fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 36.sp, color = averageColor(avg), lineHeight = 40.sp,
            )
        }
    }
}

@Composable
private fun DayPlanCard(lessons: List<Lesson>, now: LocalDateTime?) {
    val s = LocalSemantic.current
    KredaCard(padding = PaddingValues(vertical = 8.dp)) {
        lessons.forEach { l ->
            val isNow = now != null && l.start != null && l.end != null &&
                !now.toLocalTime().isBefore(l.start) && now.toLocalTime().isBefore(l.end)
            val past = now != null && l.end != null && now.toLocalTime().isAfter(l.end)
            val alpha = if (past) 0.5f else 1f
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isNow) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    l.position.takeIf { it > 0 }?.toString() ?: "•",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline.copy(alpha = alpha),
                    modifier = Modifier.width(22.dp),
                )
                Text(
                    l.start.hm(), style = MaterialTheme.typography.labelLarge,
                    color = (if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = alpha),
                    modifier = Modifier.padding(end = 8.dp).widthIn(min = 44.dp), maxLines = 1,
                )
                Text(
                    l.subject,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                    textDecoration = if (l.status == LessonStatus.Cancelled) TextDecoration.LineThrough else null,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                when (l.status) {
                    LessonStatus.Cancelled -> Pill("odwołana", s.bad)
                    LessonStatus.Changed -> Pill("zmiana", s.changed)
                    LessonStatus.Normal -> l.room?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
                    }
                }
            }
        }
        if (lessons.isEmpty()) {
            Text(
                "Brak lekcji", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
