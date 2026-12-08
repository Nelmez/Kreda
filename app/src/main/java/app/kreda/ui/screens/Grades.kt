@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.kreda.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kreda.Section
import app.kreda.data.Grade
import app.kreda.data.GradesData
import app.kreda.data.Parse
import app.kreda.data.Period
import app.kreda.data.SubjectGrades
import app.kreda.ui.EmptyState
import app.kreda.ui.GradeChip
import app.kreda.ui.ItemGap
import app.kreda.ui.KredaCard
import app.kreda.ui.KredaTopBar
import app.kreda.ui.LocalSemantic
import app.kreda.ui.Pill
import app.kreda.ui.Poppins
import app.kreda.ui.SectionBox
import app.kreda.ui.StaleBanner
import app.kreda.ui.avg
import app.kreda.ui.averageColor
import app.kreda.ui.dm
import app.kreda.ui.plural
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GradesScreen(
    periods: List<Period>,
    period: Period?,
    section: Section<GradesData>,
    onPeriod: (Period) -> Unit,
    onRefresh: () -> Unit,
    onSubject: (Int) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (periods.size > 1) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                periods.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = p.id == period?.id,
                        onClick = { onPeriod(p) },
                        shape = SegmentedButtonDefaults.itemShape(i, periods.size),
                    ) { Text("Okres ${p.number}") }
                }
            }
        }
        SectionBox(section, onRefresh) { data ->
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = ItemGap,
            ) {
                item { StaleBanner(section, onRefresh) }
                if (data.subjects.isEmpty()) {
                    item { EmptyState(Icons.Rounded.School, "Brak ocen w tym okresie", "Gdy nauczyciele coś wpiszą, zobaczysz to tutaj.") }
                } else {
                    item { SummaryCard(data) }
                    items(data.subjects, key = { it.subjectId }) { s -> SubjectCard(s) { onSubject(s.subjectId) } }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(data: GradesData) {
    val avg = data.overallAverage
    val dist = IntArray(6)
    data.all.forEach { g -> g.value?.let { v -> dist[(v.roundToInt().coerceIn(1, 6)) - 1]++ } }
    val max = (dist.maxOrNull() ?: 0).coerceAtLeast(1)
    KredaCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Średnia ze wszystkich przedmiotów", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    avg?.avg() ?: "–", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 40.sp,
                    color = averageColor(avg), lineHeight = 44.sp,
                )
                Text(
                    plural(data.all.size, "ocena", "oceny", "ocen") + " · " + plural(data.subjects.size, "przedmiot", "przedmioty", "przedmiotów"),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Mini distribution chart, 1 → 6
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                dist.forEachIndexed { i, c ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.width(14.dp).height((6 + 50 * c / max).dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(app.kreda.ui.gradeColor("${i + 1}").copy(alpha = if (c == 0) 0.2f else 0.9f)),
                        )
                        Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectCard(s: SubjectGrades, onClick: () -> Unit) {
    KredaCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(end = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            AverageBadge(s.average)
        }
        if (s.grades.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.grades.take(18).forEach { GradeChip(it.content, size = 32.dp) }
                if (s.grades.size > 18) {
                    Text("+${s.grades.size - 18}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(6.dp))
                }
            }
        }
        if (s.proposed != null || s.final != null) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                s.proposed?.let { Pill("przewidywana: $it", MaterialTheme.colorScheme.tertiary) }
                s.final?.let { Pill("końcowa: $it", LocalSemantic.current.excellent) }
            }
        }
    }
}

@Composable
private fun AverageBadge(avg: Double?) {
    val c = averageColor(avg)
    Text(
        avg?.avg() ?: "–",
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
        color = c, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
    )
}

@Composable
fun SubjectScreen(subject: SubjectGrades?, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        KredaTopBar(subject?.name ?: "Przedmiot", onBack = onBack)
        if (subject == null) {
            EmptyState(Icons.Rounded.School, "Brak danych przedmiotu")
            return
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = ItemGap) {
            item {
                KredaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Średnia ważona", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                subject.average?.avg() ?: "–", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 40.sp,
                                color = averageColor(subject.average), lineHeight = 44.sp,
                            )
                            Text(plural(subject.grades.size, "ocena", "oceny", "ocen"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            subject.proposed?.let { Pill("przewidywana: $it", MaterialTheme.colorScheme.tertiary) }
                            subject.final?.let { Pill("końcowa: $it", LocalSemantic.current.excellent) }
                        }
                    }
                }
            }
            item { GradeCalculator(subject) }
            if (subject.grades.isNotEmpty()) {
                item {
                    KredaCard(padding = PaddingValues(vertical = 4.dp)) {
                        subject.grades.forEachIndexed { i, g ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            GradeRow(g)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeRow(g: Grade) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
        GradeChip(g.content, size = 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(g.category ?: g.column ?: "Ocena", style = MaterialTheme.typography.titleSmall)
            if (g.column != null && g.category != null && g.column != g.category) {
                Text(g.column, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                listOfNotNull(g.date?.dm(), g.teacher).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!g.comment.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("„${g.comment}”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("waga", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            Text(
                if (g.weight % 1.0 == 0.0) g.weight.toInt().toString() else String.format(Locale.US, "%.1f", g.weight),
                style = MaterialTheme.typography.titleSmall,
                color = if (g.weight > 0 && Parse.gradeValue(g.content) != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
            )
        }
    }
}
