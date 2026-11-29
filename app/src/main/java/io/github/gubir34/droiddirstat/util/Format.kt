package io.github.gubir34.droiddirstat.util

import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Format {
    private val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB")

    fun size(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        var v = bytes.toDouble()
        var u = 0
        while (v >= 1024 && u < units.size - 1) {
            v /= 1024
            u++
        }
        val pattern = if (v >= 100) "%.0f %s" else if (v >= 10) "%.1f %s" else "%.2f %s"
        return String.format(Locale.getDefault(), pattern, v, units[u])
    }

    fun percent(part: Long, whole: Long): String =
        if (whole <= 0) "" else String.format(Locale.getDefault(), "%.1f%%", part * 100.0 / whole)

    fun count(n: Int): String = String.format(Locale.getDefault(), "%,d", n)

    fun count(n: Long): String = String.format(Locale.getDefault(), "%,d", n)

    fun date(seconds: Long): String =
        if (seconds <= 0) "" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(seconds * 1000))
}
