package com.screenrhythm.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Fmt {

    private val clockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun hm(minutes: Int): String {
        val m = if (minutes < 0) 0 else minutes
        return when {
            m == 0 -> "0 分钟"
            m < 60 -> "$m 分钟"
            m % 60 == 0 -> "${m / 60} 小时"
            else -> "${m / 60} 小时 ${m % 60} 分"
        }
    }

    /** 紧凑写法，用于图表标签与卡片角标。 */
    fun short(minutes: Int): String {
        val m = if (minutes < 0) 0 else minutes
        return if (m < 60) "${m}m" else "${m / 60}h${(m % 60).toString().padStart(2, '0')}"
    }

    fun clock(millis: Long): String =
        clockFormatter.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))

    fun clockDuration(millis: Int): String {
        val seconds = (millis / 1000).coerceAtLeast(0)
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    fun minutesOfDay(millis: Long): Int =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).let { it.hour * 60 + it.minute }

    fun weekday(date: LocalDate): String = when (date.dayOfWeek.value) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        else -> "周日"
    }

    fun dateCn(date: LocalDate): String = "${date.monthValue} 月 ${date.dayOfMonth} 日"

    fun dateFull(date: LocalDate): String = "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日 ${weekday(date)}"

    fun dateShort(date: LocalDate): String = "${date.monthValue}/${date.dayOfMonth}"

    fun percent(part: Int, total: Int): Int =
        if (total <= 0) 0 else ((part.toFloat() / total) * 100).toInt()

    fun greeting(): String {
        val hour = java.time.LocalTime.now().hour
        return when (hour) {
            in 5..10 -> "早上好"
            in 11..13 -> "中午好"
            in 14..17 -> "下午好"
            in 18..22 -> "晚上好"
            else -> "夜深了"
        }
    }
}
