package app.kreda.data

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID

/** Reads what eduvulcan.pl/api/ap returns: an HTML page whose hidden "ap" input holds JSON with JWT "Tokens". */
object ApPayload {
    private val jwt = Regex("eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*")

    fun tokens(input: String): List<String> {
        val text = input
            .replace("&quot;", "\"").replace("&#34;", "\"").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start in 0 until end) {
            runCatching {
                val tokens = JSONObject(text.substring(start, end + 1)).arr("Tokens").strings()
                if (tokens.isNotEmpty()) return tokens
            }
        }
        return jwt.findAll(text).map { it.value }.distinct().toList()
    }

    /** The "tenant" claim of a JWT (the school system's symbol, e.g. "warszawa"). */
    fun tenant(token: String): String? {
        val payload = token.split('.').getOrNull(1) ?: return null
        val json = runCatching {
            String(java.util.Base64.getUrlDecoder().decode(payload.padEnd((payload.length + 3) / 4 * 4, '=')))
        }.getOrNull() ?: return null
        return runCatching { JSONObject(json).str("tenant") }.getOrNull()
    }
}

/** Tenant -> communication host, from the mapping shipped with the official app (assets/endpoints.json). */
class Endpoints(json: String) {
    private val map: Map<String, String>
    private val fallback: String

    init {
        val root = JSONObject(json)
        val m = mutableMapOf<String, String>()
        var first: String? = null
        for (w in root.arr("websites").objects()) {
            val url = w.str("CommunicationUrl") ?: continue
            if (first == null) first = url
            for (t in w.arr("Tenants").strings()) m[t.lowercase()] = url
        }
        map = m
        fallback = first ?: "https://lekcjaplus.vulcan.net.pl"
    }

    fun communicationUrl(tenant: String): String = map[tenant.lowercase()] ?: fallback
}

enum class ThemeMode { System, Light, Dark }

data class Settings(val theme: ThemeMode = ThemeMode.System, val dynamicColor: Boolean = false, val notifications: Boolean = false)

class Repository(private val context: Context) {
    private val prefs = context.getSharedPreferences("kreda", Context.MODE_PRIVATE)
    private val cacheDir = File(context.filesDir, "cache").apply { mkdirs() }
    private val endpoints by lazy { Endpoints(context.assets.open("endpoints.json").bufferedReader().use { it.readText() }) }
    private val api by lazy { HebeApi(deviceModel()) }

    var demo: Boolean
        get() = prefs.getBoolean("demo", false)
        set(v) = prefs.edit().putBoolean("demo", v).apply()

    var selectedKey: String?
        get() = prefs.getString("selected", null)
        set(v) = prefs.edit().putString("selected", v).apply()

    var settings: Settings
        get() = Settings(
            theme = runCatching { ThemeMode.valueOf(prefs.getString("theme", null)!!) }.getOrDefault(ThemeMode.System),
            dynamicColor = prefs.getBoolean("dynamic", false),
            notifications = prefs.getBoolean("notifications", false),
        )
        set(v) = prefs.edit().putString("theme", v.theme.name).putBoolean("dynamic", v.dynamicColor)
            .putBoolean("notifications", v.notifications).apply()

    // ---------------------------------------------------------------- what notifications have already covered

    private fun seenKey(kind: String, a: Account) = "seen:$kind:${a.key}"

    /** null when this list has never been looked at. */
    fun seen(kind: String, a: Account): Set<String>? = prefs.getStringSet(seenKey(kind, a), null)?.toSet()

    fun markSeen(kind: String, a: Account, keys: List<String>) {
        // Hashes, so no grade or message text sits in plain preferences.
        val old = seen(kind, a).orEmpty()
        prefs.edit().putStringSet(seenKey(kind, a), (old.take(2000) + keys.map(::hash)).toSet()).apply()
    }

