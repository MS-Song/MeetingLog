package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    private val dateTimeFormat = SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREAN)
    private val timeOnlyFormat = SimpleDateFormat("HH:mm", Locale.KOREAN)
    private val shortDateFormat = SimpleDateFormat("yyyy.MM.dd", Locale.KOREAN)

    fun formatDateTime(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun formatTime(millis: Long): String = timeOnlyFormat.format(Date(millis))

    fun formatShortDate(millis: Long): String = shortDateFormat.format(Date(millis))

    fun formatDurationSeconds(totalSeconds: Int): String {
        val hrs = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatOffsetMillis(millis: Long): String {
        val totalSecs = (millis / 1000L).toInt().coerceAtLeast(0)
        return formatDurationSeconds(totalSecs)
    }
}
