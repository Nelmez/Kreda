@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.Attachment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kreda.NEEDS_PREMIUM
import app.kreda.Section
import app.kreda.data.Message
import app.kreda.ui.EmptyState
import app.kreda.ui.Initials
import app.kreda.ui.KredaCard
import app.kreda.ui.KredaTopBar
import app.kreda.ui.LocalSemantic
import app.kreda.ui.SectionBox
import app.kreda.ui.StaleBanner
import app.kreda.ui.initialsOf
import app.kreda.ui.messageStamp
import app.kreda.ui.nameColor
import java.time.format.DateTimeFormatter

@Composable
fun MessagesScreen(section: Section<List<Message>>, onRefresh: () -> Unit, onOpen: (Message) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    // Nothing saved and the server wants Premium: retrying won't help, so say why instead of showing an error.
    if (section.error == NEEDS_PREMIUM && section.data == null) {
        EmptyState(Icons.Rounded.Lock, "Wiadomości są w eduVULCAN Premium", "$NEEDS_PREMIUM Oceny, plan i reszta działają jak dotąd.")
        return
    }
    Column(Modifier.fillMaxSize()) {
        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            placeholder = { Text("Szukaj w wiadomościach") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Wyczyść") }
            },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        )
        SectionBox(section, onRefresh) { all ->
            val q = query.trim()
            val list = if (q.isEmpty()) all else all.filter {
                it.subject.contains(q, true) || it.sender.contains(q, true) || it.preview.contains(q, true)
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { StaleBanner(section, onRefresh) }
                if (list.isEmpty()) {
                    item {
                        EmptyState(
                            Icons.Rounded.Inbox,
                            if (q.isEmpty()) "Skrzynka jest pusta" else "Nic nie znaleziono",
                            if (q.isEmpty()) "Nowe wiadomości od szkoły pojawią się tutaj." else "Spróbuj innego słowa.",
                        )
                    }
                }
                items(list, key = { it.globalKey }) { m -> MessageRow(m) { onOpen(m) } }
            }
        }
    }
}

@Composable
private fun MessageRow(m: Message, onClick: () -> Unit) {
    val unread = !m.read
    KredaCard(
        onClick = onClick,
        padding = PaddingValues(14.dp),
        color = if (unread) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box {
                Initials(initialsOf(m.sender), size = 44.dp, color = nameColor(m.sender))
                if (unread) {
                    Box(
                        Modifier.align(Alignment.TopEnd).size(12.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(2.dp)
                            .clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        m.sender, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        m.sentAt?.messageStamp() ?: "", style = MaterialTheme.typography.labelSmall,
                        color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (m.important) Icon(Icons.Rounded.PriorityHigh, "Ważna", tint = LocalSemantic.current.bad, modifier = Modifier.size(16.dp))
                    Text(
                        m.subject, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (m.attachments.isNotEmpty()) Icon(Icons.Rounded.Attachment, "Załącznik", tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                }
                Text(
                    m.preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val fullStamp = DateTimeFormatter.ofPattern("d MMMM yyyy, H:mm", app.kreda.ui.PL)

@Composable
fun MessageScreen(message: Message?, onBack: () -> Unit, onSeen: (Message) -> Unit, onReply: ((Message) -> Unit)? = null) {
    LaunchedEffect(message?.globalKey) { message?.let(onSeen) }
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxSize()) {
        KredaTopBar("Wiadomość", onBack = onBack)
        if (message == null) {
            EmptyState(Icons.Rounded.Inbox, "Nie znaleziono wiadomości")
            return
        }
        val body: AnnotatedString = remember(message.contentHtml, linkColor) {
            runCatching {
                AnnotatedString.fromHtml(
                    message.contentHtml.ifBlank { "<i>(pusta wiadomość)</i>" },
                    linkStyles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)),
                )
            }.getOrElse { AnnotatedString(app.kreda.data.htmlToPlain(message.contentHtml)) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(message.subject, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Initials(initialsOf(message.sender), size = 44.dp, color = nameColor(message.sender))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(message.sender, style = MaterialTheme.typography.titleSmall)
                    Text(
                        listOfNotNull(
                            message.sentAt?.format(fullStamp),
                            message.receivers.takeIf { it.isNotEmpty() }?.let { "do: " + it.take(3).joinToString(", ") + if (it.size > 3) " +${it.size - 3}" else "" },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            SelectionContainer {
                Text(body, style = MaterialTheme.typography.bodyLarge)
            }
            if (message.attachments.isNotEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("Załączniki", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                message.attachments.forEach { a ->
                    KredaCard(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        onClick = a.url?.let { url -> { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } } },
                        padding = PaddingValues(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Attachment, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(a.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (onReply != null) {
                Spacer(Modifier.height(24.dp))
                FilledTonalButton(onClick = { onReply(message) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Rounded.Reply, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Odpowiedz")
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
