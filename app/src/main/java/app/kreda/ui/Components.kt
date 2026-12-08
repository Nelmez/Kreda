@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import app.kreda.Section
import app.kreda.data.Parse

// ---------------------------------------------------------------- grades

@Composable
fun gradeColor(content: String): Color {
    val s = LocalSemantic.current
    val v = Parse.gradeValue(content)
    return when {
        v == null -> if (content.trim() == "+") s.excellent else if (content.trim() == "-") s.weak else s.neutral
        v >= 5.5 -> s.excellent
        v >= 4.5 -> s.excellent.copy(alpha = 0.85f).compositeOver(s.good)
        v >= 3.5 -> s.good
        v >= 2.5 -> s.fair
        v >= 1.5 -> s.weak
        else -> s.bad
    }
}

@Composable
fun averageColor(avg: Double?): Color {
    val s = LocalSemantic.current
    return when {
        avg == null -> s.neutral
        avg >= 4.75 -> s.excellent
        avg >= 3.75 -> s.good
        avg >= 2.75 -> s.fair
        avg >= 1.75 -> s.weak
        else -> s.bad
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

@Composable
fun GradeChip(content: String, modifier: Modifier = Modifier, size: Dp = 38.dp, onClick: (() -> Unit)? = null) {
    val c = gradeColor(content)
    Box(
        modifier
            .widthIn(min = size)
            .height(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(c.copy(alpha = 0.16f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            content,
            color = c,
            fontFamily = Poppins,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.42f).sp,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------- layout

@Composable
fun KredaCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val inner: @Composable () -> Unit = { Column(Modifier.padding(padding), content = content) }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = color, tonalElevation = 0.dp, content = inner)
    } else {
        Surface(modifier = modifier, shape = shape, color = color, tonalElevation = 0.dp, content = inner)
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
fun Initials(text: String, modifier: Modifier = Modifier, size: Dp = 44.dp, color: Color = MaterialTheme.colorScheme.primary) {
    Box(modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Text(text, color = color, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.36f).sp)
    }
}

/** Stable colour per name, for avatars. */
@Composable
fun nameColor(name: String): Color {
    val s = LocalSemantic.current
    val palette = listOf(s.excellent, s.good, s.changed, s.weak, MaterialTheme.colorScheme.primary, s.fair)
    return palette[(name.hashCode() and 0x7fffffff) % palette.size]
}

fun initialsOf(name: String): String =
    name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase().ifBlank { "?" }

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.clip(CircleShape).background(color.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 3.dp),
        color = color,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
    )
}

@Composable
fun EmptyState(icon: ImageVector, title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.primary, size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun ErrorStrip(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CloudOff, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp), maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            if (onRetry != null) TextButton(onClick = onRetry) { Text("Ponów", color = MaterialTheme.colorScheme.onErrorContainer) }
        }
    }
}

/** Pull-to-refresh wrapper that handles first-load, error and empty states for one data section. */
@Composable
fun <T> SectionBox(
    section: Section<T>,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = section.loading && section.data != null,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        val data = section.data
        when {
            data != null -> content(data)
            section.error != null -> Column(Modifier.fillMaxSize().padding(16.dp)) { ErrorStrip(section.error, onRefresh) }
            else -> Box(Modifier.fillMaxSize()) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).align(Alignment.TopCenter))
            }
        }
    }
}

@Composable
fun StaleBanner(section: Section<*>, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(section.error != null && section.data != null, enter = expandVertically(), exit = shrinkVertically()) {
        ErrorStrip("Pokazuję zapisane dane. ${section.error ?: ""}", onRetry, modifier)
    }
}

@Composable
fun KredaTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Wstecz") }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/** One line that shrinks to fit its space instead of being cut off or wrapping (tab and picker labels). */
@Composable
fun FitText(text: String, modifier: Modifier = Modifier) {
    val base = LocalTextStyle.current
    val color = LocalContentColor.current
    BasicText(
        text,
        modifier = modifier,
        style = base.copy(color = color, letterSpacing = 0.sp, textAlign = TextAlign.Center),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(
            minFontSize = 8.sp,
            maxFontSize = if (base.fontSize.isSpecified) base.fontSize else 14.sp,
            stepSize = 0.25.sp,
        ),
    )
}

val ListPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)
val ItemGap = Arrangement.spacedBy(10.dp)
