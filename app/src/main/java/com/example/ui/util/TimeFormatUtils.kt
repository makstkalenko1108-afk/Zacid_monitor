package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hmFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm", Locale.getDefault())
}

private val hmsFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("HH:mm:ss", Locale.getDefault())
}

fun formatTimeHm(millis: Long): String {
    if (millis <= 0L) return "--:--"
    return hmFormatter.get()?.format(Date(millis)) ?: "--:--"
}

fun formatTimeHms(millis: Long): String {
    if (millis <= 0L) return "--:--:--"
    return hmsFormatter.get()?.format(Date(millis)) ?: "--:--:--"
}

fun formatDurationClock(elapsedMillis: Long): String {
    val totalSec = (elapsedMillis.coerceAtLeast(0L) / 1000L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun formatCoordWgs84(lat: Double, lon: Double): String {
    return String.format(Locale.US, "%.3f°N %.3f°E", lat, lon)
}

fun compassDirectionShort(deg: Float): String {
    val norm = ((deg % 360f) + 360f) % 360f
    return when (((norm + 22.5f) / 45f).toInt() % 8) {
        0 -> "Пн"
        1 -> "ПнСх"
        2 -> "Сх"
        3 -> "ПдСх"
        4 -> "Пд"
        5 -> "ПдЗх"
        6 -> "Зх"
        else -> "ПнЗх"
    }
}
