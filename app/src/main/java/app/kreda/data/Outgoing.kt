package app.kreda.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Someone in the school's address book. */
data class Contact(val key: String, val name: String, val group: String?) {
    companion object {
        fun parse(raw: String): List<Contact> = JSONArray(raw).objects().mapNotNull { c ->
            Contact(c.str("GlobalKey") ?: return@mapNotNull null, c.str("Name") ?: return@mapNotNull null, c.str("Group"))
        }.distinctBy { it.key }.sortedBy { it.name.lowercase() }
    }
}

/** Body of POST mobile/messages. */
object OutgoingMessage {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    fun html(text: String): String = text.trim().lines().joinToString("") { line ->
        if (line.isBlank()) "<br>" else "<p>" + line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</p>"
    }

    fun build(
        account: Account,
        to: Contact,
        subject: String,
        text: String,
        threadKey: String? = null,
        now: LocalDateTime = LocalDateTime.now(),
    ): JSONObject {
        val box = requireNotNull(account.messageBoxKey) { "To konto nie ma skrzynki wiadomości" }
        val partition = account.raw.str("Partition") ?: account.raw.str("TopLevelPartition") ?: ""
        val key = UUID.randomUUID().toString()
        fun address(id: String, globalKey: String, name: String) = JSONObject()
            .put("Id", id).put("Partition", partition).put("Owner", box).put("GlobalKey", globalKey)
            .put("Name", name).put("Initials", "").put("HasRead", 0).put("Header", false).put("Extras", JSONObject())
        return JSONObject()
            .put("Id", UUID.randomUUID().toString())
            .put("GlobalKey", key)
            .put("Partition", partition)
            .put("ThreadKey", threadKey ?: key)
            .put("Subject", subject.trim())
            .put("Content", html(text))
            .put("Status", 1)
            .put("Owner", box)
            .put("SentAt", now.format(stamp))
            .put("ReadAt", JSONObject.NULL)
            .put("Sender", address("0", box, account.raw.obj("MessageBox")?.str("Name") ?: account.fullName))
            .put("Receiver", JSONArray().put(address("$box-${to.key}", to.key, to.name).put("Group", to.group ?: "")))
            .put("Attachments", JSONArray())
            .put("Importance", 0)
            .put("Withdrawn", false)
            .put("Folder", 1)
    }
}
