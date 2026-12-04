package com.example.ui.util

import android.content.Context
import android.text.format.Formatter
import com.example.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FormatUtils {

    fun formatSize(context: Context, bytes: Long): String {
        return Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0L))
    }

    fun formatDayTitle(context: Context, dayEpochMillis: Long): String {
        val todayStart = startOfDay(System.currentTimeMillis())
        val calYesterday = Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterdayStart = calYesterday.timeInMillis

        val dateFormat = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault())
        val formattedDate = dateFormat.format(Date(dayEpochMillis))

        return when (dayEpochMillis) {
            todayStart -> "${context.getString(R.string.day_today)} • $formattedDate"
            yesterdayStart -> "${context.getString(R.string.day_yesterday)} • $formattedDate"
            else -> formattedDate
        }
    }

    fun formatTimeOnly(timestampMillis: Long): String {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        return timeFormat.format(Date(timestampMillis))
    }

    fun formatShortDateTime(timestampMillis: Long): String {
        val df = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
        return df.format(Date(timestampMillis))
    }

    fun remainingDaysCount(expiresAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = expiresAtMillis - nowMillis
        if (diff <= 0L) return -1
        val oneDayMillis = 24L * 60L * 60L * 1000L
        return (diff / oneDayMillis).toInt()
    }

    private fun startOfDay(timestamp: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestamp
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
