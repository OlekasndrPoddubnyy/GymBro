package com.my.gymbro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// Report: formattazione di numeri, pesi, durate e date.

internal fun compatto(v: Double): String =
    if (v >= 1000) "%.1fk".format(v / 1000) else v.toInt().toString()

internal fun formattaDurata(ms: Long): String {
    val min = TimeUnit.MILLISECONDS.toMinutes(ms)
    val sec = TimeUnit.MILLISECONDS.toSeconds(ms) % 60
    return "%d min %02d s".format(min, sec)
}

internal fun formattaPesoReport(kg: Float): String =
    if (kg % 1f == 0f) kg.toInt().toString() else "%.1f".format(kg)

internal fun dataBreve(ms: Long): String =
    SimpleDateFormat("d MMM", Locale.ITALIAN).format(Date(ms))

/** Es. "dom 22 nov"; con l'anno se non è quello in corso. */
internal fun dataStorico(ms: Long): String {
    val anno = SimpleDateFormat("yyyy", Locale.ITALIAN)
    val stessoAnno = anno.format(Date(ms)) == anno.format(Date())
    return SimpleDateFormat(if (stessoAnno) "EEE d MMM" else "d MMM yyyy", Locale.ITALIAN).format(Date(ms))
}

/** Es. "45 s", "52 min", "1 h 05". */
internal fun durataBreve(ms: Long): String {
    val sec = TimeUnit.MILLISECONDS.toSeconds(ms)
    val min = sec / 60
    return when {
        min < 1 -> "$sec s"
        min < 60 -> "$min min"
        else -> "%d h %02d".format(min / 60, min % 60)
    }
}
