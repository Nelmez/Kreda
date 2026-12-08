package app.kreda.ui

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

val PL: Locale = Locale.forLanguageTag("pl-PL")

private val time = DateTimeFormatter.ofPattern("H:mm")
private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", PL)
private val dayMonthShort = DateTimeFormatter.ofPattern("d MMM", PL)
private val full = DateTimeFormatter.ofPattern("EEEE, d MMMM", PL)

fun LocalTime?.hm(): String = this?.format(time) ?: "–"

fun DayOfWeek.short(): String = getDisplayName(TextStyle.SHORT, PL).replaceFirstChar { it.uppercase() }.trimEnd('.')
fun DayOfWeek.long(): String = getDisplayName(TextStyle.FULL, PL).replaceFirstChar { it.uppercase() }

/** "dziś", "jutro", "wczoraj", "pt, 12 gru" … */
fun LocalDate.relative(today: LocalDate = LocalDate.now()): String {
    val d = ChronoUnit.DAYS.between(today, this)
    return when (d) {
        0L -> "Dziś"
        1L -> "Jutro"
        2L -> "Pojutrze"
        -1L -> "Wczoraj"
        in 3..6 -> dayOfWeek.long()
        else -> format(dayMonth)
    }
}

fun LocalDate.dm(): String = format(dayMonth)
fun LocalDate.dmShort(): String = format(dayMonthShort).trimEnd('.')
fun LocalDate.fullDay(): String = format(full).replaceFirstChar { it.uppercase() }

fun LocalDateTime.messageStamp(now: LocalDateTime = LocalDateTime.now()): String {
    val days = ChronoUnit.DAYS.between(toLocalDate(), now.toLocalDate())
    return when {
        days == 0L -> toLocalTime().format(time)
        days == 1L -> "wczoraj"
        days < 7 -> dayOfWeek.short()
        else -> toLocalDate().dmShort()
    }
}

fun daysUntil(date: LocalDate, today: LocalDate = LocalDate.now()): String {
    val d = ChronoUnit.DAYS.between(today, date)
    return when {
        d == 0L -> "dziś"
        d == 1L -> "jutro"
        d > 1 -> "za $d dni"
        d == -1L -> "wczoraj"
        else -> "${-d} dni temu"
    }
}

fun Double.avg(): String = String.format(PL, "%.2f", this)

fun plural(n: Int, one: String, few: String, many: String): String {
    val form = when {
        n == 1 -> one
        n % 10 in 2..4 && n % 100 !in 12..14 -> few
        else -> many
    }
    return "$n $form"
}

fun greeting(now: LocalTime = LocalTime.now()): String = when (now.hour) {
    in 5..10 -> "Dzień dobry"
    in 11..17 -> "Cześć"
    else -> "Dobry wieczór"
}
