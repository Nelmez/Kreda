package app.kreda.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID

class HebeException(val code: Int, message: String) : IOException(message)

/** Pure helpers for the "Hebe" mobile API request signature, kept free of Android types for tests. */
object HebeSigning {
    private val dateFormat = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).withZone(ZoneOffset.UTC)

    fun date(now: Instant = Instant.now()): String = dateFormat.format(now)

    /**
     * The path from "api/mobile/" on, WITHOUT the query string, percent-encoded with nothing kept safe,
     * lowercased. (Signing the query too makes every request with parameters fail as "not authorised".)
     */
    fun canonicalUrl(fullUrl: String): String {
        val noQuery = fullUrl.substringBefore('?').substringBefore('#')
        val i = noQuery.indexOf("api/mobile/")
        val path = if (i >= 0) noQuery.substring(i) else noQuery
        return URLEncoder.encode(path, "UTF-8")
            .replace("+", "%20").replace("*", "%2A").replace("%7E", "~")
            .lowercase(Locale.ROOT)
    }

    fun digest(body: String): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(body.toByteArray(Charsets.UTF_8)))

    data class Parts(val headerNames: String, val signedValue: String)

    fun parts(canonicalUrl: String, digest: String?, date: String): Parts {
        val entries = listOfNotNull("vCanonicalUrl" to canonicalUrl, digest?.let { "Digest" to it }, "vDate" to date)
        return Parts(entries.joinToString(" ") { it.first }, entries.joinToString("") { it.second })
    }

    fun signatureHeader(fingerprint: String, headerNames: String, signature: String): String =
        "keyId=\"$fingerprint\",headers=\"$headerNames\",algorithm=\"sha256withrsa\",signature=Base64(SHA256withRSA($signature))"

    /**
     * Joins a base URL and an endpoint. Pupil RestURLs from register/hebe already end in "/api"
     * (".../warszawa/000123/api"); the registration base (".../warszawa") does not.
     */
    fun endpointUrl(baseUrl: String, path: String): String {
        val base = baseUrl.trimEnd('/')
        val prefix = if (base.endsWith("/api", ignoreCase = true)) "$base/mobile/" else "$base/api/mobile/"
        return prefix + path.trimStart('/')
    }

    fun query(params: Map<String, String>): String =
        params.entries.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

class HebeApi(
    private val deviceModel: String,
    private val signer: (ByteArray) -> String = DeviceKey::sign,
    private val fingerprint: () -> String = DeviceKey::fingerprint,
) {
    companion object {
        // Identity of the official app this archive was taken from (manifest: 26.08.00 (G), versionCode 1017).
        const val APP_NAME = "DzienniczekPlus 3.0"
        const val APP_VERSION = "26.08.00 (G)"
        const val APP_VERSION_CODE = "1017"
        const val USER_AGENT = "Dart/3.8 (dart:io)"
        const val FIRST_SYNC = "1970-01-01 01:00:00"
        private const val MIN_ID = Int.MIN_VALUE.toString()
        private val stampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }

    /** Returns the response's "Envelope" (JSONObject, JSONArray or null). */
    suspend fun get(baseUrl: String, path: String, params: Map<String, String> = emptyMap(), pupilId: Int? = null): Any? {
        val url = buildString {
            append(HebeSigning.endpointUrl(baseUrl, path))
            if (params.isNotEmpty()) append('?').append(HebeSigning.query(params))
        }
        return send("GET", url, null, pupilId)
    }

    suspend fun post(baseUrl: String, path: String, envelope: Any, pupilId: Int? = null): Any? {
        val url = HebeSigning.endpointUrl(baseUrl, path)
        val body = JSONObject()
            .put("AppName", APP_NAME)
            .put("AppVersion", APP_VERSION)
            .put("NotificationToken", "")
            .put("API", 1)
            .put("RequestId", UUID.randomUUID().toString())
            .put("Timestamp", System.currentTimeMillis() / 1000)
            .put("TimestampFormatted", LocalDateTime.now().format(stampFormat))
            .put("Envelope", envelope)
        return send("POST", url, body.toString(), pupilId)
    }

    /** Fetches every page of a list endpoint (lastId/pageSize paging). */
    suspend fun getAll(
        baseUrl: String, path: String, params: Map<String, String>,
        pageSize: Int = 500, maxPages: Int = 10, pupilId: Int? = null,
        /** Some endpoints (grade averages and summaries) reject lastSyncDate. */
        withSync: Boolean = true,
    ): JSONArray {
        val all = JSONArray()
        var lastId = MIN_ID
        repeat(maxPages) {
            val page = get(
                baseUrl, path,
                params + mapOf("lastId" to lastId, "pageSize" to pageSize.toString()) +
                    (if (withSync) mapOf("lastSyncDate" to FIRST_SYNC) else emptyMap()),
                pupilId,
            ) as? JSONArray ?: return all
            for (i in 0 until page.length()) all.put(page.get(i))
            if (page.length() < pageSize) return all
            lastId = page.optJSONObject(page.length() - 1)?.optString("Id") ?: return all
        }
        return all
    }

    private fun endpointName(url: String) = url.substringBefore('?').substringAfter("/mobile/", url)

    private suspend fun send(method: String, url: String, body: String?, pupilId: Int?): Any? = withContext(Dispatchers.IO) {
        val date = HebeSigning.date()
        val canonical = HebeSigning.canonicalUrl(url)
        val digest = body?.let(HebeSigning::digest)
        val parts = HebeSigning.parts(canonical, digest, date)
        val signature = signer(parts.signedValue.toByteArray(Charsets.UTF_8))

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("vOS", "Android")
            setRequestProperty("vDeviceModel", deviceModel)
            setRequestProperty("vVersionCode", APP_VERSION_CODE)
            setRequestProperty("vAPI", "1")
            if (pupilId != null) setRequestProperty("vHint", pupilId.toString())
            setRequestProperty("vDate", date)
            setRequestProperty("vCanonicalUrl", canonical)
            setRequestProperty("Signature", HebeSigning.signatureHeader(fingerprint(), parts.headerNames, signature))
            if (body != null) {
                doOutput = true
                setRequestProperty("Digest", "SHA-256=$digest")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code >= 400) conn.errorStream else conn.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONTokener(text).nextValue() as? JSONObject }.getOrNull()
                ?: throw IOException(if (code >= 400) "Serwer odpowiedział błędem $code (${endpointName(url)})" else "Nieoczekiwana odpowiedź serwera (${endpointName(url)})")
            val status = json.obj("Status")
            val statusCode = status?.int("Code") ?: 0
            if (statusCode != 0) throw HebeException(statusCode, status?.str("Message") ?: "Błąd $statusCode")
            if (code >= 400) throw IOException("Serwer odpowiedział błędem $code (${endpointName(url)})")
            if (json.isNull("Envelope")) null else json.get("Envelope")
        } finally {
            conn.disconnect()
        }
    }
}
