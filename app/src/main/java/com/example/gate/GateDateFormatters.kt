package com.example.gate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun rememberGateMinuteTickerMillis(): Long {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    return nowMillis
}

private val gateDateTimeThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
}

private val gateTimeShortThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
}

private val gateDayLabelThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
}

private val gateDayWithWeekdayThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("dd.MM.yyyy (EEEE)", Locale.forLanguageTag("pl-PL"))
}

private val gateIsoDateThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd", Locale.US)
}

private val gateTime24ThreadLocal = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm", Locale.US)
}

private fun threadLocalFormat(holder: ThreadLocal<SimpleDateFormat>, pattern: String, locale: Locale): SimpleDateFormat =
    holder.get() ?: SimpleDateFormat(pattern, locale)

internal fun formatGateDateTime(millis: Long): String =
    threadLocalFormat(gateDateTimeThreadLocal, "dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(millis))

internal fun formatGateTimeShort(millis: Long): String =
    threadLocalFormat(gateTimeShortThreadLocal, "dd.MM HH:mm", Locale.getDefault()).format(Date(millis))

internal fun formatGateDayLabel(date: Date): String =
    threadLocalFormat(gateDayLabelThreadLocal, "dd.MM.yyyy", Locale.getDefault()).format(date)

internal fun formatGateDayWithWeekday(date: Date): String =
    threadLocalFormat(gateDayWithWeekdayThreadLocal, "dd.MM.yyyy (EEEE)", Locale.forLanguageTag("pl-PL")).format(date)

internal fun formatGateIsoDate(millis: Long): String =
    threadLocalFormat(gateIsoDateThreadLocal, "yyyy-MM-dd", Locale.US).format(Date(millis))

internal fun formatGateTime24(millis: Long): String =
    threadLocalFormat(gateTime24ThreadLocal, "HH:mm", Locale.US).format(Date(millis))

internal fun parseGatePlannedDateMillis(input: String): Long? {
    val clean = input.trim()
    if (clean.isBlank()) return null
    val patterns = listOf("dd.MM.yyyy HH:mm", "yyyy-MM-dd HH:mm", "dd.MM.yyyy")
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.getDefault()).apply { isLenient = false }.parse(clean)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}