    fun forgetSeen() {
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith("seen:") }.forEach { e.remove(it) }
        e.apply()
    }

    fun hash(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

    // ---------------------------------------------------------------- accounts

    fun accounts(): List<Account> {
        if (demo) return listOfNotNull(Account.parse(JSONObject(DemoData.account()), "demo"))
        val enc = prefs.getString("accounts", null) ?: return emptyList()
        return runCatching {
            JSONArray(SecureBox.decryptString(enc)).objects().mapNotNull { Account.parse(it.getJSONObject("raw"), it.getString("tenant")) }
        }.getOrDefault(emptyList())
    }

    private fun saveAccounts(list: List<Account>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("tenant", it.tenant).put("raw", it.raw)) }
        prefs.edit().putString("accounts", SecureBox.encryptString(arr.toString())).apply()
    }

    /** Registers this device with the tokens from eduvulcan.pl/api/ap and returns the pupils it can read. */
    suspend fun connect(apPayload: String): List<Account> {
        val tokens = ApPayload.tokens(apPayload)
        require(tokens.isNotEmpty()) { "Nie znaleziono tokenów. Zaloguj się w eduVULCAN i spróbuj ponownie." }
        if (!DeviceKey.exists()) DeviceKey.create()
        val selfId = prefs.getString("self_id", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("self_id", it).apply() }

        val byTenant = tokens.groupBy { ApPayload.tenant(it) ?: "" }
        val found = mutableListOf<Account>()
        var lastError: Exception? = null
        for ((tenant, group) in byTenant) {
            if (tenant.isBlank()) continue
            val base = endpoints.communicationUrl(tenant).trimEnd('/') + "/" + tenant
            try {
                step("Rejestracja urządzenia") {
                    api.post(
                        base, "register/jwt",
                        JSONObject()
                            .put("OS", "Android")
                            .put("Certificate", DeviceKey.publicKeyBase64())
                            .put("CertificateType", "RSA_PEM")
                            .put("DeviceModel", deviceModel())
                            .put("SelfIdentifier", selfId)
                            .put("CertificateThumbprint", DeviceKey.fingerprint())
                            .put("Tokens", JSONArray(group)),
                    )
                }
                val list = step("Pobieranie listy uczniów") {
                    api.get(base, "register/hebe", mapOf("mode" to "2")) as? JSONArray
                }
                list.objects().mapNotNullTo(found) { Account.parse(it, tenant) }
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (found.isEmpty()) throw lastError ?: IllegalStateException("Konto nie ma przypisanych uczniów.")
        val distinct = found.distinctBy { it.key }
        demo = false
        saveAccounts(distinct)
        if (distinct.none { it.key == selectedKey }) selectedKey = distinct.first().key
        return distinct
    }

    /** Prefixes errors with the registration step, so a failure says where it happened. */
    private inline fun <T> step(name: String, block: () -> T): T = try {
        block()
    } catch (e: HebeException) {
        throw HebeException(e.code, "$name: ${e.message}")
    } catch (e: java.io.IOException) {
        throw java.io.IOException("$name: ${e.message}", e)
    }

    fun startDemo() {
        demo = true
        selectedKey = null
    }

    fun signOut() {
        prefs.edit().clear().apply()
        cacheDir.listFiles()?.forEach { it.delete() }
        DeviceKey.delete()
        SecureBox.delete()
    }

    // ---------------------------------------------------------------- cache

    private fun cacheFile(key: String): File {
        val h = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        return File(cacheDir, "$h.bin")
    }

    fun cached(key: String): String? = runCatching {
        if (demo) return null
        String(SecureBox.decrypt(cacheFile(key).readBytes()))
    }.getOrNull()

    fun cachedWithin(key: String, millis: Long): Boolean =
        !demo && System.currentTimeMillis() - cacheFile(key).lastModified() < millis

    /** When [key] was last stored (epoch millis), 0 if never. */
    fun cacheTime(key: String): Long = if (demo) 0 else cacheFile(key).lastModified()

    fun store(key: String, raw: String) {
        if (demo) return
        runCatching { cacheFile(key).writeBytes(SecureBox.encrypt(raw.toByteArray())) }
    }

    // ---------------------------------------------------------------- data (each returns the raw JSON it parses from)

    // Parameters per endpoint follow what currently works against the live API (see the vultron client).
    private fun Account.gradeParams(period: Period?) = mapOf(
        "unitId" to unitId.toString(),
        "pupilId" to pupilId.toString(),
        "periodId" to (period?.id ?: 0).toString(),
    )

    private fun Account.range(from: LocalDate, to: LocalDate) = mapOf(
        "pupilId" to pupilId.toString(),
        "dateFrom" to from.toString(),
        "dateTo" to to.toString(),
    )

    /** Start of the school year, for lists that cover the whole year. */
    fun yearStart(a: Account): LocalDate =
        a.yearPeriods().firstOrNull()?.start ?: LocalDate.now().let { d -> LocalDate.of(if (d.monthValue >= 9) d.year else d.year - 1, 9, 1) }

    suspend fun grades(a: Account, period: Period?): String {
        if (demo) return DemoData.grades()
        val p = a.gradeParams(period)
        val grades = api.getAll(a.restUrl, "grade/byPupil", p, pupilId = a.pupilId)
        val averages = runCatching {
            api.getAll(a.restUrl, "grade/average/byPupil", p + ("scope" to "auto"), pupilId = a.pupilId, withSync = false)
        }.getOrDefault(JSONArray())
        val summary = runCatching {
            api.getAll(a.restUrl, "grade/summary/byPupil", p, pupilId = a.pupilId, withSync = false)
        }.getOrDefault(JSONArray())
        return JSONObject().put("grades", grades).put("averages", averages).put("summary", summary).toString()
    }

    suspend fun timetable(a: Account, from: LocalDate, to: LocalDate): String {
        if (demo) return DemoData.timetable(from)
        return api.getAll(a.restUrl, "schedule/withchanges/byPupil", a.range(from, to), pupilId = a.pupilId).toString()
    }

    suspend fun exams(a: Account): String =
        if (demo) DemoData.exams()
        else api.getAll(a.restUrl, "exam/byPupil", a.range(yearStart(a), LocalDate.now().plusDays(120)), pupilId = a.pupilId).toString()

    suspend fun homework(a: Account): String =
        if (demo) DemoData.homework()
        else api.getAll(a.restUrl, "homework/byPupil", a.range(yearStart(a), LocalDate.now().plusDays(120)), pupilId = a.pupilId).toString()

    suspend fun notes(a: Account): String =
        if (demo) DemoData.notes()
        else api.getAll(a.restUrl, "note/byPupil", mapOf("pupilId" to a.pupilId.toString()), pupilId = a.pupilId).toString()

    suspend fun attendance(a: Account, from: LocalDate, to: LocalDate): String {
        if (demo) return DemoData.attendance(from, to)
        return api.getAll(a.restUrl, "lesson/byPupil", a.range(from, to), pupilId = a.pupilId, maxPages = 20).toString()
    }

    suspend fun messages(a: Account): String {
        if (demo) return DemoData.messages()
        val box = a.messageBoxKey ?: return "[]"
        return api.getAll(
            a.restUrl, "messages/received/byBox",
            mapOf("box" to box, "pupilId" to a.pupilId.toString()),
            pageSize = 100, maxPages = 2, pupilId = a.pupilId,
        ).toString()
    }

    suspend fun addressBook(a: Account): String {
        if (demo) return DemoData.contacts()
        val box = a.messageBoxKey ?: return "[]"
        return (api.get(a.restUrl, "addressbook", mapOf("box" to box), a.pupilId) as? JSONArray ?: JSONArray()).toString()
    }

    suspend fun sendMessage(a: Account, to: Contact, subject: String, text: String, threadKey: String?) {
        if (demo) { kotlinx.coroutines.delay(400); return }
        api.post(a.restUrl, "messages", OutgoingMessage.build(a, to, subject, text, threadKey), a.pupilId)
    }

    suspend fun markRead(a: Account, m: Message) {
        if (demo) return
        val box = a.messageBoxKey ?: return
        api.post(a.restUrl, "messages/status", JSONArray().put(JSONObject().put("BoxKey", box).put("MessageKey", m.globalKey).put("Status", 1)), a.pupilId)
    }

    /**
     * Sends one excuse request for a lesson: POST mobile/presence/justification/lesson
     * {Reason, LessonClassId, PupilId, LoginId}; the class teacher accepts or rejects it.
     */
    suspend fun justify(a: Account, lessonClassId: Int, reason: String) {
        if (demo) { kotlinx.coroutines.delay(250); return }
        val env = JSONObject()
            .put("Reason", reason)
            .put("LessonClassId", lessonClassId)
            .put("PupilId", a.pupilId)
        a.loginId?.let { env.put("LoginId", it) }
        api.post(a.restUrl, "presence/justification/lesson", env, a.pupilId)
    }

    private fun deviceModel(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".replace(Regex("[^\\x20-\\x7E]"), "").trim().ifBlank { "Android" }.take(60)
}
