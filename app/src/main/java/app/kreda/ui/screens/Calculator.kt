@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package app.kreda.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kreda.data.GradeCalc
import app.kreda.data.Parse
import app.kreda.data.SubjectGrades
import app.kreda.ui.IconBadge
import app.kreda.ui.KredaCard
import app.kreda.ui.avg
import app.kreda.ui.averageColor

private val Targets = listOf(1.75, 2.75, 3.75, 4.75, 5.5)

/** Pretend grades and "what do I need for X". Nothing here is saved to the diary. */
@Composable
fun GradeCalculator(subject: SubjectGrades) {
    var open by rememberSaveable { mutableStateOf(false) }
    var weight by rememberSaveable { mutableIntStateOf(1) }
    var target by rememberSaveable { mutableIntStateOf(2) }
    // Pretend grades as "4+:2" (grade:weight), so they survive rotation.
    var added by rememberSaveable { mutableStateOf(listOf<String>()) }

    if (!open) {
        FilledTonalButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Calculate, null)
            Spacer(Modifier.width(8.dp))
            Text("Kalkulator ocen")
        }
        return
    }

    val real = GradeCalc.entries(subject.grades)
    val pretend = added.map { it.split(':').let { (g, w) -> GradeCalc.Entry(Parse.gradeValue(g)!!, w.toDouble()) } }
    val before = GradeCalc.average(real)
    val after = GradeCalc.average(real + pretend)

    KredaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Calculate, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text("Kalkulator", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(after?.avg() ?: "–", style = MaterialTheme.typography.headlineSmall, color = averageColor(after))
        }
        if (pretend.isNotEmpty()) {
            Text(
                "bez dodanych ocen: ${before?.avg() ?: "–"}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                added.forEachIndexed { i, e ->
                    val (g, w) = e.split(':')
                    InputChip(selected = true, onClick = { added = added.filterIndexed { j, _ -> j != i } }, label = { Text("$g (waga $w) ✕") })
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Waga nowej oceny", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            FilledTonalIconButton(onClick = { weight-- }, enabled = weight > 1) { Icon(Icons.Rounded.Remove, "Mniejsza waga") }
            Text("$weight", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 36.dp))
            FilledTonalIconButton(onClick = { weight++ }, enabled = weight < 20) { Icon(Icons.Rounded.Add, "Większa waga") }
        }
        Spacer(Modifier.height(8.dp))
        Text("Dodaj ocenę na próbę", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("1", "2", "3", "4", "5", "6").forEach { g ->
                FilterChip(selected = false, onClick = { added = added + "$g:$weight" }, label = { Text(g) })
            }
        }

        HorizontalDivider(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(12.dp))
        Text("Ile muszę dostać, żeby mieć średnią…", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Targets.forEachIndexed { i, t ->
                FilterChip(selected = target == i, onClick = { target = i }, label = { Text(t.avg()) })
            }
        }
        val goal = Targets[target]
        val need = GradeCalc.needed(real + pretend, goal, weight.toDouble())
        Column {
            Text(
                when {
                    after != null && after >= goal -> "Już masz. Najniższa ocena (waga $weight), która to utrzyma: ${need ?: "–"}"
                    need != null -> "Potrzebujesz co najmniej $need (waga $weight)"
                    else -> "Jedna ocena o wadze $weight nie wystarczy, nawet 6"
                },
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Liczone jako średnia ważona (plus = +0,5, minus = −0,25). Twoja szkoła może liczyć inaczej.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
