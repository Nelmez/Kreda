package app.kreda.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

// org.json returns the string "null" for JSON nulls, so every accessor checks isNull first.

fun JSONObject.str(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

fun JSONObject.obj(key: String): JSONObject? =
    if (!has(key) || isNull(key)) null else optJSONObject(key)

fun JSONObject.arr(key: String): JSONArray? =
    if (!has(key) || isNull(key)) null else optJSONArray(key)

fun JSONObject.int(key: String): Int? =
    if (!has(key) || isNull(key)) null else (opt(key) as? Number)?.toInt() ?: optString(key).toIntOrNull()

fun JSONObject.long(key: String): Long? =
    if (!has(key) || isNull(key)) null else (opt(key) as? Number)?.toLong() ?: optString(key).toLongOrNull()

fun JSONObject.dbl(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val v = opt(key)
    return when (v) {
        is Number -> v.toDouble()
        is String -> v.replace(',', '.').toDoubleOrNull()
        else -> null
    }?.takeUnless { it.isNaN() }
}

fun JSONObject.bool(key: String): Boolean = if (!has(key) || isNull(key)) false else optBoolean(key, false)

fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }

/** Hebe date objects look like {"Timestamp": 1694412000000, "Date": "2023-09-11", "DateDisplay": "11.09.2023", "Time": "08:00:00"}. */
fun JSONObject.date(key: String): LocalDate? {
    val o = obj(key) ?: return str(key)?.let(::parseDate)
    o.str("Date")?.let(::parseDate)?.let { return it }
    return o.long("Timestamp")?.let { Instant.ofEpochMilli(it).atZone(ZoneId.of("Europe/Warsaw")).toLocalDate() }
}

fun JSONObject.dateTime(key: String): LocalDateTime? {
    val o = obj(key) ?: return str(key)?.let(::parseDateTime)
    o.long("Timestamp")?.let { return Instant.ofEpochMilli(it).atZone(ZoneId.of("Europe/Warsaw")).toLocalDateTime() }
    val d = o.str("Date")?.let(::parseDate) ?: return null
    return d.atTime(parseTime(o.str("Time")) ?: LocalTime.MIDNIGHT)
}

fun parseDate(s: String): LocalDate? = runCatching { LocalDate.parse(s.take(10)) }.getOrNull()

/**
 * Newer API fields ("SentAt", "ModifiedAt", …) are strings: "2026-12-07", "2026-12-07 08:00:00",
 * or ISO with an offset ("2026-12-07T08:00:00+01:00"). Offsets are converted to Polish local time.
 */
fun parseDateTime(s: String): LocalDateTime? {
    val t = s.trim().replace(' ', 'T')
    runCatching { return java.time.OffsetDateTime.parse(t).atZoneSameInstant(ZoneId.of("Europe/Warsaw")).toLocalDateTime() }
    runCatching { return java.time.ZonedDateTime.parse(t).withZoneSameInstant(ZoneId.of("Europe/Warsaw")).toLocalDateTime() }
    runCatching { return LocalDateTime.parse(t.take(19)) }
    return parseDate(t)?.atStartOfDay()
}

/** First date found under any of the keys (new "…At" string fields or old {"Date": …} objects). */
fun JSONObject.anyDate(vararg keys: String): LocalDate? = keys.firstNotNullOfOrNull { k ->
    if (obj(k) == null) str(k)?.let { parseDateTime(it)?.toLocalDate() } else date(k)
}

fun JSONObject.anyDateTime(vararg keys: String): LocalDateTime? = keys.firstNotNullOfOrNull { dateTime(it) }

fun parseTime(s: String?): LocalTime? {
    if (s.isNullOrBlank()) return null
    val parts = s.trim().split(":")
    val h = parts.getOrNull(0)?.toIntOrNull() ?: return null
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return runCatching { LocalTime.of(h, m) }.getOrNull()
}

/** Displays a teacher/person object that may carry DisplayName or Name+Surname. */
fun JSONObject?.personName(): String? {
    if (this == null) return null
    str("DisplayName")?.let { return it }
    val n = listOfNotNull(str("Name"), str("Surname")).joinToString(" ")
    return n.ifBlank { null }
}
