@file:OptIn(ExperimentalMaterial3Api::class)

package app.kreda.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kreda.Section
import app.kreda.SendState
import app.kreda.data.Contact
import app.kreda.data.Message
import app.kreda.ui.EmptyState
import app.kreda.ui.Initials
import app.kreda.ui.KredaCard
import app.kreda.ui.KredaTopBar
import app.kreda.ui.SectionBox
import app.kreda.ui.initialsOf
import app.kreda.ui.nameColor

@Composable
fun ComposeScreen(
    replyTo: Message?,
    contacts: Section<List<Contact>>,
    onLoadContacts: () -> Unit,
    state: SendState?,
    onSend: (Contact, String, String, String?) -> Unit,
    onSent: () -> Unit,
    onBack: () -> Unit,
) {
    var recipientKey by rememberSaveable { mutableStateOf<String?>(null) }
    var subject by rememberSaveable { mutableStateOf(replyTo?.let { if (it.subject.startsWith("RE:", true)) it.subject else "RE: ${it.subject}" }.orEmpty()) }
    var text by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val all = contacts.data.orEmpty()
    val recipient = all.firstOrNull { it.key == recipientKey }

    LaunchedEffect(Unit) { onLoadContacts() }
    // A reply goes back to whoever wrote, if the address book knows them.
    LaunchedEffect(all) {
        if (recipientKey == null && replyTo != null) {
            recipientKey = (all.firstOrNull { it.key == replyTo.senderKey } ?: all.singleOrNull { it.name == replyTo.sender })?.key
        }
    }
    LaunchedEffect(state) { if (state == SendState.Sent) onSent() }

    val sending = state == SendState.Sending
    Column(Modifier.fillMaxSize().imePadding()) {
        KredaTopBar(if (replyTo == null) "Nowa wiadomość" else "Odpowiedź", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KredaCard(Modifier.fillMaxWidth(), onClick = { picking = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (recipient != null) Initials(initialsOf(recipient.name), size = 40.dp, color = nameColor(recipient.name))
                    else Icon(Icons.Rounded.PersonSearch, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Do", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        Text(recipient?.name ?: "Wybierz odbiorcę", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            OutlinedTextField(
                value = subject, onValueChange = { if (it.length <= 200) subject = it }, label = { Text("Temat") },
                singleLine = true, enabled = !sending, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = text, onValueChange = { text = it }, label = { Text("Treść") },
                enabled = !sending, modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
            )
            if (state is SendState.Failed) Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { confirm = true },
                enabled = !sending && recipient != null && subject.isNotBlank() && text.isNotBlank(),
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            ) {
                if (sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (sending) "Wysyłanie…" else "Wyślij")
            }
        }
    }

    if (confirm && recipient != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Wysłać wiadomość?") },
            text = { Text("Do: ${recipient.name}\nTemat: ${subject.trim()}") },
            confirmButton = { TextButton(onClick = { confirm = false; onSend(recipient, subject, text, replyTo?.threadKey) }) { Text("Wyślij") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Anuluj") } },
        )
    }

    if (picking) {
        var query by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Odbiorca") },
            text = {
                Column(Modifier.heightIn(max = 420.dp)) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, placeholder = { Text("Szukaj") },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    SectionBox(contacts, onLoadContacts) { list ->
                        val found = list.filter { it.name.contains(query.trim(), true) }
                        LazyColumn {
                            if (found.isEmpty()) item { EmptyState(Icons.Rounded.PersonSearch, "Brak odbiorców") }
                            items(found, key = { it.key }) { c ->
                                Text(
                                    c.name, style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.fillMaxWidth().clickable { recipientKey = c.key; picking = false }.padding(vertical = 12.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Zamknij") } },
        )
    }
}
