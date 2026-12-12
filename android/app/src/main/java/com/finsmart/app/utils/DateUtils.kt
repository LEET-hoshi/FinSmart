package com.finsmart.app.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateUtils {
    fun getCurrentMonth(): String {
        return SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(Date())
    }

    fun formatDate(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return ""
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = parser.parse(isoDate) ?: return isoDate
            val formatter = SimpleDateFormat("d MMMM yyyy", Locale("ru"))
            formatter.format(date)
        } catch (e: Exception) {
            isoDate
        }
    }

    fun toIsoDate(year: Int, month: Int, dayOfMonth: Int): String {
        val calendar = java.util.Calendar.getInstance()
        calendar.set(year, month, dayOfMonth)
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.time)
    }

    // Новая функция: переводит месяцы в "X лет Y мес."
    // Принимаем Long, чтобы избежать ошибки приведения типов
    fun formatMonths(months: Long): String {
        if (months < 12) return "$months мес."
        val years = months / 12
        val remainingMonths = (months % 12).toInt()
        val yearWord = when {
            years % 10 == 1L && years % 100 != 11L -> "год"
            years % 10 in 2..4 && years % 100 !in 12..14 -> "года"
            else -> "лет"
        }
        return if (remainingMonths == 0) {
            "$years $yearWord"
        } else {
            "$years $yearWord $remainingMonths мес."
        }
    }
}