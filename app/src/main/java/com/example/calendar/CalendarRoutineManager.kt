package com.example.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.CalendarEventMatch
import com.example.data.model.CalendarRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "CalendarRoutine"

/**
 * Reads device-synced Google Calendar events via Android CalendarContract (works offline too),
 * matches events against configured title-keyword rules, and identifies meetings eligible
 * for automatic recording routines.
 */
class CalendarRoutineManager(private val context: Context) {

    fun hasCalendarPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun findUpcomingMatchingEvents(
        rules: List<CalendarRule>,
        windowHoursAhead: Int = 24
    ): List<CalendarEventMatch> = withContext(Dispatchers.IO) {
        if (!hasCalendarPermission() || rules.isEmpty()) return@withContext emptyList()

        val now = System.currentTimeMillis()
        val windowStart = now - 30 * 60 * 1000L // include meetings started up to 30m ago
        val windowEnd = now + windowHoursAhead * 60 * 60 * 1000L

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, windowStart)
        ContentUris.appendId(builder, windowEnd)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY
        )

        val matches = mutableListOf<CalendarEventMatch>()
        try {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)

                while (cursor.moveToNext()) {
                    val isAllDay = allDayIdx >= 0 && cursor.getInt(allDayIdx) == 1
                    if (isAllDay) continue

                    val eventId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    val begin = if (beginIdx >= 0) cursor.getLong(beginIdx) else 0L
                    val end = if (endIdx >= 0) cursor.getLong(endIdx) else begin + 30 * 60 * 1000L

                    if (title.isBlank() || end <= now) continue

                    val matchedRule = rules.firstOrNull { rule ->
                        rule.keyword.isNotBlank() && title.contains(rule.keyword, ignoreCase = true)
                    } ?: continue

                    matches.add(
                        CalendarEventMatch(
                            eventId = "$eventId:$begin",
                            title = title,
                            startTimeMillis = begin,
                            endTimeMillis = end,
                            matchedRuleKeyword = matchedRule.keyword,
                            matchedCategoryId = matchedRule.categoryId,
                            autoStartEnabled = matchedRule.autoStartEnabled
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying CalendarContract instances", e)
        }
        matches
    }

    /**
     * Checks if any matched event is currently active (within start window) and eligible for auto-start.
     */
    fun findAutoStartTriggerEvent(
        events: List<CalendarEventMatch>,
        alreadyTriggeredIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarEventMatch? {
        return events.firstOrNull { event ->
            event.autoStartEnabled &&
                event.eventId !in alreadyTriggeredIds &&
                nowMillis >= (event.startTimeMillis - 30_000L) &&
                nowMillis < event.endTimeMillis
        }
    }
}
